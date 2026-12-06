/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jetbrains.annotations.NotNull;

/**
 * One slot range over several handlers, in order (successor of the 1.12 interaction handler arrays and of Forge's
 * {@code CombinedInvWrapper}).
 *
 * <h2>Contract</h2>
 * <ul>
 *   <li><b>Fixed layout:</b> the slot ranges are taken from each handler's size when the view is created and never
 *       move. Combined slot {@code s} always maps to the same constituent and local slot, so automation that remembers
 *       slot numbers can never reach a different inventory.</li>
 *   <li><b>Boundaries:</b> an insert or extract affects exactly one constituent slot; it never spills into a
 *       neighbouring constituent. Out-of-range slots behave as locked: empty, accept nothing, limit 0.</li>
 *   <li><b>Invalid constituents:</b> if a constituent later reports fewer slots (e.g. a guarded capability handler of
 *       a removed block entity reports 0), its missing slots become locked in the same way. Nothing is ever read from
 *       or written to a dead constituent.</li>
 *   <li><b>Rules and simulation:</b> the constituent's own filters, limits and simulate semantics apply unchanged.</li>
 *   <li><b>Persistence:</b> the view holds no items; each constituent persists itself.</li>
 *   <li>{@link #setStackInSlot} requires the constituent to be {@link IItemHandlerModifiable}, otherwise it throws
 *       {@link UnsupportedOperationException}.</li>
 * </ul>
 */
public final class CombinedItemHandler implements IItemHandlerModifiable {

  private final IItemHandler[] handlers;
  private final int[] offsets;
  private final int[] sizes;

  private CombinedItemHandler(IItemHandler[] handlers) {

    this.handlers = handlers.clone();
    this.offsets = new int[handlers.length + 1];
    this.sizes = new int[handlers.length];

    for (int i = 0; i < handlers.length; i++) {
      this.sizes[i] = handlers[i].getSlots();
      this.offsets[i + 1] = Math.addExact(this.offsets[i], this.sizes[i]);
    }
  }

  /**
   * @param handlers the constituents, in slot order; their sizes are fixed at this call
   * @return a view over them (it holds no items and needs no persistence)
   * @throws IllegalArgumentException if no handler is given
   */
  public static CombinedItemHandler of(IItemHandler... handlers) {

    if (handlers.length == 0) {
      throw new IllegalArgumentException("at least one handler is required");
    }
    return new CombinedItemHandler(handlers);
  }

  /**
   * @return the constituent index for a combined slot, or -1 when the slot is out of range
   */
  public int handlerIndex(int slot) {

    if (slot < 0 || slot >= this.offsets[this.handlers.length]) {
      return -1;
    }
    for (int i = 0; i < this.handlers.length; i++) {
      if (slot < this.offsets[i + 1]) {
        return i;
      }
    }
    return -1;
  }

  /**
   * @return the slot inside its constituent, or -1 when the slot is out of range
   */
  public int localSlot(int slot) {

    int index = this.handlerIndex(slot);
    return index < 0 ? -1 : slot - this.offsets[index];
  }

  /**
   * @return the combined slot number of constituent {@code handlerIndex}'s slot 0
   * @throws ArrayIndexOutOfBoundsException for an index outside the constituents
   */
  public int firstSlotOf(int handlerIndex) {

    return this.offsets[handlerIndex];
  }

  /**
   * @return constituent {@code handlerIndex} itself (not a view)
   * @throws ArrayIndexOutOfBoundsException for an index outside the constituents
   */
  public IItemHandler handler(int handlerIndex) {

    return this.handlers[handlerIndex];
  }

  @Override
  public int getSlots() {

    return this.offsets[this.handlers.length];
  }

  @Override
  public @NotNull ItemStack getStackInSlot(int slot) {

    int index = this.handlerIndex(slot);

    if (index < 0 || !this.live(index, slot)) {
      return ItemStack.EMPTY;
    }
    return this.handlers[index].getStackInSlot(slot - this.offsets[index]);
  }

  @Override
  public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {

    int index = this.handlerIndex(slot);

    if (index < 0 || !this.live(index, slot)) {
      return stack;
    }
    return this.handlers[index].insertItem(slot - this.offsets[index], stack, simulate);
  }

  @Override
  public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {

    int index = this.handlerIndex(slot);

    if (index < 0 || !this.live(index, slot)) {
      return ItemStack.EMPTY;
    }
    return this.handlers[index].extractItem(slot - this.offsets[index], amount, simulate);
  }

  @Override
  public int getSlotLimit(int slot) {

    int index = this.handlerIndex(slot);

    if (index < 0 || !this.live(index, slot)) {
      return 0;
    }
    return this.handlers[index].getSlotLimit(slot - this.offsets[index]);
  }

  @Override
  public boolean isItemValid(int slot, @NotNull ItemStack stack) {

    int index = this.handlerIndex(slot);

    if (index < 0 || !this.live(index, slot)) {
      return false;
    }
    return this.handlers[index].isItemValid(slot - this.offsets[index], stack);
  }

  @Override
  public void setStackInSlot(int slot, @NotNull ItemStack stack) {

    int index = this.handlerIndex(slot);

    if (index < 0 || !this.live(index, slot)) {
      return;
    }
    if (!(this.handlers[index] instanceof IItemHandlerModifiable modifiable)) {
      throw new UnsupportedOperationException("constituent " + index + " is not modifiable");
    }
    modifiable.setStackInSlot(slot - this.offsets[index], stack);
  }

  private boolean live(int index, int slot) {

    return slot - this.offsets[index] < this.handlers[index].getSlots();
  }
}
