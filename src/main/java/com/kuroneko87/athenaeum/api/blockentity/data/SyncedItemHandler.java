/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import com.kuroneko87.athenaeum.api.inventory.LargeStacks;
import com.kuroneko87.athenaeum.api.inventory.ObservableItemHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import java.util.BitSet;

/**
 * Item handler entry: persists the handler and sends only the slots that changed (1.16 {@code TileDataItemStackHandler}).
 *
 * <p>Saves keep the handler's capacity: slots beyond it in an old save are ignored and missing slots stay empty
 * (Forge's {@code deserializeNBT} would resize the handler instead).
 *
 * <p>Counts are exact for any size ({@link LargeStacks}: {@code CountLarge} in NBT, a varint on the wire), so the entry
 * also serves {@link com.kuroneko87.athenaeum.api.inventory.LargeItemHandler}.
 */
public final class SyncedItemHandler extends SyncedDataBase {

  private final ObservableItemHandler handler;
  private final BitSet dirtySlots;
  private boolean applying;

  /**
   * Syncs and saves the handler's slots; deltas carry only the slots that changed, counts above 127 included.
   *
   * @param handler the block entity's own handler; the entry registers itself as its listener
   */
  public SyncedItemHandler(ObservableItemHandler handler) {

    this(handler, 1);
  }

  /**
   * @param handler the block entity's own handler; the entry registers itself as its listener
   * @param sendInterval minimum number of sync ticks between two sends of this entry (1 = every server tick); later
   *        changes inside the interval are merged into one delta
   */
  public SyncedItemHandler(ObservableItemHandler handler, int sendInterval) {

    super(sendInterval);
    this.handler = handler;
    this.dirtySlots = new BitSet(handler.getSlots());
    handler.addListener((h, slot) -> {
      if (!this.applying) {
        this.dirtySlots.set(slot);
        this.markDirty();
      }
    });
  }

  /** @return the synced handler; change it on the logical server (client copies are overwritten by the next sync) */
  public ObservableItemHandler handler() {

    return this.handler;
  }

  @Override
  public void clearDirty() {

    super.clearDirty();
    this.dirtySlots.clear();
  }

  @Override
  public void writeDelta(FriendlyByteBuf buffer) {

    buffer.writeVarInt(this.dirtySlots.cardinality());

    for (int slot = this.dirtySlots.nextSetBit(0); slot >= 0; slot = this.dirtySlots.nextSetBit(slot + 1)) {
      buffer.writeVarInt(slot);
      LargeStacks.write(buffer, this.handler.getStackInSlot(slot));
    }
  }

  @Override
  public void readDelta(FriendlyByteBuf buffer) {

    int count = buffer.readVarInt();
    this.applying = true;

    try {
      for (int i = 0; i < count; i++) {
        int slot = buffer.readVarInt();
        ItemStack stack = LargeStacks.read(buffer);

        if (slot >= 0 && slot < this.handler.getSlots()) {
          this.handler.setStackInSlot(slot, stack);
        }
      }
    } finally {
      this.applying = false;
    }
  }

  @Override
  public Tag save() {

    ListTag items = new ListTag();

    for (int slot = 0; slot < this.handler.getSlots(); slot++) {
      ItemStack stack = this.handler.getStackInSlot(slot);

      if (!stack.isEmpty()) {
        CompoundTag item = new CompoundTag();
        item.putInt("Slot", slot);
        LargeStacks.save(stack, item);
        items.add(item);
      }
    }
    return items;
  }

  @Override
  public void load(Tag tag) {

    if (!(tag instanceof ListTag items)) {
      return;
    }
    this.applying = true;

    try {
      for (int slot = 0; slot < this.handler.getSlots(); slot++) {
        this.handler.setStackInSlot(slot, ItemStack.EMPTY);
      }
      for (int i = 0; i < items.size(); i++) {
        CompoundTag item = items.getCompound(i);
        int slot = item.getInt("Slot");

        if (slot >= 0 && slot < this.handler.getSlots()) {
          this.handler.setStackInSlot(slot, LargeStacks.load(item));
        }
      }
    } finally {
      this.applying = false;
    }
  }
}
