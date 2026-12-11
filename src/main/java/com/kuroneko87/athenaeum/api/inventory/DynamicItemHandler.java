/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

/**
 * Observable handler that grows when a slot past its end is written (successor of 1.12 {@code DynamicStackHandler} and
 * {@code LargeDynamicStackHandler}; D-A68). For an output whose number of distinct stacks is not known in advance, such
 * as a pit kiln that turns 8 unstackable items into 8 results plus ash and shards.
 *
 * <h2>Contract</h2>
 * <ul>
 *   <li><b>Growth:</b> {@link #insertItem(int, ItemStack, boolean)} and {@link #setStackInSlot} at or past the end add
 *       empty slots up to that index first (1.12: also when simulating; the new slots stay empty). Slots are never removed,
 *       except by {@link #setSize} and by loading a save.</li>
 *   <li><b>Out of range:</b> {@link #getStackInSlot} and {@link #extractItem} past the end return
 *       {@link ItemStack#EMPTY} instead of throwing; negative indices still throw (Forge's contract).</li>
 *   <li><b>Limits:</b> those of {@link ObservableItemHandler}: the slot limit and the item's max stack size. A per-item
 *       capacity above the max stack size is {@link LargeItemHandler}'s job.</li>
 *   <li><b>{@link #insert}:</b> places a stack across the slots from the first, merging and then adding slots, so it never
 *       refuses an item that {@link #isItemValid} accepts (1.12 {@code insertItem(ItemStack, boolean)}).</li>
 *   <li><b>Persistence:</b> {@link #serializeNBT()} keeps the size and the exact counts ({@link LargeStacks}, as 1.12
 *       {@code LargeDynamicStackHandler}); {@link #deserializeNBT} restores that size.
 *       {@link com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler SyncedItemHandler} saves and syncs the
 *       grown slots too.</li>
 *   <li><b>Notifications:</b> listeners hear about content changes only; growth alone notifies nobody.</li>
 * </ul>
 *
 * <p><b>Experimental</b> (D-A56): first consumer Pyrotech's pit kiln (M3.3); the compacting and compost bins (M3.4) are
 * the next. It may change in a minor release while those shape it.
 */
@ApiStatus.Experimental
public class DynamicItemHandler extends ObservableItemHandler {

  /** Creates {@code initialSize} slots of up to 64 items (and the item's max stack size). */
  public DynamicItemHandler(int initialSize) {

    this(initialSize, 64);
  }

  /**
   * @param initialSize the slots present from the start (0 allowed)
   * @param slotLimit   the most items one slot holds; the item's own max stack size still applies
   */
  public DynamicItemHandler(int initialSize, int slotLimit) {

    super(0, slotLimit);

    if (initialSize < 0) {
      throw new IllegalArgumentException("initial size must not be negative: " + initialSize);
    }
    this.stacks = growable(initialSize);
  }

  /** Replaces the slots with {@code size} empty ones (Forge's semantics; the list stays growable). */
  @Override
  public void setSize(int size) {

    this.stacks = growable(size);
  }

  private static NonNullList<ItemStack> growable(int size) {

    NonNullList<ItemStack> list = NonNullList.create(); // backed by an ArrayList, unlike NonNullList.withSize

    for (int i = 0; i < size; i++) {
      list.add(ItemStack.EMPTY);
    }
    return list;
  }

  /** Adds empty slots until {@code slot} exists. */
  protected void ensureSlot(int slot) {

    while (this.stacks.size() <= slot) {
      this.stacks.add(ItemStack.EMPTY);
    }
  }

  @Override
  public @NotNull ItemStack getStackInSlot(int slot) {

    if (slot >= this.stacks.size()) {
      return ItemStack.EMPTY;
    }
    return super.getStackInSlot(slot);
  }

  @Override
  public void setStackInSlot(int slot, @NotNull ItemStack stack) {

    if (slot >= 0) {
      this.ensureSlot(slot);
    }
    super.setStackInSlot(slot, stack);
  }

  @Override
  public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {

    if (slot >= 0) {
      this.ensureSlot(slot);
    }
    return super.insertItem(slot, stack, simulate);
  }

  @Override
  public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {

    if (slot >= this.stacks.size()) {
      return ItemStack.EMPTY;
    }
    return super.extractItem(slot, amount, simulate);
  }

  /**
   * Places {@code stack} from the first slot on: merges into matching stacks, fills empty slots and adds slots as needed
   * (1.12 {@code insertItem(ItemStack, boolean)}).
   *
   * @param simulate if true nothing changes and no slot is added
   * @return what could not be placed: empty unless {@link #isItemValid} refuses the item or the slot limit is 0
   */
  public @NotNull ItemStack insert(@NotNull ItemStack stack, boolean simulate) {

    if (stack.isEmpty()) {
      return ItemStack.EMPTY;
    }
    ItemStack remaining = stack;

    for (int slot = 0; slot < this.stacks.size() && !remaining.isEmpty(); slot++) {
      remaining = super.insertItem(slot, remaining, simulate);
    }
    // the rest goes into new slots; one more slot that takes nothing means the item is refused
    int slot = this.stacks.size();

    while (!remaining.isEmpty()) {
      if (simulate) {
        int perSlot = this.getStackLimit(slot, remaining);
        return this.isItemValid(slot, remaining) && perSlot > 0 ? ItemStack.EMPTY : remaining;
      }
      this.ensureSlot(slot);
      ItemStack before = remaining;
      remaining = super.insertItem(slot, remaining, false);

      if (remaining.getCount() == before.getCount()) {
        this.stacks.remove(slot); // the new slot stays unused: take it back
        return remaining;
      }
      slot++;
    }
    return ItemStack.EMPTY;
  }

  /** @return the number of items in all slots */
  public long totalItemCount() {

    long total = 0;

    for (ItemStack stack : this.stacks) {
      total += stack.getCount();
    }
    return total;
  }

  /** @return whether every slot is empty */
  public boolean isEmpty() {

    for (ItemStack stack : this.stacks) {
      if (!stack.isEmpty()) {
        return false;
      }
    }
    return true;
  }

  @Override
  public CompoundTag serializeNBT() {

    ListTag items = new ListTag();

    for (int slot = 0; slot < this.stacks.size(); slot++) {
      ItemStack stack = this.stacks.get(slot);

      if (!stack.isEmpty()) {
        CompoundTag item = new CompoundTag();
        item.putInt("Slot", slot);
        LargeStacks.save(stack, item);
        items.add(item);
      }
    }
    CompoundTag tag = new CompoundTag();
    tag.put("Items", items);
    tag.putInt("Size", this.stacks.size());
    return tag;
  }

  /**
   * Loads a {@link #serializeNBT()} tag (also Forge's {@code ItemStackHandler} format): the size becomes the saved
   * {@code Size}, or the current size without one, grown to the highest saved slot.
   */
  @Override
  public void deserializeNBT(CompoundTag tag) {

    ListTag items = tag.getList("Items", Tag.TAG_COMPOUND);
    int size = tag.contains("Size", Tag.TAG_INT) ? Math.max(0, tag.getInt("Size")) : this.stacks.size();

    for (int i = 0; i < items.size(); i++) {
      size = Math.max(size, items.getCompound(i).getInt("Slot") + 1);
    }
    this.setSize(size);

    for (int i = 0; i < items.size(); i++) {
      CompoundTag item = items.getCompound(i);
      int slot = item.getInt("Slot");

      if (slot >= 0) {
        this.stacks.set(slot, LargeStacks.load(item));
      }
    }
    this.onLoad();
  }
}
