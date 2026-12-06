/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * {@link FluidTank} that notifies listeners of every content change, including {@link #setFluid}
 * (which Forge's tank does not report). Successor of 1.12/1.16 {@code ObservableFluidTank}.
 *
 * <p>Side: common.
 * <p><b>Experimental</b> (D-A56): no downstream consumer uses this yet; it may change in a minor release once its first
 * consumer shapes it.
 */
@ApiStatus.Experimental
public class ObservableFluidTank extends FluidTank {

  /** Notified after the tank's contents change through fill, drain or {@code setFluid}, including {@code readFromNBT} (which calls it). */
  @FunctionalInterface
  public interface Listener {

    /** @param tank the changed tank */
    void onContentsChanged(ObservableFluidTank tank);
  }

  private final List<Listener> listeners = new ArrayList<>(2);

  /** Creates a tank of {@code capacity} millibuckets that accepts any fluid. */
  public ObservableFluidTank(int capacity) {

    super(capacity);
  }

  /** Creates a tank of {@code capacity} millibuckets that accepts only what {@code validator} accepts. */
  public ObservableFluidTank(int capacity, Predicate<FluidStack> validator) {

    super(capacity, validator);
  }

  /**
   * Adds a listener (kept for the tank's life).
   *
   * @return this tank
   */
  public ObservableFluidTank addListener(Listener listener) {

    this.listeners.add(listener);
    return this;
  }

  @Override
  public void setFluid(FluidStack stack) {

    super.setFluid(stack);
    this.onContentsChanged();
  }

  @Override
  protected void onContentsChanged() {

    for (int i = 0; i < this.listeners.size(); i++) {
      this.listeners.get(i).onContentsChanged(this);
    }
    super.onContentsChanged();
  }
}
