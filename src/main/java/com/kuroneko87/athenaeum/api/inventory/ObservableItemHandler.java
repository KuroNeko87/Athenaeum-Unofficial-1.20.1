/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link ItemStackHandler} that notifies listeners of every slot change (insert, extract, set).
 * Successor of 1.12/1.16 {@code ObservableStackHandler}.
 *
 * <p>Side: common. Listeners run on the thread that changed the handler (the main thread of the owning side).
 */
public class ObservableItemHandler extends ItemStackHandler {

  /** Notified after a slot changes through insert, extract or {@code setStackInSlot} (not by {@code deserializeNBT}). */
  @FunctionalInterface
  public interface Listener {

    /**
     * @param handler the changed handler
     * @param slot    the slot that changed
     */
    void onContentsChanged(ObservableItemHandler handler, int slot);
  }

  private final List<Listener> listeners = new ArrayList<>(2);
  private final int slotLimit;

  /** Creates {@code size} slots of up to 64 items (and the item's max stack size). */
  public ObservableItemHandler(int size) {

    this(size, 64);
  }

  /**
   * @param slotLimit the most items one slot holds; the item's own max stack size still applies (use
   *                  {@link LargeItemHandler} to exceed it)
   */
  public ObservableItemHandler(int size, int slotLimit) {

    super(size);

    if (slotLimit < 1) {
      throw new IllegalArgumentException("slot limit must be at least 1: " + slotLimit);
    }
    this.slotLimit = slotLimit;
  }

  @Override
  public int getSlotLimit(int slot) {

    return this.slotLimit;
  }

  /**
   * Adds a listener (kept for the handler's life; there is no removal: listeners belong to the same owner).
   *
   * @return this handler
   */
  public ObservableItemHandler addListener(Listener listener) {

    this.listeners.add(listener);
    return this;
  }

  @Override
  protected void onContentsChanged(int slot) {

    for (int i = 0; i < this.listeners.size(); i++) {
      this.listeners.get(i).onContentsChanged(this, slot);
    }
    super.onContentsChanged(slot);
  }
}
