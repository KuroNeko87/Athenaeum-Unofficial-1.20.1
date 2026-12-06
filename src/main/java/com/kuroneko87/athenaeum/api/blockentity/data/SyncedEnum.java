/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Objects;

/**
 * Enum entry. Saved by constant <em>name</em> (stable when constants are reordered); an unknown name in a save
 * keeps the current value. Sent by ordinal (both sides run the same code).
 */
public final class SyncedEnum<E extends Enum<E>> extends SyncedDataBase {

  private final Class<E> type;
  private E value;

  /**
   * Creates the entry, sent on the next sync tick after a change.
   *
   * @param type         the enum class (saved by name: renaming a constant loses saved values; sent by ordinal)
   * @param initialValue the value before any save is loaded; also the fallback for unknown saved names
   */
  public SyncedEnum(Class<E> type, E initialValue) {

    this(type, initialValue, 1);
  }

  /**
   * @param type         the enum class (saved by constant name, sent by ordinal)
   * @param initialValue the value before any save is loaded; also the fallback for unknown saved names
   * @param sendInterval minimum number of sync ticks between two sends of this entry (1 = every server tick); later
   *        changes inside the interval are merged into one delta
   */
  public SyncedEnum(Class<E> type, E initialValue, int sendInterval) {

    super(sendInterval);
    this.type = type;
    this.value = Objects.requireNonNull(initialValue);
  }

  /** @return the current constant (on the client: the last one received); never null */
  public E get() {

    return this.value;
  }

  /** Sets the constant on the logical server; marks the entry dirty only if it differs. */
  public void set(E value) {

    Objects.requireNonNull(value);

    if (this.value != value) {
      this.value = value;
      this.markDirty();
    }
  }

  @Override
  public void writeDelta(FriendlyByteBuf buffer) {

    buffer.writeEnum(this.value);
  }

  @Override
  public void readDelta(FriendlyByteBuf buffer) {

    this.value = buffer.readEnum(this.type);
  }

  @Override
  public Tag save() {

    return StringTag.valueOf(this.value.name());
  }

  @Override
  public void load(Tag tag) {

    if (tag instanceof StringTag string) {
      for (E constant : this.type.getEnumConstants()) {
        if (constant.name().equals(string.getAsString())) {
          this.value = constant;
          return;
        }
      }
    }
  }
}
