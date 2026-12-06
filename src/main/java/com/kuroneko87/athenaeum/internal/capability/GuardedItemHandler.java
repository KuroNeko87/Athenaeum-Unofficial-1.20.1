/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.capability;

import com.kuroneko87.athenaeum.api.capability.ItemAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;

import java.util.function.BooleanSupplier;

/**
 * The item handler external code receives: applies an {@link ItemAccess} and refuses everything once stale.
 * Semantics are documented on {@code ItemAccess} and {@code ManagedCapabilities}.
 */
public final class GuardedItemHandler implements IItemHandler {

  private final ItemAccess access;
  private final BooleanSupplier live;
  private final BooleanSupplier mutable;

  public GuardedItemHandler(ItemAccess access, BooleanSupplier live, BooleanSupplier mutable) {

    this.access = access;
    this.live = live;
    this.mutable = mutable;
  }

  @Override
  public int getSlots() {

    return this.live.getAsBoolean() ? this.access.toSlot() - this.access.fromSlot() : 0;
  }

  @Override
  public @NotNull ItemStack getStackInSlot(int slot) {

    int backing = this.backing(slot);

    if (backing < 0) {
      return ItemStack.EMPTY;
    }
    ItemStack stack = this.access.handler().getStackInSlot(backing);

    if (!this.access.oversizedStacksAllowed() && stack.getCount() > stack.getMaxStackSize()) {
      return stack.copyWithCount(stack.getMaxStackSize());
    }
    return stack;
  }

  @Override
  public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {

    int backing = this.backing(slot);

    if (backing < 0 || stack.isEmpty() || !this.mutable.getAsBoolean() || !this.access.insertRule().test(backing, stack)) {
      return stack;
    }
    return this.access.handler().insertItem(backing, stack, simulate);
  }

  @Override
  public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {

    int backing = this.backing(slot);

    if (backing < 0 || amount <= 0 || !this.mutable.getAsBoolean()) {
      return ItemStack.EMPTY;
    }
    ItemStack current = this.access.handler().getStackInSlot(backing);

    if (current.isEmpty() || !this.access.extractRule().test(backing, current)) {
      return ItemStack.EMPTY;
    }
    int allowed = this.access.oversizedStacksAllowed() ? amount : Math.min(amount, current.getMaxStackSize());
    return this.access.handler().extractItem(backing, allowed, simulate);
  }

  @Override
  public int getSlotLimit(int slot) {

    int backing = this.backing(slot);
    return backing < 0 ? 0 : this.access.handler().getSlotLimit(backing);
  }

  @Override
  public boolean isItemValid(int slot, @NotNull ItemStack stack) {

    int backing = this.backing(slot);
    return backing >= 0 && this.access.insertRule().test(backing, stack) && this.access.handler().isItemValid(backing, stack);
  }

  /**
   * @return the backing slot, or -1 when stale or out of range
   */
  private int backing(int slot) {

    if (!this.live.getAsBoolean() || slot < 0) {
      return -1;
    }
    int backing = this.access.fromSlot() + slot;
    return backing < this.access.toSlot() && backing < this.access.handler().getSlots() ? backing : -1;
  }
}
