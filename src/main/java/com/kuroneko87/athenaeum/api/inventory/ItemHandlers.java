/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

/**
 * Item handler utilities (successor of the drop helpers in 1.12 {@code StackHelper}).
 */
public final class ItemHandlers {

  /**
   * Drops every item at the block's position and then empties the slots, so a second call (or a later save) can not
   * drop or keep the same items again. Oversized stacks are split into max-size stacks first, so no item entity ever
   * carries more than a vanilla stack. Call on the server only.
   *
   * <p>Slots of handlers that are not {@link IItemHandlerModifiable} are emptied through {@code extractItem}; whatever
   * they refuse to give up is neither dropped nor removed.
   */
  public static void dropContents(Level level, BlockPos pos, IItemHandler... handlers) {

    if (level.isClientSide()) {
      return;
    }
    for (IItemHandler handler : handlers) {
      for (int slot = 0; slot < handler.getSlots(); slot++) {
        ItemStack stack = take(handler, slot);

        for (ItemStack part : LargeStacks.split(stack)) {
          Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, part);
        }
      }
    }
  }

  /**
   * @return true when no slot holds an item
   */
  public static boolean isEmpty(IItemHandler handler) {

    for (int slot = 0; slot < handler.getSlots(); slot++) {
      if (!handler.getStackInSlot(slot).isEmpty()) {
        return false;
      }
    }
    return true;
  }

  private static ItemStack take(IItemHandler handler, int slot) {

    if (handler instanceof IItemHandlerModifiable modifiable) {
      ItemStack stack = modifiable.getStackInSlot(slot).copy();
      modifiable.setStackInSlot(slot, ItemStack.EMPTY);
      return stack;
    }
    ItemStack stack = handler.getStackInSlot(slot);
    return stack.isEmpty() ? ItemStack.EMPTY : handler.extractItem(slot, stack.getCount(), false);
  }

  private ItemHandlers() {
  }
}
