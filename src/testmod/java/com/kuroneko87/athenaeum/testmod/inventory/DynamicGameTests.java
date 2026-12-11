/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler;
import com.kuroneko87.athenaeum.api.inventory.DynamicItemHandler;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Athenaeum 1.2.0 {@link DynamicItemHandler} contract (D-A68): growth on writes past the end, tolerant reads past the
 * end, {@code insert} across slots (merging, unstackable items, refusal, simulation), persistence with the size and
 * exact counts, and {@link SyncedItemHandler} saving and syncing grown slots.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DynamicGameTests {

  private static final String T = "empty";

  /** Writes past the end add slots; reads and extracts past the end return empty; negative indices throw. */
  @GameTest(template = T, batch = "dynamic")
  public static void dynamicGrowthAndRange(GameTestHelper helper) {

    DynamicItemHandler h = new DynamicItemHandler(2);
    check(h.getSlots() == 2 && h.getStackInSlot(5).isEmpty() && h.extractItem(5, 64, false).isEmpty() && h.getSlots() == 2,
        "reads past the end are empty and add nothing");
    check(h.insertItem(4, new ItemStack(Items.STONE, 3), false).isEmpty() && h.getSlots() == 5 && h.getStackInSlot(4).getCount() == 3,
        "insert at slot 4 grows to 5 slots");
    h.setStackInSlot(7, new ItemStack(Items.DIRT));
    check(h.getSlots() == 8 && h.getStackInSlot(7).is(Items.DIRT), "set at slot 7 grows to 8 slots");
    check(h.extractItem(4, 2, false).getCount() == 2 && h.getStackInSlot(4).getCount() == 1 && h.getSlots() == 8, "extract keeps the size");
    expectThrow(() -> h.getStackInSlot(-1), "getStackInSlot(-1)");
    expectThrow(() -> h.insertItem(-1, new ItemStack(Items.STONE), false), "insertItem(-1)");
    expectThrow(() -> new DynamicItemHandler(-1), "a negative initial size");
    DynamicItemHandler zero = new DynamicItemHandler(0);
    check(zero.getSlots() == 0 && zero.insert(new ItemStack(Items.STONE), false).isEmpty() && zero.getSlots() == 1, "starts from 0 slots");
    helper.succeed();
  }

  /**
   * {@code insert}: merges into matching stacks, then fills and adds slots; unstackable items take one slot each; a
   * simulation changes nothing; an item the handler refuses comes back and adds no slot.
   */
  @GameTest(template = T, batch = "dynamic")
  public static void dynamicInsertAcrossSlots(GameTestHelper helper) {

    DynamicItemHandler h = new DynamicItemHandler(1);
    check(h.insert(new ItemStack(Items.STONE, 40), false).isEmpty() && h.getSlots() == 1, "40 stone in slot 0");
    check(h.insert(new ItemStack(Items.STONE, 40), false).isEmpty() && h.getSlots() == 2
        && h.getStackInSlot(0).getCount() == 64 && h.getStackInSlot(1).getCount() == 16, "merge to 64, the rest in a new slot");
    check(h.insert(new ItemStack(Items.SADDLE, 1), false).isEmpty() && h.insert(new ItemStack(Items.SADDLE, 1), false).isEmpty()
        && h.getSlots() == 4 && h.getStackInSlot(2).is(Items.SADDLE) && h.getStackInSlot(3).is(Items.SADDLE), "unstackable: one slot each");
    check(h.totalItemCount() == 82 && !h.isEmpty(), "total " + h.totalItemCount());
    check(h.insert(new ItemStack(Items.SADDLE, 1), true).isEmpty() && h.insert(new ItemStack(Items.STONE, 500), true).isEmpty()
        && h.getSlots() == 4 && h.totalItemCount() == 82, "simulation accepts and changes nothing");

    DynamicItemHandler noDirt = new DynamicItemHandler(1) {

      @Override
      public boolean isItemValid(int slot, @NotNull ItemStack stack) {

        return !stack.is(Items.DIRT);
      }
    };
    ItemStack dirt = new ItemStack(Items.DIRT, 5);
    check(noDirt.insert(dirt, false).getCount() == 5 && noDirt.getSlots() == 1, "refused item returned, no slot added");
    check(noDirt.insert(dirt, true).getCount() == 5 && noDirt.getSlots() == 1, "refused in simulation too");
    check(noDirt.insert(ItemStack.EMPTY, false).isEmpty() && noDirt.getSlots() == 1, "empty insert");
    helper.succeed();
  }

  /** Content changes notify listeners; growth alone (a simulated insert past the end) notifies nobody. */
  @GameTest(template = T, batch = "dynamic")
  public static void dynamicNotifications(GameTestHelper helper) {

    DynamicItemHandler h = new DynamicItemHandler(1);
    AtomicInteger calls = new AtomicInteger();
    h.addListener((handler, slot) -> calls.incrementAndGet());
    h.insertItem(3, new ItemStack(Items.STONE), true);
    check(calls.get() == 0 && h.getSlots() == 4, "simulated insert grows silently (1.12)");
    h.insert(new ItemStack(Items.SADDLE), false);
    h.insert(new ItemStack(Items.SADDLE), false);
    check(calls.get() == 2, "one notification per placed stack: " + calls.get());
    helper.succeed();
  }

  /** Save and load keep the size and exact counts; Forge's format (no Size) grows to the highest slot. */
  @GameTest(template = T, batch = "dynamic")
  public static void dynamicPersistence(GameTestHelper helper) {

    DynamicItemHandler h = new DynamicItemHandler(1);
    h.setStackInSlot(2, new ItemStack(Items.STONE, 200)); // past the limits on purpose: counts are kept exactly
    h.setStackInSlot(5, new ItemStack(Items.SADDLE));
    CompoundTag tag = h.serializeNBT();
    DynamicItemHandler loaded = new DynamicItemHandler(1);
    loaded.deserializeNBT(tag);
    check(loaded.getSlots() == 6 && loaded.getStackInSlot(2).getCount() == 200 && loaded.getStackInSlot(5).is(Items.SADDLE)
        && loaded.getStackInSlot(0).isEmpty(), "round trip keeps size and counts");

    CompoundTag forge = tag.copy();
    forge.remove("Size");
    DynamicItemHandler fromForge = new DynamicItemHandler(1);
    fromForge.deserializeNBT(forge);
    check(fromForge.getSlots() == 6 && fromForge.getStackInSlot(5).is(Items.SADDLE), "no Size: grown to the highest slot");

    DynamicItemHandler big = new DynamicItemHandler(9);
    big.deserializeNBT(new DynamicItemHandler(2).serializeNBT());
    check(big.getSlots() == 2, "the saved size wins over the initial size");
    helper.succeed();
  }

  /** SyncedItemHandler: deltas create the grown slots on the client copy; save/load restore them; corrupt indices ignored. */
  @GameTest(template = T, batch = "dynamic")
  public static void dynamicSyncAndSave(GameTestHelper helper) {

    DynamicItemHandler server = new DynamicItemHandler(1);
    SyncedItemHandler serverEntry = new SyncedItemHandler(server);
    DynamicItemHandler client = new DynamicItemHandler(1);
    SyncedItemHandler clientEntry = new SyncedItemHandler(client);

    for (int i = 0; i < 3; i++) {
      server.insert(new ItemStack(Items.SADDLE), false);
    }
    FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
    serverEntry.writeDelta(buffer);
    serverEntry.clearDirty();
    clientEntry.readDelta(buffer);
    check(client.getSlots() == 3 && client.getStackInSlot(2).is(Items.SADDLE), "client copy grew to 3 slots: " + client.getSlots());

    DynamicItemHandler restored = new DynamicItemHandler(1);
    new SyncedItemHandler(restored).load(serverEntry.save());
    check(restored.getSlots() == 3 && restored.getStackInSlot(0).is(Items.SADDLE) && restored.getStackInSlot(2).is(Items.SADDLE),
        "load restores the grown slots");

    ListTag corrupt = new ListTag();
    CompoundTag item = new CompoundTag();
    item.putInt("Slot", SyncedItemHandler.MAX_DYNAMIC_SLOTS);
    new ItemStack(Items.STONE).save(item);
    corrupt.add(item);
    DynamicItemHandler guarded = new DynamicItemHandler(1);
    new SyncedItemHandler(guarded).load(corrupt);
    check(guarded.getSlots() == 1 && guarded.isEmpty(), "a slot index past the guard is ignored");
    helper.succeed();
  }

  // ------------------------------------------------------------------ helpers

  private static void check(boolean condition, String what) {

    if (!condition) {
      throw new GameTestAssertException(what);
    }
  }

  private static void expectThrow(Runnable call, String what) {

    try {
      call.run();
    } catch (RuntimeException expected) {
      return;
    }
    throw new GameTestAssertException(what + " must throw");
  }

  private DynamicGameTests() {
  }
}
