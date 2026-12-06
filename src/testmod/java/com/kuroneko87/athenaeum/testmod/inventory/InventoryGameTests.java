package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.blockentity.BlockEntitySync;
import com.kuroneko87.athenaeum.api.inventory.FilteredItemHandler;
import com.kuroneko87.athenaeum.api.inventory.ItemFilter;
import com.kuroneko87.athenaeum.api.inventory.LargeStacks;
import com.kuroneko87.athenaeum.api.reload.DataReloads;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.lifecycle.LifecyclePacks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A2.2 inventory GameTests: large-stack persistence and drops, filters across a real datapack reload, a real chunk
 * unload/reload, and server-restart persistence (two-run check, see {@link #invServerRestartPersistence}).
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class InventoryGameTests {

  private static final String T = "empty";
  private static final BlockPos POS = new BlockPos(1, 1, 1);
  public static final TagKey<Item> RELOAD_PROBE = TagKey.create(Registries.ITEM, new ResourceLocation(AthenaeumTestMod.MOD_ID, "reload_probe"));

  /** Far from the test structures so nothing keeps the chunk loaded. */
  static final BlockPos UNLOAD_POS = new BlockPos(24_008, 100, 24_008);
  static final BlockPos RESTART_POS = new BlockPos(-24_008, 100, 24_008);

  @GameTest(template = T, batch = "inventory")
  public static void invLargeStackPersistence(GameTestHelper helper) {

    CapabilityTestBlockEntity be = CapabilityGameTests.place(helper, POS, Direction.NORTH);
    fill(be, 1000);
    CompoundTag tag = be.saveWithFullMetadata();
    CompoundTag binTag = ((ListTag) tag.getCompound("AthenaeumData").get("bin")).getCompound(0);
    helper.assertTrue(binTag.getInt(LargeStacks.COUNT_LARGE) == 1000 && binTag.getByte("Count") == 127, "CountLarge written, vanilla Count clamped: " + binTag);
    BlockEntity loaded = BlockEntity.loadStatic(be.getBlockPos(), be.getBlockState(), tag);
    helper.assertTrue(loaded instanceof CapabilityTestBlockEntity, "loadStatic recreates the block entity");
    assertFilled((CapabilityTestBlockEntity) loaded, 1000, "after save/load");
    helper.succeed();
  }

  /**
   * Breaking the block drops exactly what it held: oversized stacks split into vanilla-sized item entities, nothing
   * duplicated and nothing lost.
   */
  @GameTest(template = T, batch = "inventory")
  public static void invBreakDropsExactContentsSplit(GameTestHelper helper) {

    CapabilityTestBlockEntity be = CapabilityGameTests.place(helper, POS, Direction.NORTH);
    fill(be, 1000);
    BlockPos abs = helper.absolutePos(POS);
    helper.getLevel().destroyBlock(abs, false);
    List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(2));
    int stone = 0, logs = 0, charcoal = 0;

    for (ItemEntity drop : drops) {
      ItemStack stack = drop.getItem();
      helper.assertTrue(stack.getCount() <= stack.getMaxStackSize(), "oversized item entity: " + stack);
      if (stack.is(Items.STONE)) stone += stack.getCount();
      if (stack.is(Items.OAK_LOG)) logs += stack.getCount();
      if (stack.is(Items.CHARCOAL)) charcoal += stack.getCount();
    }
    helper.assertTrue(stone == 1000 && logs == 3 && charcoal == 5, "dropped stone=" + stone + " logs=" + logs + " charcoal=" + charcoal + " (expected 1000/3/5)");
    helper.assertTrue(be.bin.getStackInSlot(0).isEmpty() && be.input.getStackInSlot(0).isEmpty(), "handlers emptied after dropping (no second drop possible)");
    drops.forEach(ItemEntity::discard);
    helper.succeed();
  }

  /**
   * Filters built on reloadable data follow a real datapack reload: the extra pack adds a stick to the probe tag and a
   * campfire recipe for bone; disabling it removes both again.
   */
  @GameTest(template = T, batch = "inventory_reload", timeoutTicks = 6000)
  public static void invFiltersFollowDataReloads(GameTestHelper helper) {

    MinecraftServer server = helper.getLevel().getServer();

    if (LifecyclePacks.isExtraPackEnabled(server)) {
      helper.fail("the extra pack must be disabled when the test starts");
    }
    ItemFilter tag = ItemFilter.tag(RELOAD_PROBE);
    ItemFilter fixedIngredient = ItemFilter.ingredient(Ingredient.of(RELOAD_PROBE));
    FilteredItemHandler handler = new FilteredItemHandler(1, tag);
    AtomicInteger computations = new AtomicInteger();
    ItemFilter campfireInput = ItemFilter.perItemCached(item -> {
      computations.incrementAndGet();
      ItemStack probe = new ItemStack(item);
      return server.getRecipeManager().getAllRecipesFor(RecipeType.CAMPFIRE_COOKING).stream()
          .anyMatch(recipe -> recipe.getIngredients().stream().anyMatch(ingredient -> ingredient.test(probe)));
    });
    ItemStack stick = new ItemStack(Items.STICK), bone = new ItemStack(Items.BONE), apple = new ItemStack(Items.APPLE);
    helper.assertTrue(tag.test(apple) && !tag.test(stick), "base tag: apple only");
    helper.assertFalse(campfireInput.test(bone), "bone is no campfire input without the extra pack");
    helper.assertFalse(campfireInput.test(bone), "cached");
    helper.assertTrue(computations.get() == 1, "per-item cache used");
    long generationBefore = DataReloads.generation();
    AtomicReference<CompletableFuture<Void>> reload = new AtomicReference<>();

    helper.startSequence()
        .thenExecute(() -> reload.set(LifecyclePacks.reloadWithExtraPack(server, true)))
        .thenWaitUntil(() -> awaitReload(reload.get()))
        .thenExecute(() -> {
          helper.assertTrue(DataReloads.generation() > generationBefore, "reload generation advanced");
          helper.assertTrue(tag.test(stick), "tag filter sees the reloaded tag");
          helper.assertTrue(fixedIngredient.test(stick), "tag ingredient refreshed by Forge after reload");
          helper.assertTrue(handler.insertItem(0, stick.copy(), true).isEmpty(), "filtered handler accepts the newly tagged item");
          helper.assertTrue(campfireInput.test(bone), "recipe-derived cached filter recomputed after reload");
        })
        .thenExecute(() -> reload.set(LifecyclePacks.reloadWithExtraPack(server, false)))
        .thenWaitUntil(() -> awaitReload(reload.get()))
        .thenExecute(() -> {
          helper.assertFalse(tag.test(stick), "tag filter drops the removed entry");
          helper.assertFalse(fixedIngredient.test(stick), "tag ingredient drops the removed entry");
          helper.assertTrue(handler.insertItem(0, stick.copy(), true).getCount() == 1, "filtered handler refuses it again");
          helper.assertFalse(campfireInput.test(bone), "recipe-derived cached filter has no stale recipe");
        })
        .thenSucceed();
  }

  /**
   * A real chunk unload and reload (no simulated hooks): contents survive, the unloaded instance is removed, references
   * taken before the unload are dead and stay dead after the reload, whether the chunk comes back from memory (same
   * instance, revived) or from disk (new instance).
   */
  @GameTest(template = T, batch = "inventory_unload", timeoutTicks = 2400)
  public static void invRealChunkUnloadReload(GameTestHelper helper) {

    ServerLevel level = helper.getLevel();
    ChunkPos chunk = new ChunkPos(UNLOAD_POS);
    AtomicReference<CapabilityTestBlockEntity> original = new AtomicReference<>();
    AtomicReference<IItemHandler> staleTop = new AtomicReference<>();
    AtomicInteger trackedBefore = new AtomicInteger();
    AtomicInteger staleGeneration = new AtomicInteger();

    helper.startSequence()
        .thenExecute(() -> {
          level.setBlock(UNLOAD_POS, AthenaeumTestMod.CAPABILITY_TEST_BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
          CapabilityTestBlockEntity be = (CapabilityTestBlockEntity) level.getBlockEntity(UNLOAD_POS);
          fill(be, 900);
          original.set(be);
          staleTop.set(be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).resolve().orElseThrow());
          staleGeneration.set(be.capabilityGeneration());
        })
        // Wait for the real unload of this block entity (onChunkUnloaded + setRemoved). ServerChunkCache#hasChunk is NOT
        // a loaded check for a far chunk loaded by setBlock: it returned false while the chunk was still loaded (run
        // 20261204-141422, [capdiag] lines), which made earlier runs test a chunk that had never unloaded.
        .thenWaitUntil(() -> {
          if (!original.get().isRemoved()) {
            throw new GameTestAssertException("waiting for chunk " + chunk + " to unload");
          }
        })
        .thenExecute(() -> {
          CapabilityTestBlockEntity be = original.get();
          helper.assertTrue(be.isRemoved(), "unloaded block entity is marked removed");
          helper.assertTrue(staleTop.get().getSlots() == 0, "capability taken before the unload is dead");
          helper.assertTrue(staleTop.get().insertItem(0, new ItemStack(Items.OAK_LOG), false).getCount() == 1, "stale insert refused");
          trackedBefore.set(BlockEntitySync.trackedCount(level));
        })
        .thenExecute(() -> {
          BlockEntity reloaded = level.getBlockEntity(UNLOAD_POS); // loads the chunk from disk again
          if (!(reloaded instanceof CapabilityTestBlockEntity be)) {
            throw new GameTestAssertException("after reload: expected the test block entity, got " + reloaded
                + " (block " + level.getBlockState(UNLOAD_POS) + "); was the chunk saved on unload?");
          }
          // Both paths are valid: a chunk re-requested before the server dropped it from memory revives the same
          // objects (clearRemoved, no disk read); otherwise it is read from disk as new objects. Disk persistence is
          // proven separately by the two-run restart check (V2R).
          if (be == original.get()) {
            helper.assertFalse(be.isRemoved(), "revived instance is no longer removed");
            AthenaeumTestMod.LOGGER.info("[unload] chunk {} revived from memory (same block entity instance)", chunk);
          } else {
            AthenaeumTestMod.LOGGER.info("[unload] chunk {} reloaded from disk (new block entity instance)", chunk);
          }
          AthenaeumTestMod.LOGGER.info("[capdiag] after reload: instance={} removed={} generation={} (stale handler generation {}), stale slots={}",
              Integer.toHexString(System.identityHashCode(be)), be.isRemoved(), be.capabilityGeneration(), staleGeneration.get(), staleTop.get().getSlots());
          helper.assertTrue(staleTop.get().getSlots() == 0 && staleTop.get().insertItem(0, new ItemStack(Items.OAK_LOG), false).getCount() == 1,
              "a capability taken before the unload stays dead after the reload");
          assertFilled(be, 900, "after chunk reload");
          helper.assertTrue(level.getBlockState(UNLOAD_POS).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST, "block state kept");
          IItemHandler front = be.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.EAST).resolve().orElseThrow();
          helper.assertTrue(front.getStackInSlot(0).getCount() == 64, "fresh capabilities after reload (bin is the east front)");
        })
        .thenWaitUntil(() -> {
          if (BlockEntitySync.trackedCount(level) != trackedBefore.get() + 1) {
            throw new GameTestAssertException("reloaded block entity not tracked for sync again: " + BlockEntitySync.trackedCount(level) + " vs " + (trackedBefore.get() + 1));
          }
        })
        .thenExecute(() -> {
          clear((CapabilityTestBlockEntity) level.getBlockEntity(UNLOAD_POS));
          level.setBlock(UNLOAD_POS, Blocks.AIR.defaultBlockState(), 3);
        })
        .thenSucceed();
  }

  /**
   * Server restart: run N writes a known state far from the test area; run N+1 finds and checks it before writing it
   * again. The verify script runs the GameTest server twice and requires "[restart] VERIFIED" in the second run. In a
   * world that never ran this test the check logs "first run" and passes.
   */
  @GameTest(template = T, batch = "inventory_restart", timeoutTicks = 200)
  public static void invServerRestartPersistence(GameTestHelper helper) {

    ServerLevel level = helper.getLevel();
    BlockEntity existing = level.getBlockEntity(RESTART_POS);

    if (existing instanceof CapabilityTestBlockEntity be) {
      assertFilled(be, 777, "after server restart");
      helper.assertTrue(level.getBlockState(RESTART_POS).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.WEST, "facing after restart");
      AthenaeumTestMod.LOGGER.info("[restart] VERIFIED inventory state written by a previous server run at {}", RESTART_POS);
      clear(be); // so replacing the block below drops nothing
    } else {
      AthenaeumTestMod.LOGGER.info("[restart] first run: no previous state at {} (found {}); writing it for the next run", RESTART_POS, existing);
    }
    level.setBlock(RESTART_POS, Blocks.AIR.defaultBlockState(), 3);
    level.setBlock(RESTART_POS, AthenaeumTestMod.CAPABILITY_TEST_BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), 3);
    fill((CapabilityTestBlockEntity) level.getBlockEntity(RESTART_POS), 777);
    helper.succeed();
  }

  // ------------------------------------------------------------------ helpers

  static void fill(CapabilityTestBlockEntity be, int stone) {

    be.bin.setStackInSlot(0, new ItemStack(Items.STONE, stone));
    be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 3));
    be.output.setStackInSlot(1, new ItemStack(Items.CHARCOAL, 5));
    be.tank.setFluid(new FluidStack(Fluids.WATER, stone));
  }

  static void clear(CapabilityTestBlockEntity be) {

    be.bin.setStackInSlot(0, ItemStack.EMPTY);
    be.input.setStackInSlot(0, ItemStack.EMPTY);
    be.output.setStackInSlot(1, ItemStack.EMPTY);
    be.tank.setFluid(FluidStack.EMPTY);
  }

  static void assertFilled(CapabilityTestBlockEntity be, int stone, String when) {

    check(be.bin.getStackInSlot(0).is(Items.STONE) && be.bin.getStackInSlot(0).getCount() == stone, when + ": bin " + be.bin.getStackInSlot(0));
    check(be.input.getStackInSlot(0).is(Items.OAK_LOG) && be.input.getStackInSlot(0).getCount() == 3, when + ": input " + be.input.getStackInSlot(0));
    check(be.output.getStackInSlot(1).is(Items.CHARCOAL) && be.output.getStackInSlot(1).getCount() == 5, when + ": output " + be.output.getStackInSlot(1));
    check(be.tank.getFluid().getFluid().isSame(Fluids.WATER) && be.tank.getFluidAmount() == stone, when + ": tank " + be.tank.getFluidAmount());
  }

  private static void check(boolean ok, String message) {

    if (!ok) {
      throw new GameTestAssertException(message);
    }
  }

  private static void awaitReload(CompletableFuture<Void> future) {

    if (future == null || !future.isDone()) {
      throw new GameTestAssertException("waiting for data reload");
    }
  }

  private InventoryGameTests() {
  }
}
