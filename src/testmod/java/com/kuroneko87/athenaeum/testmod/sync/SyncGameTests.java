package com.kuroneko87.athenaeum.testmod.sync;

import com.kuroneko87.athenaeum.api.blockentity.BlockEntitySync;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedDataSet;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A2.1 GameTests: block-entity persistence, full and delta sync, tracking/leak regression (upstream #8).
 * Client-side delivery is checked by the client driver (phase "block-entity sync").
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SyncGameTests {

  private static final String T = "empty";
  private static final BlockPos POS = new BlockPos(1, 1, 1);

  @GameTest(template = T, batch = "sync")
  public static void syncPersistenceRoundTrip(GameTestHelper helper) {

    SyncedTestBlockEntity be = place(helper, POS);
    fill(be);
    CompoundTag tag = be.saveWithFullMetadata();
    BlockEntity loaded = BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), tag);
    helper.assertTrue(loaded instanceof SyncedTestBlockEntity, "loadStatic must recreate the synced block entity");
    assertSame(helper, be, (SyncedTestBlockEntity) loaded, "after save/load");
    helper.assertFalse(((SyncedTestBlockEntity) loaded).syncedData().isDirty(), "loaded data must not be dirty (upstream 40a5b84)");
    helper.succeed();
  }

  @GameTest(template = T, batch = "sync")
  public static void syncTolerantLoad(GameTestHelper helper) {

    SyncedTestBlockEntity be = place(helper, POS);
    be.label.set("keep");
    be.items.handler().setStackInSlot(2, new ItemStack(Items.APPLE));
    CompoundTag data = new CompoundTag();
    data.putInt("count", 9);
    data.putString("removed_in_this_version", "x");
    // a save from a bigger inventory: slot 5 does not exist here and must be ignored
    net.minecraft.nbt.ListTag items = new net.minecraft.nbt.ListTag();
    CompoundTag big = new ItemStack(Items.DIAMOND).save(new CompoundTag());
    big.putInt("Slot", 5);
    items.add(big);
    data.put("items", items);
    CompoundTag tag = new CompoundTag();
    tag.put(SyncedDataSet.NBT_KEY, data);
    be.load(tag);
    helper.assertTrue(be.count.get() == 9, "present key applied");
    helper.assertTrue(be.label.get().equals("keep"), "missing key keeps its value");
    helper.assertTrue(be.items.handler().getSlots() == 3, "item handler keeps its capacity");
    helper.assertTrue(be.items.handler().getStackInSlot(2).isEmpty(), "loaded item list replaces the inventory (slot 2 not in the save)");
    helper.succeed();
  }

  @GameTest(template = T, batch = "sync")
  public static void syncFullUpdateTagRoundTrip(GameTestHelper helper) {

    SyncedTestBlockEntity be = place(helper, POS);
    fill(be);
    SyncedTestBlockEntity client = new SyncedTestBlockEntity(be.getBlockPos(), be.getBlockState());
    client.handleUpdateTag(be.getUpdateTag());
    assertSame(helper, be, client, "after full update tag");
    helper.assertTrue(client.received.containsAll(be.syncedData().names()), "full update reports every entry as received");
    helper.succeed();
  }

  @GameTest(template = T, batch = "sync")
  public static void syncDeltaRoundTrip(GameTestHelper helper) {

    SyncedTestBlockEntity server = place(helper, POS);
    fill(server);
    SyncedTestBlockEntity client = new SyncedTestBlockEntity(server.getBlockPos(), server.getBlockState());
    client.handleUpdateTag(server.getUpdateTag());
    server.syncedData().clearDirty();
    client.received.clear();

    server.count.set(77);
    server.items.handler().setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 5));
    server.tank.tank().setFluid(new FluidStack(Fluids.LAVA, 250));
    FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
    helper.assertTrue(server.syncedData().writeDelta(buffer), "delta expected");
    helper.assertFalse(server.syncedData().isDirty(), "server entries clean after writing the delta");

    Set<String> changed = client.syncedData().readDelta(buffer);
    helper.assertTrue(changed.equals(new LinkedHashSet<>(List.of("count", "items", "tank"))), "changed entries: " + changed);
    helper.assertTrue(buffer.readableBytes() == 0, "delta fully consumed");
    assertSame(helper, server, client, "after delta");
    helper.assertFalse(client.syncedData().isDirty(), "client not dirty after applying");
    helper.succeed();
  }

  @GameTest(template = T, batch = "sync")
  public static void syncItemDeltaOnlyCarriesChangedSlots(GameTestHelper helper) {

    SyncedTestBlockEntity server = place(helper, POS);
    SyncedTestBlockEntity client = new SyncedTestBlockEntity(server.getBlockPos(), server.getBlockState());
    client.items.handler().setStackInSlot(0, new ItemStack(Items.STICK)); // differs from the server on purpose
    client.syncedData().clearDirty();
    server.syncedData().clearDirty();

    server.items.handler().setStackInSlot(2, new ItemStack(Items.EMERALD));
    FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
    server.syncedData().writeDelta(buffer);
    client.syncedData().readDelta(buffer);
    helper.assertTrue(client.items.handler().getStackInSlot(2).is(Items.EMERALD), "changed slot applied");
    helper.assertTrue(client.items.handler().getStackInSlot(0).is(Items.STICK), "unchanged slot not sent");
    helper.succeed();
  }

  @GameTest(template = T, batch = "sync")
  public static void syncNoOpWritesStayClean(GameTestHelper helper) {

    SyncedTestBlockEntity be = place(helper, POS);
    be.syncedData().clearDirty();
    be.count.set(be.count.get());
    be.speed.set(be.speed.get() + 1e-9f);
    be.stack.set(be.stack.get().copy());
    be.label.set(be.label.get());
    helper.assertFalse(be.syncedData().isDirty(), "no-op writes must not mark dirty");
    helper.succeed();
  }

  /**
   * The server tick sends pending changes: the entry is clean again and a delta was produced.
   */
  @GameTest(template = T, batch = "sync", timeoutTicks = 100)
  public static void syncServerTickSendsPendingChanges(GameTestHelper helper) {

    SyncedTestBlockEntity be = place(helper, POS);
    AtomicLong before = new AtomicLong();

    helper.startSequence()
        .thenWaitUntil(() -> {
          if (BlockEntitySync.trackedCount(helper.getLevel()) == 0) {
            throw new GameTestAssertException("block entity not tracked yet");
          }
        })
        .thenExecute(() -> {
          before.set(BlockEntitySync.deltasProduced());
          be.count.set(1234);
        })
        .thenWaitUntil(() -> {
          if (be.count.isDirty() || BlockEntitySync.deltasProduced() <= before.get()) {
            throw new GameTestAssertException("pending change not sent yet");
          }
        })
        .thenSucceed();
  }

  /**
   * Leak regression (upstream issue #8): every placed block entity is tracked, and every removed or unloaded one is
   * released.
   */
  @GameTest(template = T, batch = "sync_tracking", timeoutTicks = 200)
  public static void syncTrackerReleasesRemovedAndUnloadedBlockEntities(GameTestHelper helper) {

    ServerLevel level = helper.getLevel();
    int baseline = BlockEntitySync.trackedCount(level);
    List<BlockPos> positions = new ArrayList<>();

    for (int x = 0; x < 3; x++) {
      for (int z = 0; z < 3; z++) {
        positions.add(new BlockPos(x, 1, z));
      }
    }
    AtomicInteger expected = new AtomicInteger(baseline + positions.size());

    helper.startSequence()
        .thenExecute(() -> positions.forEach(p -> place(helper, p)))
        .thenWaitUntil(() -> assertTracked(level, expected.get()))
        .thenExecute(() -> {
          // simulate a chunk unload for one block entity: Forge calls onChunkUnloaded()
          helper.getBlockEntity(positions.get(0)).onChunkUnloaded();
          expected.decrementAndGet();
        })
        .thenWaitUntil(() -> assertTracked(level, expected.get()))
        .thenExecute(() -> positions.forEach(p -> helper.setBlock(p, Blocks.AIR)))
        .thenWaitUntil(() -> assertTracked(level, baseline))
        .thenSucceed();
  }

  // ------------------------------------------------------------------ helpers

  static SyncedTestBlockEntity place(GameTestHelper helper, BlockPos relative) {

    helper.setBlock(relative, AthenaeumTestMod.SYNCED_TEST_BLOCK.get());
    BlockEntity be = helper.getBlockEntity(relative);

    if (!(be instanceof SyncedTestBlockEntity synced)) {
      throw new GameTestAssertException("expected SyncedTestBlockEntity at " + relative + ", got " + be);
    }
    return synced;
  }

  static void fill(SyncedTestBlockEntity be) {

    be.flag.set(true);
    be.count.set(42);
    be.speed.set(0.75f);
    be.label.set("athenaeum");
    be.mode.set(SyncedTestBlockEntity.Mode.WORKING);
    be.stack.set(new ItemStack(Items.IRON_INGOT, 3));
    be.items.handler().setStackInSlot(0, new ItemStack(Items.OAK_LOG, 16));
    be.items.handler().setStackInSlot(2, new ItemStack(Items.COAL, 4));
    be.tank.tank().setFluid(new FluidStack(Fluids.WATER, 1500));
    be.slow.set(5);
  }

  static void assertSame(GameTestHelper helper, SyncedTestBlockEntity a, SyncedTestBlockEntity b, String when) {

    helper.assertTrue(a.flag.get() == b.flag.get(), when + ": flag");
    helper.assertTrue(a.count.get() == b.count.get(), when + ": count " + a.count.get() + " vs " + b.count.get());
    helper.assertTrue(a.speed.get() == b.speed.get(), when + ": speed");
    helper.assertTrue(a.label.get().equals(b.label.get()), when + ": label");
    helper.assertTrue(a.mode.get() == b.mode.get(), when + ": mode");
    helper.assertTrue(ItemStack.matches(a.stack.get(), b.stack.get()), when + ": stack");

    for (int slot = 0; slot < 3; slot++) {
      helper.assertTrue(ItemStack.matches(a.items.handler().getStackInSlot(slot), b.items.handler().getStackInSlot(slot)), when + ": item slot " + slot);
    }
    helper.assertTrue(a.tank.tank().getFluid().isFluidStackIdentical(b.tank.tank().getFluid()), when + ": tank");
    helper.assertTrue(a.slow.get() == b.slow.get(), when + ": slow");
  }

  static void assertTracked(ServerLevel level, int expected) {

    int actual = BlockEntitySync.trackedCount(level);

    if (actual != expected) {
      throw new GameTestAssertException("tracked block entities: " + actual + ", expected " + expected);
    }
  }

  private SyncGameTests() {
  }
}
