/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

/**
 * Count-safe item stack serialization (successor of 1.12 {@code StackHelper.writeLargeItemStack}/{@code readLargeItemStack}).
 *
 * <p>Minecraft 1.20.1 still stores {@code Count} as a byte in NBT and in {@link FriendlyByteBuf#writeItem}, so a stack
 * above 127 items is silently truncated by the vanilla methods. These helpers keep the exact {@code int} count:
 * <ul>
 *   <li>NBT: the vanilla tag plus {@value #COUNT_LARGE} (an int, same key as 1.12) when the count exceeds 127. The
 *       vanilla {@code Count} then holds 127, so a foreign reader sees a valid, smaller stack and never a wrapped
 *       byte.</li>
 *   <li>Network: the vanilla item encoding plus a varint count.</li>
 * </ul>
 * Every {@code count} stays a plain {@code int}; arithmetic that adds counts must use {@code long} (see
 * {@link LargeItemHandler}).
 * <p><b>Experimental</b> (D-A56, reviewed in D-A71): Athenaeum's own large-count handlers and synced entries use it, and
 * their saved format ({@code CountLarge}) is stable; this helper class itself has no direct downstream consumer yet and
 * may change in a minor release. No stable signature exposes it.
 */
@ApiStatus.Experimental
public final class LargeStacks {

  /** NBT key of the full count when it exceeds 127; same key as 1.12, part of the save format. */
  public static final String COUNT_LARGE = "CountLarge";

  /**
   * Writes {@code stack} into {@code tag} in the large-count form described above.
   *
   * @return {@code tag}
   */
  public static CompoundTag save(ItemStack stack, CompoundTag tag) {

    if (stack.getCount() > Byte.MAX_VALUE) {
      stack.copyWithCount(Byte.MAX_VALUE).save(tag);
      tag.putInt(COUNT_LARGE, stack.getCount());
    } else {
      stack.save(tag);
    }
    return tag;
  }

  /** @return the stack saved by {@link #save} (or by vanilla); the full count is restored when present */
  public static ItemStack load(CompoundTag tag) {

    ItemStack stack = ItemStack.of(tag);

    if (!stack.isEmpty() && tag.contains(COUNT_LARGE, Tag.TAG_INT)) {
      stack.setCount(tag.getInt(COUNT_LARGE));
    }
    return stack;
  }

  /** Writes {@code stack} with its full count for the network (any count up to {@code Integer.MAX_VALUE}). */
  public static void write(FriendlyByteBuf buffer, ItemStack stack) {

    if (stack.isEmpty()) {
      buffer.writeItem(ItemStack.EMPTY);
      return;
    }
    buffer.writeItem(stack.copyWithCount(1));
    buffer.writeVarInt(stack.getCount());
  }

  /** @return a stack written by {@link #write}, with its full count */
  public static ItemStack read(FriendlyByteBuf buffer) {

    ItemStack stack = buffer.readItem();

    if (!stack.isEmpty()) {
      stack.setCount(buffer.readVarInt());
    }
    return stack;
  }

  /**
   * Splits a stack into copies no larger than the item's max stack size (for drops and for handing items to code that
   * expects vanilla-sized stacks). The input is not modified. The total count is preserved.
   */
  public static List<ItemStack> split(ItemStack stack) {

    List<ItemStack> result = new ArrayList<>();

    if (stack.isEmpty()) {
      return result;
    }
    int max = Math.max(1, stack.getMaxStackSize());
    int remaining = stack.getCount();

    while (remaining > 0) {
      int count = Math.min(max, remaining);
      result.add(stack.copyWithCount(count));
      remaining -= count;
    }
    return result;
  }

  private LargeStacks() {
  }
}
