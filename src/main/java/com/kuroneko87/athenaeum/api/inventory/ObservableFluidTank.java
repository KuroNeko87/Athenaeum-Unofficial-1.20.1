/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * A block entity's own {@link FluidTank}, with change notifications, outside rules and an internal view. Successor of
 * 1.12/1.16 {@code ObservableFluidTank}; stable since 1.20.1-1.2.0 (D-A69).
 *
 * <h2>Two kinds of access</h2>
 * <ul>
 *   <li><b>Outside</b>: {@link #fill}, {@link #drain(FluidStack, FluidAction)} and {@link #drain(int, FluidAction)} on
 *       the tank itself. They apply the tank's <b>outside rules</b> ({@link #outsideFillIf}, {@link #outsideDrainIf}) in
 *       addition to the capacity and the validator. This is what pipes (through a {@link
 *       com.kuroneko87.athenaeum.api.capability.FluidAccess}, which may add per-face rules) and player containers (for
 *       example {@link com.kuroneko87.athenaeum.api.interaction.FluidContainerInteraction}) use.</li>
 *   <li><b>Internal</b>: {@link #internal()}, the device's own operations (recipes, evaporation, emptying the tank into
 *       the world). They ignore the outside rules but keep the capacity, the validator (fluid compatibility) and
 *       conservation: a fill never creates more than it reports, a drain never returns more than it removes. The
 *       internal view must never be exposed: {@link com.kuroneko87.athenaeum.api.capability.FluidAccess} refuses it,
 *       so it cannot reach a sided or unsided capability.</li>
 * </ul>
 * Simulation ({@code FluidAction.SIMULATE}) applies the same checks as execution and never changes anything or notifies
 * anyone.
 *
 * <h2>Two kinds of notification</h2>
 * <ul>
 *   <li>{@link Listener}: <b>observation</b>. Called after every real content change, whatever its cause: outside or
 *       internal fills and drains, {@link #setFluid} and {@link #loadFluid} (persistence, client sync). Use it for
 *       saving, syncing, light and rendering. Never called when the contents did not change (a rejected or simulated
 *       operation, a zero transfer, {@code setFluid} with identical contents).</li>
 *   <li>{@link MutationListener}: <b>gameplay</b>. Called after an executed fill or drain that moved fluid, and after
 *       {@link #setFluid} changed the contents; never for {@link #loadFluid}, {@link #readFromNBT} or client sync, so
 *       loading a world or receiving an update has no gameplay side effects. Each mutation reaches each mutation
 *       listener exactly once, after the tank is already in its new state. A mutation caused from inside a mutation
 *       listener is queued and delivered after the current one, in order, never nested.</li>
 * </ul>
 * Observation listeners run first, then mutation listeners.
 *
 * <p>Subclasses may still override {@code fill} and {@code drain}; an override that calls {@code super} keeps every
 * guarantee above. The internal view calls the tank's base implementation, not such overrides.
 * <p>Side: common. Mutate on the logical server; client copies are overwritten by sync.
 */
public class ObservableFluidTank extends FluidTank {

  /**
   * Observation callback: the tank's contents changed (see the class description). Called on the thread that changed
   * the tank.
   */
  @FunctionalInterface
  public interface Listener {

    /** @param tank the changed tank */
    void onContentsChanged(ObservableFluidTank tank);
  }

  /**
   * Gameplay callback: fluid was moved into or out of the tank, or its contents were replaced (see the class
   * description). Since 1.20.1-1.2.0.
   */
  @FunctionalInterface
  public interface MutationListener {

    /**
     * @param tank     the changed tank, already in its new state
     * @param mutation what happened
     */
    void onMutation(ObservableFluidTank tank, Mutation mutation);
  }

  /** The kind of a {@link Mutation}. Since 1.20.1-1.2.0. */
  public enum Kind {
    /** Fluid went in through a fill. */
    FILL,
    /** Fluid left through a drain. */
    DRAIN,
    /** The contents were replaced through {@link #setFluid}. */
    SET
  }

  /**
   * One executed change, delivered to {@link MutationListener}s. Since 1.20.1-1.2.0.
   *
   * @param kind     what kind of change
   * @param fluid    for {@code FILL} the fluid that went in, for {@code DRAIN} the fluid that left (both with the amount
   *                 actually moved, never empty), for {@code SET} the new contents (possibly empty); a copy owned by the
   *                 mutation, which listeners must not modify
   * @param internal true for the device's own operations ({@link #internal()} and {@link #setFluid}), false for outside
   *                 operations
   */
  public record Mutation(Kind kind, FluidStack fluid, boolean internal) {

    /** Checks that {@code kind} and {@code fluid} are present. */
    public Mutation {

      Objects.requireNonNull(kind);
      Objects.requireNonNull(fluid);
    }
  }

  private static final Predicate<FluidStack> ALWAYS = fluid -> true;

  private final List<Listener> listeners = new ArrayList<>(2);
  private final List<MutationListener> mutationListeners = new ArrayList<>(1);
  private final ArrayDeque<Mutation> pending = new ArrayDeque<>(2);
  private final Internal internal = new Internal();
  private Predicate<FluidStack> outsideFill = ALWAYS;
  private Predicate<FluidStack> outsideDrain = ALWAYS;
  private boolean loading;
  private boolean dispatching;

  /** Creates a tank of {@code capacity} millibuckets that accepts any fluid. */
  public ObservableFluidTank(int capacity) {

    super(capacity);
  }

  /** Creates a tank of {@code capacity} millibuckets that accepts only what {@code validator} accepts. */
  public ObservableFluidTank(int capacity, Predicate<FluidStack> validator) {

    super(capacity, validator);
  }

  /**
   * Adds an observation listener (kept for the tank's life).
   *
   * @return this tank
   */
  public ObservableFluidTank addListener(Listener listener) {

    this.listeners.add(Objects.requireNonNull(listener));
    return this;
  }

  /**
   * Adds a gameplay listener (kept for the tank's life). Since 1.20.1-1.2.0.
   *
   * @return this tank
   */
  public ObservableFluidTank addMutationListener(MutationListener listener) {

    this.mutationListeners.add(Objects.requireNonNull(listener));
    return this;
  }

  /**
   * Adds an outside fill rule, combined with the current ones: outside fills succeed only if every rule accepts the
   * offered fluid. Rules may read live state (for example "not while sealed") and are evaluated on every call; use
   * {@link com.kuroneko87.athenaeum.api.capability.FluidAccess#inTag} for datapack fluid tags. Internal fills ignore
   * them. Since 1.20.1-1.2.0.
   *
   * @return this tank
   */
  public ObservableFluidTank outsideFillIf(Predicate<FluidStack> rule) {

    this.outsideFill = this.outsideFill.and(Objects.requireNonNull(rule));
    return this;
  }

  /**
   * Adds an outside drain rule, combined with the current ones: outside drains succeed only if every rule accepts the
   * fluid that would leave (checked on a simulated drain, so {@code drain(int, ...)} cannot bypass it). Internal drains
   * ignore them. Since 1.20.1-1.2.0.
   *
   * @return this tank
   */
  public ObservableFluidTank outsideDrainIf(Predicate<FluidStack> rule) {

    this.outsideDrain = this.outsideDrain.and(Objects.requireNonNull(rule));
    return this;
  }

  /**
   * The device's own access to this tank: ignores the outside rules, keeps capacity, validator and conservation, and
   * notifies like the tank with {@link Mutation#internal()} true. Never expose it (capabilities refuse it). Since
   * 1.20.1-1.2.0.
   *
   * @return the internal view (always the same object)
   */
  public IFluidHandler internal() {

    return this.internal;
  }

  /**
   * @param handler any fluid handler
   * @return true if {@code handler} is the internal view of some {@code ObservableFluidTank}; since 1.20.1-1.2.0
   */
  public static boolean isInternalView(IFluidHandler handler) {

    return handler instanceof Internal;
  }

  // ------------------------------------------------------------------ outside access

  @Override
  public boolean isFluidValid(int tank, @NotNull FluidStack stack) {

    return tank == 0 && this.isFluidValid(stack) && this.outsideFill.test(stack);
  }

  @Override
  public int fill(FluidStack resource, FluidAction action) {

    if (resource.isEmpty() || !this.outsideFill.test(resource)) {
      return 0;
    }
    return this.fillBase(resource, action, false);
  }

  @Override
  public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {

    if (resource.isEmpty() || !resource.isFluidEqual(this.fluid)) {
      return FluidStack.EMPTY;
    }
    return this.drain(resource.getAmount(), action);
  }

  @Override
  public @NotNull FluidStack drain(int maxDrain, FluidAction action) {

    if (maxDrain <= 0) {
      return FluidStack.EMPTY;
    }
    FluidStack simulated = super.drain(maxDrain, FluidAction.SIMULATE);

    if (simulated.isEmpty() || !this.outsideDrain.test(simulated)) {
      return FluidStack.EMPTY;
    }
    return action.simulate() ? simulated : this.drainBase(maxDrain, false);
  }

  // ------------------------------------------------------------------ direct changes

  /**
   * Replaces the contents as a device operation: observation listeners are told if the contents changed, mutation
   * listeners receive a {@code SET} mutation. Identical contents notify nobody.
   */
  @Override
  public void setFluid(FluidStack stack) {

    FluidStack next = stack == null ? FluidStack.EMPTY : stack;

    if (next.isFluidStackIdentical(this.fluid)) {
      return;
    }
    super.setFluid(next);
    this.onContentsChanged();

    if (!this.loading) {
      this.mutated(new Mutation(Kind.SET, next.copy(), true));
    }
  }

  /**
   * Replaces the contents from persistence or client sync: observation listeners are told if the contents changed;
   * mutation listeners are not (no gameplay side effects on load). {@link #readFromNBT} and Athenaeum's synced tank
   * entry use it. Since 1.20.1-1.2.0.
   *
   * @param stack the loaded contents ({@code null} or empty for an empty tank)
   */
  public void loadFluid(FluidStack stack) {

    boolean previous = this.loading;
    this.loading = true;

    try {
      this.setFluid(stack);
    } finally {
      this.loading = previous;
    }
  }

  /** Loads the contents through {@link #loadFluid} (no mutation notifications). */
  @Override
  public FluidTank readFromNBT(CompoundTag nbt) {

    this.loadFluid(FluidStack.loadFluidStackFromNBT(nbt));
    return this;
  }

  @Override
  protected void onContentsChanged() {

    for (int i = 0; i < this.listeners.size(); i++) {
      this.listeners.get(i).onContentsChanged(this);
    }
    super.onContentsChanged();
  }

  // ------------------------------------------------------------------ base operations

  private int fillBase(FluidStack resource, FluidAction action, boolean internal) {

    int filled = super.fill(resource, action);

    if (filled > 0 && action.execute()) {
      this.mutated(new Mutation(Kind.FILL, new FluidStack(resource, filled), internal));
    }
    return filled;
  }

  private FluidStack drainBase(int maxDrain, boolean internal) {

    FluidStack drained = super.drain(maxDrain, FluidAction.EXECUTE);

    if (!drained.isEmpty()) {
      this.mutated(new Mutation(Kind.DRAIN, drained.copy(), internal));
    }
    return drained;
  }

  private FluidStack simulateDrainBase(int maxDrain) {

    return super.drain(maxDrain, FluidAction.SIMULATE);
  }

  private void mutated(Mutation mutation) {

    if (this.mutationListeners.isEmpty()) {
      return;
    }
    this.pending.add(mutation);

    if (this.dispatching) {
      return; // delivered by the running dispatch, after the current mutation
    }
    this.dispatching = true;

    try {
      Mutation next;

      while ((next = this.pending.poll()) != null) {
        for (int i = 0; i < this.mutationListeners.size(); i++) {
          this.mutationListeners.get(i).onMutation(this, next);
        }
      }
    } finally {
      this.dispatching = false;
      this.pending.clear();
    }
  }

  /** The internal view: base operations without the outside rules. */
  private final class Internal implements IFluidHandler {

    @Override
    public int getTanks() {

      return 1;
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int tank) {

      return ObservableFluidTank.this.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {

      return ObservableFluidTank.this.getTankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack) {

      return tank == 0 && ObservableFluidTank.this.isFluidValid(stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {

      return resource.isEmpty() ? 0 : ObservableFluidTank.this.fillBase(resource, action, true);
    }

    @Override
    public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {

      if (resource.isEmpty() || !resource.isFluidEqual(ObservableFluidTank.this.fluid)) {
        return FluidStack.EMPTY;
      }
      return this.drain(resource.getAmount(), action);
    }

    @Override
    public @NotNull FluidStack drain(int maxDrain, FluidAction action) {

      if (maxDrain <= 0) {
        return FluidStack.EMPTY;
      }
      return action.simulate()
          ? ObservableFluidTank.this.simulateDrainBase(maxDrain)
          : ObservableFluidTank.this.drainBase(maxDrain, true);
    }
  }
}
