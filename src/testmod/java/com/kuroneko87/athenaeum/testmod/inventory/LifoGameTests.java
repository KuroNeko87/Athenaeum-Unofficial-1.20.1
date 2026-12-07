/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler;
import com.kuroneko87.athenaeum.api.inventory.ItemFilter;
import com.kuroneko87.athenaeum.api.inventory.LargeStacks;
import com.kuroneko87.athenaeum.api.inventory.LifoItemHandler;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * Athenaeum 1.1.0 {@link LifoItemHandler} contract (D-42 refinements): ordering, requested-slot handling and invalid
 * indices, simulation, filter and capability interplay, gaps after direct modification or loading, notifications and
 * sync, empty and full, persistence and conservation, and real vanilla hoppers as representative automation.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LifoGameTests {

  private static final String T = "empty";
  private static final BlockPos POS = new BlockPos(1, 1, 1);
  private static final Item[] LOGS = {Items.OAK_LOG, Items.BIRCH_LOG, Items.SPRUCE_LOG, Items.JUNGLE_LOG};

  /** push fills slots 0, 1, 2 in order; pop returns them in reverse; each takes or gives exactly one item. */
  @GameTest(template = T, batch = "lifo")
  public static void lifoOrderAndAmounts(GameTestHelper helper) {

    LifoItemHandler h = new LifoItemHandler(4);
    ItemStack rest = h.push(new ItemStack(Items.OAK_LOG, 5), false);
    check(rest.getCount() == 4 && rest.is(Items.OAK_LOG), "push takes one item and returns the rest: " + rest);
    h.push(new ItemStack(Items.BIRCH_LOG), false);
    h.push(new ItemStack(Items.SPRUCE_LOG), false);
    check(h.getStackInSlot(0).is(Items.OAK_LOG) && h.getStackInSlot(1).is(Items.BIRCH_LOG) && h.getStackInSlot(2).is(Items.SPRUCE_LOG)
        && h.getStackInSlot(3).isEmpty(), "bottom-up order " + dump(h));
    check(h.count() == 3 && h.topIndex() == 2 && h.firstEmptyIndex() == 3 && h.top().is(Items.SPRUCE_LOG), "queries " + dump(h));
    check(h.pop(false).is(Items.SPRUCE_LOG) && h.pop(false).is(Items.BIRCH_LOG) && h.pop(false).is(Items.OAK_LOG), "reverse order");
    check(h.pop(false).isEmpty() && h.isEmpty() && h.topIndex() == -1 && h.top().isEmpty(), "empty after three pops");
    check(h.getSlotLimit(0) == 1, "slot limit is 1");
    helper.succeed();
  }

  /** IItemHandler acts only on the slot it names: inserts only at the first empty slot, extracts only from the top. */
  @GameTest(template = T, batch = "lifo")
  public static void lifoPerSlotContract(GameTestHelper helper) {

    LifoItemHandler h = new LifoItemHandler(4);
    ItemStack log = new ItemStack(Items.OAK_LOG, 3);
    check(h.insertItem(2, log, false) == log && h.isEmpty(), "insert into a non-first-empty slot is refused unchanged");
    check(h.insertItem(0, log, false).getCount() == 2 && h.getStackInSlot(0).getCount() == 1, "insert at slot 0 (first empty) takes one");
    check(h.insertItem(0, log, false) == log, "slot 0 is now filled: refused");
    check(h.insertItem(1, new ItemStack(Items.BIRCH_LOG), false).isEmpty(), "insert at slot 1 (first empty)");
    check(h.extractItem(0, 64, false).isEmpty() && h.getStackInSlot(0).is(Items.OAK_LOG), "extract below the top is refused");
    ItemStack got = h.extractItem(1, 64, false);
    check(got.is(Items.BIRCH_LOG) && got.getCount() == 1 && h.getStackInSlot(1).isEmpty(), "extract from the top gives one item: " + got);
    check(h.extractItem(0, 0, false).isEmpty() && h.getStackInSlot(0).is(Items.OAK_LOG), "amount 0 gives nothing");
    check(h.getStackInSlot(0).is(Items.OAK_LOG) && h.extractItem(0, 1, false).is(Items.OAK_LOG), "what getStackInSlot shows is what extract gives");
    for (int bad : new int[]{-1, 4}) {
      expectThrow(() -> h.insertItem(bad, new ItemStack(Items.OAK_LOG), false), "insertItem slot " + bad);
      expectThrow(() -> h.extractItem(bad, 1, false), "extractItem slot " + bad);
      expectThrow(() -> h.getStackInSlot(bad), "getStackInSlot slot " + bad);
    }
    helper.succeed();
  }

  /** Simulation returns what the real call returns, changes nothing and notifies nobody. */
  @GameTest(template = T, batch = "lifo")
  public static void lifoSimulation(GameTestHelper helper) {

    LifoItemHandler h = new LifoItemHandler(2);
    List<Integer> changed = new ArrayList<>();
    h.addListener((handler, slot) -> changed.add(slot));
    h.push(new ItemStack(Items.OAK_LOG), false);
    changed.clear();
    CompoundTag before = h.serializeNBT();
    ItemStack simPush = h.push(new ItemStack(Items.BIRCH_LOG, 2), true);
    ItemStack simInsert = h.insertItem(1, new ItemStack(Items.BIRCH_LOG, 2), true);
    ItemStack simPop = h.pop(true);
    ItemStack simExtract = h.extractItem(0, 1, true);
    check(h.serializeNBT().equals(before) && changed.isEmpty(), "simulation changed nothing and notified nobody " + changed);
    check(simPush.getCount() == 1 && simInsert.getCount() == 1 && simPop.is(Items.OAK_LOG) && simExtract.is(Items.OAK_LOG), "simulated results");
    check(h.push(new ItemStack(Items.BIRCH_LOG, 2), false).getCount() == simPush.getCount(), "real push returns what was simulated");
    check(h.pop(false).is(Items.BIRCH_LOG), "real pop after simulation");
    helper.succeed();
  }

  /** The filter is position-independent; push and insert refuse rejected items; full and empty behave as documented. */
  @GameTest(template = T, batch = "lifo")
  public static void lifoFilterFullEmpty(GameTestHelper helper) {

    LifoItemHandler h = new LifoItemHandler(2, ItemFilter.tag(ItemTags.LOGS));
    ItemStack dirt = new ItemStack(Items.DIRT);
    check(!h.isItemValid(0, dirt) && !h.isItemValid(1, dirt) && h.isItemValid(1, new ItemStack(Items.OAK_LOG)), "isItemValid is the filter only");
    check(!h.isItemValid(0, ItemStack.EMPTY), "empty stack is not valid");
    check(h.push(dirt, false) == dirt && h.insertItem(0, dirt, false) == dirt && h.isEmpty(), "rejected item refused");
    check(h.push(ItemStack.EMPTY, false).isEmpty() && h.isEmpty(), "pushing nothing changes nothing");
    h.push(new ItemStack(Items.OAK_LOG), false);
    h.push(new ItemStack(Items.OAK_LOG), false);
    ItemStack more = new ItemStack(Items.OAK_LOG, 3);
    check(h.isFull() && h.firstEmptyIndex() == -1 && h.push(more, false) == more, "full stack returns the whole stack");
    check(h.insertItem(0, more, false) == more && h.insertItem(1, more, false) == more, "no slot accepts when full");
    h.pop(false);
    h.pop(false);
    check(h.pop(false).isEmpty() && h.extractItem(0, 1, false).isEmpty(), "empty stack gives nothing");
    helper.succeed();
  }

  /** setStackInSlot and loading may leave gaps; push fills the lowest gap, the top is the highest slot; compact closes gaps. */
  @GameTest(template = T, batch = "lifo")
  public static void lifoGapsAndCompact(GameTestHelper helper) {

    LifoItemHandler h = new LifoItemHandler(4);
    h.setStackInSlot(1, new ItemStack(Items.OAK_LOG));
    h.setStackInSlot(3, new ItemStack(Items.BIRCH_LOG));
    check(h.count() == 2 && h.topIndex() == 3 && h.firstEmptyIndex() == 0, "gap queries " + dump(h));
    h.push(new ItemStack(Items.SPRUCE_LOG), false);
    check(h.getStackInSlot(0).is(Items.SPRUCE_LOG), "push fills the lowest gap " + dump(h));
    check(h.extractItem(1, 1, false).isEmpty(), "extract is still only from the top");

    CompoundTag gapped = h.serializeNBT();
    LifoItemHandler loaded = new LifoItemHandler(4);
    loaded.deserializeNBT(gapped);
    List<Integer> changed = new ArrayList<>();
    loaded.addListener((handler, slot) -> changed.add(slot));
    check(loaded.getStackInSlot(2).isEmpty() && loaded.topIndex() == 3, "loading keeps the gap " + dump(loaded));
    loaded.compact();
    check(loaded.getStackInSlot(0).is(Items.SPRUCE_LOG) && loaded.getStackInSlot(1).is(Items.OAK_LOG) && loaded.getStackInSlot(2).is(Items.BIRCH_LOG)
        && loaded.getStackInSlot(3).isEmpty(), "compact keeps the order " + dump(loaded));
    check(changed.contains(2) && changed.contains(3) && !changed.contains(0) && !changed.contains(1), "compact notifies only changed slots " + changed);
    helper.succeed();
  }

  /** One push or pop notifies exactly its slot, and the synced entry sends just that slot. */
  @GameTest(template = T, batch = "lifo")
  public static void lifoNotificationsAndSync(GameTestHelper helper) {

    LifoItemHandler h = new LifoItemHandler(4);
    SyncedItemHandler synced = new SyncedItemHandler(h);
    List<Integer> changed = new ArrayList<>();
    h.addListener((handler, slot) -> changed.add(slot));
    h.push(new ItemStack(Items.OAK_LOG), false);
    h.push(new ItemStack(Items.BIRCH_LOG), false);
    synced.clearDirty();
    changed.clear();
    h.pop(false);
    check(changed.equals(List.of(1)), "pop notifies slot 1 only: " + changed);
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    synced.writeDelta(buf);
    int slots = buf.readVarInt();
    int slot = buf.readVarInt();
    ItemStack sent = LargeStacks.read(buf);
    check(slots == 1 && slot == 1 && sent.isEmpty(), "delta carries only slot 1 (now empty): " + slots + "/" + slot + "/" + sent);
    LifoItemHandler client = new LifoItemHandler(4);
    client.setStackInSlot(0, new ItemStack(Items.OAK_LOG));
    client.setStackInSlot(1, new ItemStack(Items.BIRCH_LOG));
    SyncedItemHandler clientEntry = new SyncedItemHandler(client);
    FriendlyByteBuf again = new FriendlyByteBuf(Unpooled.buffer());
    h.push(new ItemStack(Items.SPRUCE_LOG), false);
    synced.writeDelta(again);
    clientEntry.readDelta(again);
    check(client.getStackInSlot(1).is(Items.SPRUCE_LOG) && client.top().is(Items.SPRUCE_LOG) && client.count() == 2, "client copy follows " + dump(client));
    helper.succeed();
  }

  /** Save/load round trip; break drops exactly the contents; nothing created or destroyed. */
  @GameTest(template = T, batch = "lifo")
  public static void lifoPersistenceAndConservation(GameTestHelper helper) {

    helper.setBlock(POS, AthenaeumTestMod.LIFO_TEST_BLOCK.get());
    LifoTestBlockEntity be = (LifoTestBlockEntity) helper.getBlockEntity(POS);
    for (Item log : new Item[]{Items.OAK_LOG, Items.BIRCH_LOG, Items.SPRUCE_LOG}) {
      be.stack.push(new ItemStack(log), false);
    }
    CompoundTag tag = be.saveWithFullMetadata();
    LifoTestBlockEntity loaded = (LifoTestBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), tag);
    check(loaded != null && loaded.stack.count() == 3 && loaded.stack.top().is(Items.SPRUCE_LOG) && loaded.stack.getStackInSlot(0).is(Items.OAK_LOG), "round trip");
    helper.destroyBlock(POS);
    helper.runAfterDelay(2, () -> {
      AABB box = new AABB(helper.absolutePos(POS)).inflate(2);
      List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, box);
      int total = drops.stream().mapToInt(e -> e.getItem().getCount()).sum();
      boolean each = drops.stream().anyMatch(e -> e.getItem().is(Items.OAK_LOG)) && drops.stream().anyMatch(e -> e.getItem().is(Items.BIRCH_LOG))
          && drops.stream().anyMatch(e -> e.getItem().is(Items.SPRUCE_LOG));
      check(total == 3 && each, "break drops exactly the three logs: " + total);
      helper.succeed();
    });
  }

  /**
   * Representative automation: a vanilla hopper above fills the stack through the capability in LIFO order (and
   * leaves rejected items), then a hopper below empties it top first. Items conserved throughout.
   */
  @GameTest(template = T, batch = "lifo_hopper", timeoutTicks = 400)
  public static void lifoVanillaHoppers(GameTestHelper helper) {

    helper.setBlock(POS, AthenaeumTestMod.LIFO_TEST_BLOCK.get());
    LifoTestBlockEntity be = (LifoTestBlockEntity) helper.getBlockEntity(POS);
    BlockPos above = POS.above(), below = POS.below();
    helper.setBlock(above, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN));
    HopperBlockEntity feeder = (HopperBlockEntity) helper.getBlockEntity(above);
    feeder.setItem(0, new ItemStack(Items.DIRT, 2));
    feeder.setItem(1, new ItemStack(Items.OAK_LOG, 1));
    feeder.setItem(2, new ItemStack(Items.BIRCH_LOG, 1));
    feeder.setItem(3, new ItemStack(Items.SPRUCE_LOG, 1));

    helper.startSequence()
        .thenWaitUntil(() -> {
          if (be.stack.count() != 3) {
            throw new GameTestAssertException("waiting for the feeder: " + dump(be.stack));
          }
        })
        .thenExecute(() -> {
          check(be.stack.getStackInSlot(0).is(Items.OAK_LOG) && be.stack.getStackInSlot(1).is(Items.BIRCH_LOG)
              && be.stack.getStackInSlot(2).is(Items.SPRUCE_LOG), "hopper stacked in order " + dump(be.stack));
          check(feeder.getItem(0).is(Items.DIRT) && feeder.getItem(0).getCount() == 2, "dirt stays in the feeder (filter)");
          IItemHandler cap = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.DOWN).orElseThrow(IllegalStateException::new);
          check(cap.getSlots() == 4 && cap.getStackInSlot(2).is(Items.SPRUCE_LOG), "capability view matches");
          helper.setBlock(above, Blocks.AIR);
          helper.setBlock(below, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.NORTH));
        })
        .thenWaitUntil(() -> {
          if (!be.stack.isEmpty()) {
            throw new GameTestAssertException("waiting for the collector: " + dump(be.stack));
          }
        })
        .thenExecute(() -> {
          HopperBlockEntity collector = (HopperBlockEntity) helper.getBlockEntity(below);
          check(collector.getItem(0).is(Items.SPRUCE_LOG) && collector.getItem(1).is(Items.BIRCH_LOG) && collector.getItem(2).is(Items.OAK_LOG),
              "collector received the top first: " + collector.getItem(0) + ", " + collector.getItem(1) + ", " + collector.getItem(2));
        })
        .thenSucceed();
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
    throw new GameTestAssertException(what + " must throw for an invalid index");
  }

  private static String dump(LifoItemHandler h) {

    StringBuilder b = new StringBuilder("[");
    for (int i = 0; i < h.getSlots(); i++) {
      b.append(i == 0 ? "" : ", ").append(h.getStackInSlot(i));
    }
    return b.append(']').toString();
  }

  private LifoGameTests() {
  }
}
