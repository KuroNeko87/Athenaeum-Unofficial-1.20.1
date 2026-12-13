/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Observable handler whose slots may hold more than an item's max stack size (successor of 1.12
 * {@code LargeItemStackHandler}, {@code LargeObservableStackHandler} and {@code LargeDynamicStackHandler}).
 *
 * <h2>Contract</h2>
 * <ul>
 *   <li><b>Limits:</b> {@link Limit} decides the per-slot capacity, e.g. {@link Limit#stacks(int) 10 stacks of
 *       whatever is in the slot}. Limits are clamped to {@code [0, Integer.MAX_VALUE]}; all count arithmetic is done in
 *       {@code long}, so no limit or insert can overflow.</li>
 *   <li><b>Extraction</b> through this handler is not capped by the item's max stack size. This is the owner's
 *       internal view.</li>
 *   <li><b>External systems</b> must not see these stacks directly: expose the handler through
 *       {@link com.kuroneko87.athenaeum.api.capability.ItemAccess ItemAccess}, which by default shows and extracts at
 *       most one max-size stack per call (see its {@code allowOversizedStacks} for the explicit opt-out).</li>
 *   <li><b>Persistence:</b> {@link #serializeNBT()} and {@code SyncedItemHandler} keep the exact count
 *       ({@link LargeStacks}). A save holding more than the current limit (e.g. after a config change) is kept, never
 *       truncated; the slot then accepts no more items until it drops below the limit.</li>
 *   <li><b>Drops:</b> use {@link ItemHandlers#dropContents}, which splits stacks to vanilla sizes.</li>
 * </ul>
 *
 * @see com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler
 * <p>Stable since 1.20.1-1.2.0 (D-A71; consumers: Pyrotech's pit kiln and soaking pot). Subclasses may override the
 * {@code IItemHandler} methods and call {@code super}; {@link Limit} may gain default methods in a minor release.
 */
public class LargeItemHandler extends ObservableItemHandler {

  /**
   * Capacity rule for one slot.
   */
  public interface Limit {

    /**
     * Capacity of the slot for this item. May exceed the item's max stack size.
     */
    long limit(int slot, ItemStack stack);

    /**
     * Capacity reported by {@code getSlotLimit} when the item is unknown.
     */
    long nominal(int slot);

    /**
     * A fixed number of items, whatever the item.
     */
    static Limit items(long items) {

      return new Limit() {

        @Override
        public long limit(int slot, ItemStack stack) {

          return items;
        }

        @Override
        public long nominal(int slot) {

          return items;
        }
      };
    }

    /**
     * {@code stacks} times the max stack size of the item in question (1.12 stash/crate semantics).
     */
    static Limit stacks(int stacks) {

      return new Limit() {

        @Override
        public long limit(int slot, ItemStack stack) {

          return (long) stacks * Math.max(1, stack.getMaxStackSize());
        }

        @Override
        public long nominal(int slot) {

          return (long) stacks * 64L;
        }
      };
    }
  }

  private final Limit limit;

  /**
   * @param size  number of slots
   * @param limit how many items a slot may hold, per slot and item (counts above the item's max stack size allowed)
   */
  public LargeItemHandler(int size, Limit limit) {

    super(size, Integer.MAX_VALUE);
    this.limit = limit;
  }

  @Override
  public int getSlotLimit(int slot) {

    return clamp(this.limit.nominal(slot));
  }

  @Override
  protected int getStackLimit(int slot, @NotNull ItemStack stack) {

    return clamp(this.limit.limit(slot, stack));
  }

  @Override
  public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {

    if (stack.isEmpty() || !this.isItemValid(slot, stack)) {
      return stack;
    }
    this.validateSlotIndex(slot);
    ItemStack existing = this.stacks.get(slot);
    long room = this.getStackLimit(slot, stack);

    if (!existing.isEmpty()) {
      if (!ItemStack.isSameItemSameTags(stack, existing)) {
        return stack;
      }
      room -= existing.getCount();
    }
    if (room <= 0) {
      return stack;
    }
    int accepted = (int) Math.min(room, stack.getCount());

    if (!simulate) {
      if (existing.isEmpty()) {
        this.stacks.set(slot, stack.copyWithCount(accepted));
      } else {
        existing.grow(accepted);
      }
      this.onContentsChanged(slot);
    }
    return accepted == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - accepted);
  }

  @Override
  public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {

    if (amount <= 0) {
      return ItemStack.EMPTY;
    }
    this.validateSlotIndex(slot);
    ItemStack existing = this.stacks.get(slot);

    if (existing.isEmpty()) {
      return ItemStack.EMPTY;
    }
    int extracted = Math.min(amount, existing.getCount());

    if (!simulate) {
      if (extracted == existing.getCount()) {
        this.stacks.set(slot, ItemStack.EMPTY);
      } else {
        this.stacks.set(slot, existing.copyWithCount(existing.getCount() - extracted));
      }
      this.onContentsChanged(slot);
    }
    return existing.copyWithCount(extracted);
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
   * Loads a {@link #serializeNBT()} tag. Unlike Forge's handler this keeps the handler's capacity: slots outside it
   * are ignored.
   */
  @Override
  public void deserializeNBT(CompoundTag tag) {

    for (int slot = 0; slot < this.stacks.size(); slot++) {
      this.stacks.set(slot, ItemStack.EMPTY);
    }
    ListTag items = tag.getList("Items", Tag.TAG_COMPOUND);

    for (int i = 0; i < items.size(); i++) {
      CompoundTag item = items.getCompound(i);
      int slot = item.getInt("Slot");

      if (slot >= 0 && slot < this.stacks.size()) {
        this.stacks.set(slot, LargeStacks.load(item));
      }
    }
    this.onLoad();
  }

  private static int clamp(long value) {

    return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, value));
  }
}
