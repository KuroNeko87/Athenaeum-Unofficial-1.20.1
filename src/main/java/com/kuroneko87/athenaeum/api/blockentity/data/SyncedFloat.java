/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Float entry. Changes smaller than {@link #EPSILON} are ignored, so values recomputed every tick do not resend
 * (upstream fixes c05b432 / f7e4945).
 */
public final class SyncedFloat extends SyncedDataBase {

  /**
   * Same threshold as upstream ({@code MathConstants.FLT_EPSILON}).
   */
  public static final float EPSILON = 1.1920929E-7f;

  private float value;

  /**
   * Creates the entry, sent on the next sync tick after a change.
   *
   * @param initialValue the value before any save is loaded
   */
  public SyncedFloat(float initialValue) {

    this(initialValue, 1);
  }

  /**
   * @param initialValue the value before any save is loaded
   * @param sendInterval minimum number of sync ticks between two sends of this entry (1 = every server tick); later
   *        changes inside the interval are merged into one delta
   */
  public SyncedFloat(float initialValue, int sendInterval) {

    super(sendInterval);
    this.value = initialValue;
  }

  /** @return the current value (on the client: the last value received) */
  public float get() {

    return this.value;
  }

  /**
   * Sets the value on the logical server; changes smaller than {@link #EPSILON} are ignored (no dirty mark, no packet),
   * a change to or from NaN always counts.
   */
  public void set(float value) {

    if (Math.abs(value - this.value) > EPSILON || Float.isNaN(value) != Float.isNaN(this.value)) {
      this.value = value;
      this.markDirty();
    }
  }

  /** Adds {@code amount} (logical server, same threshold as {@link #set}) and returns the stored value. */
  public float add(float amount) {

    this.set(this.value + amount);
    return this.value;
  }

  @Override
  public void writeDelta(FriendlyByteBuf buffer) {

    buffer.writeFloat(this.value);
  }

  @Override
  public void readDelta(FriendlyByteBuf buffer) {

    this.value = buffer.readFloat();
  }

  @Override
  public Tag save() {

    return FloatTag.valueOf(this.value);
  }

  @Override
  public void load(Tag tag) {

    if (tag instanceof NumericTag numeric) {
      this.value = numeric.getAsFloat();
    }
  }
}
