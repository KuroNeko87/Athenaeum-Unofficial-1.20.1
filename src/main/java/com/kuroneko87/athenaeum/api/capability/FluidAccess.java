/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.capability;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.ApiStatus;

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
 * <p><b>Experimental</b> (D-A56): no downstream consumer uses this yet; it may change in a minor release once its first
 * consumer shapes it.
 */
@ApiStatus.Experimental
public final class FluidAccess {

  private static final Predicate<FluidStack> ALWAYS = fluid -> true;
  private static final Predicate<FluidStack> NEVER = fluid -> false;

  private final IFluidHandler handler;
  private final Predicate<FluidStack> fill;
  private final Predicate<FluidStack> drain;

  private FluidAccess(IFluidHandler handler, Predicate<FluidStack> fill, Predicate<FluidStack> drain) {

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
