/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

/** A synced {@code int}. Saved as an int tag; only real changes mark it dirty. */
public final class SyncedInt extends SyncedDataBase {

  private int value;

  /**
   * Creates the entry, sent on the next sync tick after a change.
   *
   * @param initialValue the value before any save is loaded
   */
  public SyncedInt(int initialValue) {

    this(initialValue, 1);
  }

  /**
   * @param initialValue the value before any save is loaded
   * @param sendInterval minimum number of sync ticks between two sends of this entry (1 = every server tick); later
   *        changes inside the interval are merged into one delta
   */
  public SyncedInt(int initialValue, int sendInterval) {

    super(sendInterval);
    this.value = initialValue;
  }

  /** @return the current value (on the client: the last value received) */
  public int get() {

    return this.value;
  }

  /** Sets the value on the logical server; marks the entry dirty only if it differs. */
  public void set(int value) {

    if (this.value != value) {
      this.value = value;
      this.markDirty();
    }
  }

  /**
   * Adds {@code amount} (logical server) and returns the new value; overflow wraps as Java {@code int} arithmetic.
   */
  public int add(int amount) {

    this.set(this.value + amount);
    return this.value;
  }

  @Override
  public void writeDelta(FriendlyByteBuf buffer) {

    buffer.writeVarInt(this.value);
  }

  @Override
  public void readDelta(FriendlyByteBuf buffer) {

    this.value = buffer.readVarInt();
  }

  @Override
  public Tag save() {

    return IntTag.valueOf(this.value);
  }

  @Override
  public void load(Tag tag) {

    if (tag instanceof NumericTag numeric) {
      this.value = numeric.getAsInt();
    }
  }
}
