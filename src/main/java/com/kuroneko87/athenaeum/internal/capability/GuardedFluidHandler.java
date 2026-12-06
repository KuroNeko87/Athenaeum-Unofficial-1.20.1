/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.capability;

import com.kuroneko87.athenaeum.api.capability.FluidAccess;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;

import java.util.function.BooleanSupplier;

/**
 * The fluid handler external code receives: applies a {@link FluidAccess} and refuses everything once stale.
 */
public final class GuardedFluidHandler implements IFluidHandler {

  private final FluidAccess access;
  private final BooleanSupplier live;
  private final BooleanSupplier mutable;

  public GuardedFluidHandler(FluidAccess access, BooleanSupplier live, BooleanSupplier mutable) {

    this.access = access;
    this.live = live;
    this.mutable = mutable;
  }

  @Override
  public int getTanks() {

    return this.live.getAsBoolean() ? this.access.handler().getTanks() : 0;
  }

  @Override
  public @NotNull FluidStack getFluidInTank(int tank) {

    if (!this.valid(tank)) {
      return FluidStack.EMPTY;
    }
    return this.access.handler().getFluidInTank(tank);
  }

  @Override
  public int getTankCapacity(int tank) {

    return this.valid(tank) ? this.access.handler().getTankCapacity(tank) : 0;
  }

  @Override
  public boolean isFluidValid(int tank, @NotNull FluidStack stack) {

    return this.valid(tank) && this.access.fillRule().test(stack) && this.access.handler().isFluidValid(tank, stack);
  }

  @Override
  public int fill(FluidStack resource, FluidAction action) {

    if (resource.isEmpty() || !this.canMutate() || !this.access.fillRule().test(resource)) {
      return 0;
    }
    return this.access.handler().fill(resource, action);
  }

  @Override
  public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {

    if (resource.isEmpty() || !this.canMutate() || !this.access.drainRule().test(resource)) {
      return FluidStack.EMPTY;
    }
    return this.access.handler().drain(resource, action);
  }

  @Override
  public @NotNull FluidStack drain(int maxDrain, FluidAction action) {

    if (maxDrain <= 0 || !this.canMutate()) {
      return FluidStack.EMPTY;
    }
    FluidStack simulated = this.access.handler().drain(maxDrain, FluidAction.SIMULATE);

    if (simulated.isEmpty() || !this.access.drainRule().test(simulated)) {
      return FluidStack.EMPTY;
    }
    return action.simulate() ? simulated : this.access.handler().drain(maxDrain, FluidAction.EXECUTE);
  }

  private boolean canMutate() {

    return this.live.getAsBoolean() && this.mutable.getAsBoolean();
  }

  private boolean valid(int tank) {

    return this.live.getAsBoolean() && tank >= 0 && tank < this.access.handler().getTanks();
  }
}
