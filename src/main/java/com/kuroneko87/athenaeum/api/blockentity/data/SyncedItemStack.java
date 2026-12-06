/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/**
 * Single item stack entry (successor of upstream "tile data for single item stack", 4cdb29e).
 * The stored stack is copied on {@link #set}; {@link #get} returns the live stack, which callers must not mutate
 * (use {@link #set} so the change is tracked).
 */
public final class SyncedItemStack extends SyncedDataBase {

  private ItemStack value;

  /** Creates an entry holding {@link ItemStack#EMPTY}, sent on the next sync tick after a change. */
  public SyncedItemStack() {

    this(ItemStack.EMPTY, 1);
  }

  /**
   * @param initialValue the stack before any save is loaded (copied)
   * @param sendInterval minimum number of sync ticks between two sends of this entry (1 = every server tick); later
   *        changes inside the interval are merged into one delta
   */
  public SyncedItemStack(ItemStack initialValue, int sendInterval) {

    super(sendInterval);
    this.value = initialValue.copy();
  }

  /**
   * @return the stored stack. Do not modify it: changes made in place are neither saved reliably nor sent; use
   *         {@link #set} with a copy
   */
  public ItemStack get() {

    return this.value;
  }

  /** Stores a copy of {@code value} (logical server); marks the entry dirty only if item, count or tags differ. */
  public void set(ItemStack value) {

    if (!ItemStack.matches(this.value, value)) {
      this.value = value.copy();
      this.markDirty();
    }
  }

  @Override
  public void writeDelta(FriendlyByteBuf buffer) {

    buffer.writeItem(this.value);
  }

  @Override
  public void readDelta(FriendlyByteBuf buffer) {

    this.value = buffer.readItem();
  }

  @Override
  public Tag save() {

    return this.value.save(new CompoundTag());
  }

  @Override
  public void load(Tag tag) {

    if (tag instanceof CompoundTag compound) {
      this.value = ItemStack.of(compound);
    }
  }
}
