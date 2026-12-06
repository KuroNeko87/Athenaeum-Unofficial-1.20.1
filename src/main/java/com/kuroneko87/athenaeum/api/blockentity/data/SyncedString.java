/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Objects;

/** A synced string of at most {@link #MAX_LENGTH} characters. Saved as a string tag. */
public final class SyncedString extends SyncedDataBase {

  /**
   * Maximum length sent over the network (characters).
   */
  public static final int MAX_LENGTH = 32767;

  private String value;

  /**
   * Creates the entry, sent on the next sync tick after a change.
   *
   * @param initialValue the value before any save is loaded; not null
   */
  public SyncedString(String initialValue) {

    this(initialValue, 1);
  }

  /**
   * @param initialValue the value before any save is loaded; not null
   * @param sendInterval minimum number of sync ticks between two sends of this entry (1 = every server tick); later
   *        changes inside the interval are merged into one delta
   */
  public SyncedString(String initialValue, int sendInterval) {

    super(sendInterval);
    this.value = Objects.requireNonNull(initialValue);
  }

  /** @return the current value (on the client: the last value received); never null */
  public String get() {

    return this.value;
  }

  /**
   * Sets the value on the logical server; marks the entry dirty only if it differs.
   *
   * @throws NullPointerException     if {@code value} is null
   * @throws IllegalArgumentException if it is longer than {@link #MAX_LENGTH}
   */
  public void set(String value) {

    Objects.requireNonNull(value);

    if (value.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("String longer than " + MAX_LENGTH + " characters");
    }
    if (!this.value.equals(value)) {
      this.value = value;
      this.markDirty();
    }
  }

  @Override
  public void writeDelta(FriendlyByteBuf buffer) {

    buffer.writeUtf(this.value, MAX_LENGTH);
  }

  @Override
  public void readDelta(FriendlyByteBuf buffer) {

    this.value = buffer.readUtf(MAX_LENGTH);
  }

  @Override
  public Tag save() {

    return StringTag.valueOf(this.value);
  }

  @Override
  public void load(Tag tag) {

    if (tag instanceof StringTag string) {
      this.value = string.getAsString();
    }
  }
}
