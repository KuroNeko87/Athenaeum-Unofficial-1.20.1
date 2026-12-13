/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.capability;

import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * What external code may do with a fluid handler through one capability face. Immutable.
 *
 * <ul>
 *   <li><b>Fill</b> succeeds only if the fill rule accepts the offered fluid and the backing handler accepts it.</li>
 *   <li><b>Drain</b> succeeds only if the drain rule accepts the fluid that would be drained (checked with a simulated
 *       drain first, so {@code drain(int, ...)} cannot bypass it).</li>
 *   <li>Simulation applies the same checks and never changes anything; the handler is server-authoritative and stops
 *       working when invalidated, exactly like {@link ItemAccess}.</li>
 * </ul>
 * Per-fluid rules are ordinary predicates ({@link #fillIf(Predicate)}, {@link #drainIf(Predicate)}); {@link #inTag}
 * builds one from a fluid tag, evaluated on every call so datapack reloads apply. Rules that must also hold for player
 * containers belong on the tank instead ({@link ObservableFluidTank#outsideFillIf}); a face rule adds to those.
 * The handler must not be an {@link ObservableFluidTank#internal() internal view}. Stable since 1.20.1-1.2.0 (D-A69).
 */
public final class FluidAccess {

  private static final Predicate<FluidStack> ALWAYS = fluid -> true;
  private static final Predicate<FluidStack> NEVER = fluid -> false;

  private final IFluidHandler handler;
  private final Predicate<FluidStack> fill;
  private final Predicate<FluidStack> drain;

  private FluidAccess(IFluidHandler handler, Predicate<FluidStack> fill, Predicate<FluidStack> drain) {

    if (ObservableFluidTank.isInternalView(handler)) {
      throw new IllegalArgumentException("an ObservableFluidTank's internal view must not be exposed; pass the tank itself");
    }
    this.handler = Objects.requireNonNull(handler);
    this.fill = fill;
    this.drain = drain;
  }

  /** @return access that lets external code fill and drain everything the handler itself accepts */
  public static FluidAccess full(IFluidHandler handler) {

    return new FluidAccess(handler, ALWAYS, ALWAYS);
  }

  /** @return access that only fills (an input tank); drains always return empty */
  public static FluidAccess fillOnly(IFluidHandler handler) {

    return new FluidAccess(handler, ALWAYS, NEVER);
  }

  /** @return access that only drains (an output tank); fills always accept 0 */
  public static FluidAccess drainOnly(IFluidHandler handler) {

    return new FluidAccess(handler, NEVER, ALWAYS);
  }

  /** @return access that shows the tanks (e.g. to display mods) but neither fills nor drains */
  public static FluidAccess readOnly(IFluidHandler handler) {

    return new FluidAccess(handler, NEVER, NEVER);
  }

  /**
   * @return a copy whose fills also require {@code rule} to accept the offered fluid (combined with the current rule)
   */
  public FluidAccess fillIf(Predicate<FluidStack> rule) {

    return new FluidAccess(this.handler, this.fill.and(rule), this.drain);
  }

  /**
   * @return a copy whose fills also require the offered fluid to be in {@code tag}; since 1.20.1-1.2.0
   */
  public FluidAccess fillIf(TagKey<Fluid> tag) {

    return this.fillIf(inTag(tag));
  }

  /**
   * @return a copy whose drains also require the leaving fluid to be in {@code tag}; since 1.20.1-1.2.0
   */
  public FluidAccess drainIf(TagKey<Fluid> tag) {

    return this.drainIf(inTag(tag));
  }

  /**
   * A rule accepting fluids in {@code tag}. Membership is looked up on every test, so it follows datapack reloads.
   * Since 1.20.1-1.2.0.
   *
   * @param tag a fluid tag (for example {@code FluidTags.WATER} or a datapack tag)
   * @return the rule
   */
  public static Predicate<FluidStack> inTag(TagKey<Fluid> tag) {

    Objects.requireNonNull(tag);
    return fluid -> !fluid.isEmpty() && fluid.getFluid().defaultFluidState().is(tag);
  }

  /**
   * @return a copy whose drains also require {@code rule} to accept the fluid that would leave (combined with the
   *         current rule)
   */
  public FluidAccess drainIf(Predicate<FluidStack> rule) {

    return new FluidAccess(this.handler, this.fill, this.drain.and(rule));
  }

  /** @return the backing handler (the block entity's own); external code receives a guarded view, never this */
  public IFluidHandler handler() {

    return this.handler;
  }

  /** @return the combined fill rule, for inspection and tests */
  public Predicate<FluidStack> fillRule() {

    return this.fill;
  }

  /** @return the combined drain rule, for inspection and tests */
  public Predicate<FluidStack> drainRule() {

    return this.drain;
  }
}
