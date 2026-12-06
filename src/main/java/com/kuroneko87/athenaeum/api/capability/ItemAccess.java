/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.capability;

import com.kuroneko87.athenaeum.api.inventory.ItemFilter;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import java.util.Objects;

/**
 * What external code may do with an item handler through one capability face. Immutable; every method returns a new
 * rule.
 *
 * <h2>Semantics of the handler that other mods receive</h2>
 * <ul>
 *   <li><b>Insert</b> succeeds only if the insert rule accepts the stack for that slot <i>and</i> the backing handler
 *       accepts it (its filters and limits still apply). {@code isItemValid} reports the same combination.</li>
 *   <li><b>Extract</b> succeeds only if the extract rule accepts the stack currently in the slot.</li>
 *   <li><b>Simulation</b> applies exactly the same checks as execution and never changes anything.</li>
 *   <li><b>Oversized stacks:</b> by default a slot holding more than the item's max stack size is shown as one
 *       max-size stack and at most one max-size stack is extracted per call, so no external system ever receives an
 *       oversized {@link ItemStack}. {@link #allowOversizedStacks()} turns this off explicitly.</li>
 *   <li><b>Slot range:</b> {@link #slots(int, int)} exposes only part of the handler; external slot 0 is the first
 *       slot of the range. Rules receive the backing handler's slot index.</li>
 *   <li><b>Server-authoritative:</b> on the client, and once the block entity is removed, unloaded, rotated (for
 *       orientation-dependent faces) or its module disabled, the handler refuses every change (see
 *       {@link ManagedCapabilities}).</li>
 * </ul>
 */
public final class ItemAccess {

  /**
   * Rule over a backing-handler slot and a stack (the stack offered for insertion, or the stack in the slot for
   * extraction).
   */
  @FunctionalInterface
  public interface SlotRule {

    /** Accepts everything. */
    SlotRule ALWAYS = (slot, stack) -> true;
    /** Accepts nothing. */
    SlotRule NEVER = (slot, stack) -> false;

    /**
     * @param slot  the backing handler's slot index (not the external index of a narrowed range)
     * @param stack the stack offered for insertion, or the stack in the slot for extraction; do not modify it
     * @return whether the operation may proceed
     */
    boolean test(int slot, ItemStack stack);

    /** @return a rule that applies {@code filter} to the stack in every slot */
    static SlotRule of(ItemFilter filter) {

      return (slot, stack) -> filter.test(stack);
    }

    /** @return a rule that accepts only what both rules accept */
    default SlotRule and(SlotRule other) {

      return (slot, stack) -> this.test(slot, stack) && other.test(slot, stack);
    }
  }

  private final IItemHandler handler;
  private final SlotRule insert;
  private final SlotRule extract;
  private final int fromSlot;
  private final int toSlot;
  private final boolean oversized;

  private ItemAccess(IItemHandler handler, SlotRule insert, SlotRule extract, int fromSlot, int toSlot, boolean oversized) {

    this.handler = Objects.requireNonNull(handler);
    this.insert = insert;
    this.extract = extract;
    this.fromSlot = fromSlot;
    this.toSlot = toSlot;
    this.oversized = oversized;
  }

  /** @return access that lets external code insert and extract everything the handler itself accepts */
  public static ItemAccess full(IItemHandler handler) {

    return new ItemAccess(handler, SlotRule.ALWAYS, SlotRule.ALWAYS, 0, -1, false);
  }

  /** @return access that only inserts (an input inventory); extraction returns empty */
  public static ItemAccess insertOnly(IItemHandler handler) {

    return new ItemAccess(handler, SlotRule.ALWAYS, SlotRule.NEVER, 0, -1, false);
  }

  /** @return access that only extracts (an output inventory); insertion returns the stack unchanged */
  public static ItemAccess extractOnly(IItemHandler handler) {

    return new ItemAccess(handler, SlotRule.NEVER, SlotRule.ALWAYS, 0, -1, false);
  }

  /**
   * Contents are visible (e.g. to display mods), nothing can be inserted or extracted.
   */
  public static ItemAccess readOnly(IItemHandler handler) {

    return new ItemAccess(handler, SlotRule.NEVER, SlotRule.NEVER, 0, -1, false);
  }

  /**
   * Narrows insertion (combined with any existing insert rule).
   */
  public ItemAccess insertIf(SlotRule rule) {

    return new ItemAccess(this.handler, this.insert.and(rule), this.extract, this.fromSlot, this.toSlot, this.oversized);
  }

  /** Narrows insertion to stacks {@code filter} accepts (combined with any existing insert rule). */
  public ItemAccess insertIf(ItemFilter filter) {

    return this.insertIf(SlotRule.of(filter));
  }

  /**
   * Narrows extraction (combined with any existing extract rule). The rule sees the stack currently in the slot.
   */
  public ItemAccess extractIf(SlotRule rule) {

    return new ItemAccess(this.handler, this.insert, this.extract.and(rule), this.fromSlot, this.toSlot, this.oversized);
  }

  /** Narrows extraction to slots whose current stack {@code filter} accepts (combined with any existing rule). */
  public ItemAccess extractIf(ItemFilter filter) {

    return this.extractIf(SlotRule.of(filter));
  }

  /**
   * Exposes only backing slots {@code [from, to)}.
   */
  public ItemAccess slots(int from, int to) {

    if (from < 0 || to < from || to > this.handler.getSlots()) {
      throw new IllegalArgumentException("slot range [" + from + ", " + to + ") outside 0.." + this.handler.getSlots());
    }
    return new ItemAccess(this.handler, this.insert, this.extract, from, to, this.oversized);
  }

  /**
   * Shows and extracts stacks larger than the item's max stack size unchanged. Only for consumers known to handle
   * oversized stacks.
   */
  public ItemAccess allowOversizedStacks() {

    return new ItemAccess(this.handler, this.insert, this.extract, this.fromSlot, this.toSlot, true);
  }

  /** @return the backing handler (the block entity's own); external code receives a guarded view, never this */
  public IItemHandler handler() {

    return this.handler;
  }

  /** @return the combined insert rule, for inspection and tests */
  public SlotRule insertRule() {

    return this.insert;
  }

  /** @return the combined extract rule, for inspection and tests */
  public SlotRule extractRule() {

    return this.extract;
  }

  /** @return the first backing slot exposed (0 unless narrowed by {@link #slots}) */
  public int fromSlot() {

    return this.fromSlot;
  }

  /**
   * @return the exclusive end of the exposed range, resolved against the handler's current size
   */
  public int toSlot() {

    return this.toSlot < 0 ? this.handler.getSlots() : this.toSlot;
  }

  /**
   * @return whether stacks above the item's max stack size are passed through unchanged (see {@link #allowOversizedStacks})
   */
  public boolean oversizedStacksAllowed() {

    return this.oversized;
  }
}
