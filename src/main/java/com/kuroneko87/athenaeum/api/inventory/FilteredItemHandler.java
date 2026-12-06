/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Observable handler that only accepts items its filter allows (successor of the 1.12 Pyrotech handlers that
 * overrode {@code isItemValid}, and of {@code PredicateSlotItemHandler} for menus).
 *
 * <p>The filter is checked on every insert, including the owner's own, so the slot can never hold an item the filter
 * rejects through {@code insertItem}. {@link #setStackInSlot} is the owner's unchecked path (loading, sync,
 * recipe results) and is not filtered. Extraction is not filtered here: restrict it per side with
 * {@link com.kuroneko87.athenaeum.api.capability.ItemAccess ItemAccess}.
 */
public class FilteredItemHandler extends ObservableItemHandler {

  /**
   * Per-slot insertion rule.
   */
  @FunctionalInterface
  public interface SlotFilter {

    /** @return whether {@code stack} may be inserted into {@code slot} */
    boolean test(int slot, ItemStack stack);

    /** @return a rule that applies {@code filter} to every slot */
    static SlotFilter all(ItemFilter filter) {

      return (slot, stack) -> filter.test(stack);
    }
  }

  private final SlotFilter filter;

  /**
   * Creates {@code size} slots of up to 64 items (and the item's max stack size) accepting what {@code filter} accepts.
   */
  public FilteredItemHandler(int size, ItemFilter filter) {

    this(size, 64, SlotFilter.all(filter));
  }

  /** Creates {@code size} slots of up to {@code slotLimit} items accepting what {@code filter} accepts. */
  public FilteredItemHandler(int size, int slotLimit, ItemFilter filter) {

    this(size, slotLimit, SlotFilter.all(filter));
  }

  /** Creates {@code size} slots of up to {@code slotLimit} items with a per-slot rule. */
  public FilteredItemHandler(int size, int slotLimit, SlotFilter filter) {

    super(size, slotLimit);
    this.filter = filter;
  }

  @Override
  public boolean isItemValid(int slot, @NotNull ItemStack stack) {

    return !stack.isEmpty() && this.filter.test(slot, stack);
  }
}
