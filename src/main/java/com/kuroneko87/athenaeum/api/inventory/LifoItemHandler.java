/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * An ordered stack of single items: the last item put in is the first taken out (successor of 1.12
 * {@code LIFOStackHandler}; used for a campfire's logs and a slag pile's layers). Since 1.20.1-1.1.0.
 *
 * <h2>Shape</h2>
 * {@code size} slots holding <b>at most one item each</b> ({@link #getSlotLimit} is 1). Slot 0 is the bottom of the stack.
 * The {@linkplain #top() top} is the filled slot with the highest index; the next item goes to the
 * {@linkplain #firstEmptyIndex() first empty slot}. When the handler is changed only through {@link #push},
 * {@link #pop} and the {@code IItemHandler} methods, the filled slots are always {@code 0 .. count()-1} with no gap.
 *
 * <h2>The two ways in</h2>
 * <ul>
 *   <li><b>{@link #push} and {@link #pop}</b> are the LIFO operations for the owner's own code (interactions, burning):
 *   they choose the slot themselves.</li>
 *   <li><b>{@code IItemHandler}</b> ({@link #insertItem}, {@link #extractItem}) keeps Forge's per-slot contract for
 *   hoppers, pipes and other automation: an operation acts only on the slot it names, and LIFO order is enforced by
 *   refusing every other slot. {@code insertItem} accepts only at {@link #firstEmptyIndex()} and returns the stack
 *   unchanged for any other slot; {@code extractItem} gives only from {@link #topIndex()} and returns
 *   {@link ItemStack#EMPTY} for any other slot. Automation that tries slots in turn therefore stacks and unstacks in
 *   LIFO order, and what it reads with {@code getStackInSlot} is always what it gets.</li>
 * </ul>
 *
 * <h2>Rules</h2>
 * <ul>
 *   <li><b>Filter:</b> {@link #isItemValid} applies the handler's {@link ItemFilter} (independent of position, as Forge
 *   expects); {@code push} and {@code insertItem} refuse what the filter rejects. Restrict sides further with
 *   {@link com.kuroneko87.athenaeum.api.capability.ItemAccess ItemAccess}, which wraps these same methods.</li>
 *   <li><b>Amounts:</b> {@code push} and {@code insertItem} take one item and return the rest of the stack; {@code pop}
 *   and {@code extractItem} give at most one item, whatever amount (≥ 1) is asked.</li>
 *   <li><b>Simulation:</b> {@code simulate = true} returns exactly what the real call would, changes nothing and notifies
 *   nobody.</li>
 *   <li><b>Empty and full:</b> {@code pop} on an empty stack and {@code extractItem} with no top return
 *   {@link ItemStack#EMPTY}; {@code push} on a full stack returns the whole stack.</li>
 *   <li><b>Invalid slots:</b> {@code insertItem}, {@code extractItem} and {@code getStackInSlot} throw
 *   {@link RuntimeException} for a slot outside {@code 0 .. size-1}, as Forge's {@code ItemStackHandler} does.</li>
 *   <li><b>Gaps:</b> {@link #setStackInSlot} and loading ({@code deserializeNBT}) are taken as given and may leave
 *   gaps (or, through {@code setStackInSlot}, more than one item in a slot). The operations stay well defined: the
 *   next item fills the lowest empty slot, the top is the highest filled slot, {@link #count()} counts filled slots.
 *   {@link #compact()} closes gaps, keeping the order.</li>
 *   <li><b>Notifications:</b> every real change notifies the listeners for exactly the slot that changed (one call per
 *   push or pop); {@link com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler SyncedItemHandler} sends just
 *   that slot.</li>
 *   <li><b>Persistence and conservation:</b> saved and loaded like any {@code ItemStackHandler}; no operation creates or
 *   destroys items.</li>
 * </ul>
 *
 * <p>Side: common. Change it on the owning side's main thread.
 */
public class LifoItemHandler extends ObservableItemHandler {

  private final ItemFilter filter;

  /** Creates a stack of {@code size} single-item slots that accepts any item. */
  public LifoItemHandler(int size) {

    this(size, ItemFilter.any());
  }

  /** Creates a stack of {@code size} single-item slots that accepts what {@code filter} accepts. */
  public LifoItemHandler(int size, ItemFilter filter) {

    super(size, 1);
    this.filter = filter;
  }

  // ------------------------------------------------------------------ LIFO operations

  /**
   * Puts one item of {@code stack} on top of the stack (into {@link #firstEmptyIndex()}).
   *
   * @return what is left of {@code stack}: one item fewer if it was accepted, the whole stack if the filter rejects it
   *     or the stack is full
   */
  public ItemStack push(ItemStack stack, boolean simulate) {

    int index = this.firstEmptyIndex();
    if (stack.isEmpty() || index < 0 || !this.isItemValid(index, stack)) {
      return stack;
    }
    return super.insertItem(index, stack, simulate);
  }

  /** Takes the top item off the stack; {@link ItemStack#EMPTY} if the stack is empty. */
  public ItemStack pop(boolean simulate) {

    int index = this.topIndex();
    return index < 0 ? ItemStack.EMPTY : super.extractItem(index, 1, simulate);
  }

  /** The top item (not a copy: do not modify it), or {@link ItemStack#EMPTY}. */
  public ItemStack top() {

    int index = this.topIndex();
    return index < 0 ? ItemStack.EMPTY : this.getStackInSlot(index);
  }

  /** Index of the highest filled slot, or -1 if the stack is empty. */
  public int topIndex() {

    for (int i = this.getSlots() - 1; i >= 0; i--) {
      if (!this.getStackInSlot(i).isEmpty()) {
        return i;
      }
    }
    return -1;
  }

  /** Index of the lowest empty slot, or -1 if every slot is filled. */
  public int firstEmptyIndex() {

    for (int i = 0; i < this.getSlots(); i++) {
      if (this.getStackInSlot(i).isEmpty()) {
        return i;
      }
    }
    return -1;
  }

  /** Number of filled slots. */
  public int count() {

    int count = 0;
    for (int i = 0; i < this.getSlots(); i++) {
      if (!this.getStackInSlot(i).isEmpty()) {
        count++;
      }
    }
    return count;
  }

  /** Whether no slot is filled. */
  public boolean isEmpty() {

    return this.topIndex() < 0;
  }

  /** Whether every slot is filled. */
  public boolean isFull() {

    return this.firstEmptyIndex() < 0;
  }

  /**
   * Moves the filled slots down to {@code 0 .. count()-1}, keeping their order (only needed after
   * {@link #setStackInSlot} or loading left gaps). Notifies every slot that changed.
   */
  public void compact() {

    int target = 0;
    for (int i = 0; i < this.getSlots(); i++) {
      ItemStack stack = this.getStackInSlot(i);
      if (stack.isEmpty()) {
        continue;
      }
      if (i != target) {
        this.setStackInSlot(target, stack);
        this.setStackInSlot(i, ItemStack.EMPTY);
      }
      target++;
    }
  }

  // ------------------------------------------------------------------ IItemHandler (per-slot contract)

  @Override
  public boolean isItemValid(int slot, @NotNull ItemStack stack) {

    return !stack.isEmpty() && this.filter.test(stack);
  }

  /** Accepts one item, and only at {@link #firstEmptyIndex()}; any other slot returns {@code stack} unchanged. */
  @Override
  public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {

    this.validateSlotIndex(slot);
    if (slot != this.firstEmptyIndex()) {
      return stack;
    }
    return super.insertItem(slot, stack, simulate);
  }

  /** Gives at most one item, and only from {@link #topIndex()}; any other slot returns {@link ItemStack#EMPTY}. */
  @Override
  public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {

    this.validateSlotIndex(slot);
    if (amount <= 0 || slot != this.topIndex()) {
      return ItemStack.EMPTY;
    }
    return super.extractItem(slot, 1, simulate);
  }
}
