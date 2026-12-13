/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fluids.FluidStack;

/**
 * Fluid tank entry (1.16 {@code TileDataFluidTank}). Persists and sends the tank's fluid; the capacity is code-defined.
 * Loading and receiving apply the contents through {@link ObservableFluidTank#loadFluid}: observation listeners see the
 * change, mutation listeners do not, so neither a world load nor client sync has gameplay side effects. Stable since
 * 1.20.1-1.2.0 (D-A69).
 */
public final class SyncedFluidTank extends SyncedDataBase {

  private final ObservableFluidTank tank;
  private boolean applying;

  /**
   * Syncs and saves the tank's contents; any content change of the tank marks the entry dirty.
   *
   * @param tank the block entity's own tank; the entry registers itself as its listener
   */
  public SyncedFluidTank(ObservableFluidTank tank) {

    this(tank, 1);
  }

  /**
   * @param tank the block entity's own tank; the entry registers itself as its listener
   * @param sendInterval minimum number of sync ticks between two sends of this entry (1 = every server tick); later
   *        changes inside the interval are merged into one delta
   */
  public SyncedFluidTank(ObservableFluidTank tank, int sendInterval) {

    super(sendInterval);
    this.tank = tank;
    tank.addListener(t -> {
      if (!this.applying) {
        this.markDirty();
      }
    });
  }

  /**
   * @return the synced tank; fill and drain it on the logical server (client copies are overwritten by the next sync)
   */
  public ObservableFluidTank tank() {

    return this.tank;
  }

  @Override
  public void writeDelta(FriendlyByteBuf buffer) {

    this.tank.getFluid().writeToPacket(buffer);
  }

  @Override
  public void readDelta(FriendlyByteBuf buffer) {

    this.apply(FluidStack.readFromPacket(buffer));
  }

  @Override
  public Tag save() {

    return this.tank.getFluid().writeToNBT(new CompoundTag());
  }

  @Override
  public void load(Tag tag) {

    if (tag instanceof CompoundTag compound) {
      this.apply(FluidStack.loadFluidStackFromNBT(compound));
    }
  }

  private void apply(FluidStack stack) {

    this.applying = true;

    try {
      this.tank.loadFluid(stack);
    } finally {
      this.applying = false;
    }
  }
}
