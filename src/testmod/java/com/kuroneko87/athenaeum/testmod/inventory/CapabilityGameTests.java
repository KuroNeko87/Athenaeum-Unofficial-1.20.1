package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.blockentity.BlockEntitySync;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;

import java.util.concurrent.atomic.AtomicLong;

/**
 * A2.2 capability GameTests: face rules, simulation, partial operations, stale references after removal, replacement,
 * chunk-unload invalidation, rotation and module disabling, vanilla hopper automation, and sync compatibility. Layout:
 * {@link CapabilityTestBlockEntity}.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CapabilityGameTests {

  private static final String T = "empty";
  private static final BlockPos POS = new BlockPos(1, 1, 1);

  @GameTest(template = T, batch = "capability")
  public static void capFacesFollowLayout(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    helper.assertTrue(items(be, Direction.UP).isPresent(), "TOP exposes input");
    helper.assertTrue(items(be, Direction.DOWN).isPresent(), "BOTTOM exposes output");
    helper.assertTrue(items(be, Direction.NORTH).isPresent(), "FRONT (north) exposes the bin");
    helper.assertTrue(items(be, Direction.WEST).isPresent(), "LEFT (west for north-facing) exposes input+output");
    helper.assertFalse(items(be, Direction.EAST).isPresent(), "RIGHT exposes nothing");
    helper.assertFalse(items(be, Direction.SOUTH).isPresent(), "BACK exposes no items");
    helper.assertTrue(be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.SOUTH).isPresent(), "BACK exposes the tank");
    helper.assertFalse(be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).isPresent(), "TOP exposes no fluids");
    helper.assertFalse(be.getCapability(ForgeCapabilities.ENERGY, Direction.UP).isPresent(), "undeclared capability absent");
    IItemHandler unsided = resolve(be, null);
    helper.assertTrue(unsided.getSlots() == 5, "unsided view covers input+output+bin");
    be.bin.setStackInSlot(0, new ItemStack(Items.STONE, 10));
    helper.assertTrue(unsided.getStackInSlot(4).getCount() == 10, "unsided view reads contents");
    helper.assertTrue(unsided.extractItem(4, 1, false).isEmpty() && be.bin.getStackInSlot(0).getCount() == 10, "unsided view is read only");
    helper.assertTrue(unsided.insertItem(0, new ItemStack(Items.OAK_LOG), false).getCount() == 1, "unsided view refuses inserts");
    helper.succeed();
  }

  @GameTest(template = T, batch = "capability")
  public static void capInsertExtractRulesAndFilters(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    IItemHandler top = resolve(be, Direction.UP);
    helper.assertTrue(top.insertItem(0, new ItemStack(Items.STICK, 5), false).getCount() == 5, "filter (#logs) refuses sticks");
    helper.assertFalse(top.isItemValid(0, new ItemStack(Items.STICK)), "isItemValid agrees with the filter");
    ItemStack rest = top.insertItem(0, new ItemStack(Items.OAK_LOG, 100), false);
    helper.assertTrue(rest.getCount() == 36 && be.input.getStackInSlot(0).getCount() == 64, "partial insert: 64 accepted, 36 returned");
    helper.assertTrue(top.extractItem(0, 1, false).isEmpty(), "TOP is insert only");
    be.output.setStackInSlot(0, new ItemStack(Items.CHARCOAL, 10));
    IItemHandler bottom = resolve(be, Direction.DOWN);
    helper.assertTrue(bottom.insertItem(1, new ItemStack(Items.CHARCOAL), false).getCount() == 1, "BOTTOM is extract only");
    helper.assertTrue(bottom.extractItem(0, 4, false).getCount() == 4 && be.output.getStackInSlot(0).getCount() == 6, "partial extract");
    IFluidHandler back = be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.SOUTH).resolve().orElseThrow();
    helper.assertTrue(back.fill(new FluidStack(Fluids.LAVA, 500), IFluidHandler.FluidAction.EXECUTE) == 0, "BACK refuses lava");
    helper.assertTrue(back.fill(new FluidStack(Fluids.WATER, 5000), IFluidHandler.FluidAction.EXECUTE) == 4000, "BACK partially fills water to capacity");
    helper.assertTrue(back.drain(100, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "BACK is fill only");
    helper.succeed();
  }

  @GameTest(template = T, batch = "capability")
  public static void capSimulationNeverMutates(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    be.input.setStackInSlot(1, new ItemStack(Items.BIRCH_LOG, 3));
    be.output.setStackInSlot(0, new ItemStack(Items.CHARCOAL, 7));
    be.bin.setStackInSlot(0, new ItemStack(Items.STONE, 300));
    be.syncedData().clearDirty();
    String before = snapshot(be);

    IItemHandler top = resolve(be, Direction.UP), bottom = resolve(be, Direction.DOWN), front = resolve(be, Direction.NORTH), left = resolve(be, Direction.WEST);
    ItemStack simInsert = top.insertItem(0, new ItemStack(Items.OAK_LOG, 10), true);
    ItemStack simExtract = bottom.extractItem(0, 5, true);
    ItemStack simBin = front.extractItem(0, 200, true);
    ItemStack simLeft = left.extractItem(1, 3, true);
    IFluidHandler back = be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.SOUTH).resolve().orElseThrow();
    int simFill = back.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.SIMULATE);
    helper.assertTrue(snapshot(be).equals(before), "simulation changed contents: " + before + " -> " + snapshot(be));
    helper.assertFalse(be.syncedData().isDirty(), "simulation marked synced data dirty");

    helper.assertTrue(ItemStack.matches(top.insertItem(0, new ItemStack(Items.OAK_LOG, 10), false), simInsert), "execute insert == simulated");
    helper.assertTrue(ItemStack.matches(bottom.extractItem(0, 5, false), simExtract), "execute extract == simulated");
    helper.assertTrue(ItemStack.matches(front.extractItem(0, 200, false), simBin) && simBin.getCount() == 64, "bin extract == simulated, capped at one stack");
    helper.assertTrue(ItemStack.matches(left.extractItem(1, 3, false), simLeft), "combined extract == simulated");
    helper.assertTrue(back.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE) == simFill, "execute fill == simulated");
    helper.succeed();
  }

  @GameTest(template = T, batch = "capability")
  public static void capCombinedSlotBoundaries(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    IItemHandler left = resolve(be, Direction.WEST);
    helper.assertTrue(left.getSlots() == 4, "combined input(2)+output(2)");
    ItemStack rest = left.insertItem(1, new ItemStack(Items.OAK_LOG, 100), false);
    helper.assertTrue(rest.getCount() == 36 && be.output.getStackInSlot(0).isEmpty(), "insert into last input slot never spills into output");
    helper.assertTrue(left.insertItem(2, new ItemStack(Items.STICK, 3), false).isEmpty() && be.output.getStackInSlot(0).getCount() == 3, "combined slot 2 = output 0 (no filter)");
    helper.assertTrue(left.insertItem(4, new ItemStack(Items.STICK), false).getCount() == 1 && left.getStackInSlot(4).isEmpty(), "out-of-range slot is locked");
    helper.succeed();
  }

  @GameTest(template = T, batch = "capability")
  public static void capOversizedStacksNeverExposed(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    be.bin.setStackInSlot(0, new ItemStack(Items.STONE, 640));
    IItemHandler front = resolve(be, Direction.NORTH);
    helper.assertTrue(front.getStackInSlot(0).getCount() == 64, "shown as one max stack");
    helper.assertTrue(front.extractItem(0, 640, false).getCount() == 64 && be.bin.getStackInSlot(0).getCount() == 576, "one max stack per extract, rest kept");
    helper.assertTrue(front.getSlotLimit(0) == 640, "real capacity reported");
    helper.assertTrue(front.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty() && be.bin.getStackInSlot(0).getCount() == 640, "insert up to capacity");
    helper.assertTrue(front.insertItem(0, new ItemStack(Items.STONE, 1), false).getCount() == 1, "full bin refuses more");
    helper.succeed();
  }

  /**
   * Stale references: a handler resolved before the block was broken must not reach the old block entity nor the new
   * one placed at the same position.
   */
  @GameTest(template = T, batch = "capability")
  public static void capStaleReferenceAfterRemovalAndReplacement(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    LazyOptional<IItemHandler> optional = items(be, Direction.UP);
    IItemHandler stale = optional.resolve().orElseThrow();
    IItemHandler staleBin = resolve(be, Direction.NORTH);
    be.bin.setStackInSlot(0, new ItemStack(Items.STONE, 5));

    helper.setBlock(POS, Blocks.AIR);
    helper.assertFalse(optional.isPresent(), "LazyOptional invalidated on removal");
    helper.assertTrue(stale.getSlots() == 0, "stale handler reports no slots");
    helper.assertTrue(stale.insertItem(0, new ItemStack(Items.OAK_LOG), false).getCount() == 1, "stale insert refused");
    helper.assertTrue(staleBin.extractItem(0, 5, false).isEmpty(), "stale extract refused (no dupe from the dropped bin)");

    CapabilityTestBlockEntity replacement = place(helper, POS, Direction.NORTH);
    helper.assertTrue(stale.insertItem(0, new ItemStack(Items.OAK_LOG), false).getCount() == 1, "stale handler does not reach the replacement");
    helper.assertTrue(replacement.input.getStackInSlot(0).isEmpty(), "replacement untouched");
    helper.assertTrue(resolve(replacement, Direction.UP).insertItem(0, new ItemStack(Items.OAK_LOG), false).isEmpty(), "fresh handler works");
    helper.succeed();
  }

  @GameTest(template = T, batch = "capability")
  public static void capInvalidatedOnChunkUnloadHook(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    LazyOptional<IItemHandler> optional = items(be, Direction.UP);
    IItemHandler handler = optional.resolve().orElseThrow();
    be.onChunkUnloaded(); // what Forge calls before the chunk's block entities are removed
    helper.assertFalse(optional.isPresent(), "invalidated by onChunkUnloaded");
    helper.assertTrue(handler.insertItem(0, new ItemStack(Items.OAK_LOG), false).getCount() == 1, "old handler inert");
    helper.succeed();
  }

  @GameTest(template = T, batch = "capability")
  public static void capRotationRecreatesRelativeFaces(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    be.bin.setStackInSlot(0, new ItemStack(Items.STONE, 3));
    LazyOptional<IItemHandler> northFront = items(be, Direction.NORTH);
    IItemHandler oldFront = northFront.resolve().orElseThrow();
    IItemHandler down = resolve(be, Direction.DOWN);

    BlockState rotated = helper.getBlockState(POS).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
    helper.setBlock(POS, rotated);
    helper.assertTrue(helper.getBlockEntity(POS) == be, "same block entity after rotation");
    helper.assertFalse(northFront.isPresent(), "relative face invalidated on rotation");
    helper.assertTrue(oldFront.extractItem(0, 1, false).isEmpty() && be.bin.getStackInSlot(0).getCount() == 3, "old front handler inert");
    helper.assertTrue(resolve(be, Direction.EAST).getStackInSlot(0).getCount() == 3, "east is the new front (bin)");
    helper.assertTrue(resolve(be, Direction.NORTH).getSlots() == 4, "north is now LEFT (combined input+output)");
    helper.assertTrue(down.getSlots() == 0, "every capability of the old generation is stale (documented: rotation recreates all)");
    helper.assertTrue(resolve(be, Direction.DOWN).getSlots() == 2, "absolute bottom face recreated");
    helper.succeed();
  }

  @GameTest(template = T, batch = "capability_module")
  public static void capModuleDisabled(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    IItemHandler top = resolve(be, Direction.UP);

    try {
      CapabilityTestBlockEntity.ENABLED.set(false);
      helper.assertFalse(items(be, Direction.UP).isPresent(), "no capability while disabled");
      helper.assertTrue(top.insertItem(0, new ItemStack(Items.OAK_LOG), false).getCount() == 1, "existing handler inert while disabled");
    } finally {
      CapabilityTestBlockEntity.ENABLED.set(true);
    }
    helper.assertTrue(top.insertItem(0, new ItemStack(Items.OAK_LOG), false).isEmpty(), "same generation works again when re-enabled");
    helper.succeed();
  }

  /**
   * Vanilla hoppers go through Forge's capability path: the one above may only insert filtered items into TOP, the one
   * below may only pull from the output (never the input), and no item is created or lost.
   */
  @GameTest(template = T, batch = "capability_hopper", timeoutTicks = 400)
  public static void capVanillaHoppersRespectFaces(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    BlockPos above = POS.above(), below = POS.below();
    helper.setBlock(above, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.DOWN));
    helper.setBlock(below, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.NORTH));
    HopperBlockEntity feeder = (HopperBlockEntity) helper.getBlockEntity(above);
    feeder.setItem(0, new ItemStack(Items.OAK_LOG, 4));
    feeder.setItem(1, new ItemStack(Items.STICK, 2));
    be.input.setStackInSlot(1, new ItemStack(Items.BIRCH_LOG, 5));
    be.output.setStackInSlot(0, new ItemStack(Items.CHARCOAL, 3));

    helper.succeedWhen(() -> {
      HopperBlockEntity collector = (HopperBlockEntity) helper.getBlockEntity(below);
      int logsIn = be.input.getStackInSlot(0).getCount();
      int charcoal = count(collector, Items.CHARCOAL);
      if (logsIn != 4 || charcoal != 3) {
        throw new GameTestAssertException("waiting: logs in input " + logsIn + "/4, charcoal pulled " + charcoal + "/3");
      }
      helper.assertTrue(count(feeder, Items.STICK) == 2, "sticks must stay in the feeder (filter)");
      helper.assertTrue(be.input.getStackInSlot(1).getCount() == 5 && count(collector, Items.BIRCH_LOG) == 0, "input never pulled from below");
      helper.assertTrue(be.output.getStackInSlot(0).isEmpty(), "output fully pulled, nothing duplicated");
    });
  }

  /**
   * A capability insert goes through the synced entries: dirty, sent at the end of the tick, then clean.
   */
  @GameTest(template = T, batch = "capability_sync", timeoutTicks = 100)
  public static void capChangesReachSyncFramework(GameTestHelper helper) {

    CapabilityTestBlockEntity be = place(helper, POS, Direction.NORTH);
    AtomicLong before = new AtomicLong();

    helper.startSequence()
        .thenWaitUntil(() -> {
          if (BlockEntitySync.trackedCount(helper.getLevel()) == 0) {
            throw new GameTestAssertException("not tracked yet");
          }
        })
        .thenExecute(() -> {
          be.syncedData().clearDirty();
          before.set(BlockEntitySync.deltasProduced());
          resolve(be, Direction.UP).insertItem(0, new ItemStack(Items.OAK_LOG, 2), false);
          helper.assertTrue(be.syncedData().get("input").isDirty(), "capability insert marks the input entry dirty");
          helper.assertFalse(be.syncedData().get("bin").isDirty(), "untouched entries stay clean");
        })
        .thenWaitUntil(() -> {
          if (be.syncedData().isDirty() || BlockEntitySync.deltasProduced() <= before.get()) {
            throw new GameTestAssertException("delta not sent yet");
          }
        })
        .thenSucceed();
  }

  // ------------------------------------------------------------------ helpers

  static CapabilityTestBlockEntity place(GameTestHelper helper, BlockPos pos, Direction facing) {

    helper.setBlock(pos, AthenaeumTestMod.CAPABILITY_TEST_BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
    BlockEntity be = helper.getBlockEntity(pos);

    if (!(be instanceof CapabilityTestBlockEntity test)) {
      throw new GameTestAssertException("expected CapabilityTestBlockEntity, got " + be);
    }
    return test;
  }

  static LazyOptional<IItemHandler> items(BlockEntity be, Direction side) {

    return be.getCapability(ForgeCapabilities.ITEM_HANDLER, side);
  }

  static IItemHandler resolve(BlockEntity be, Direction side) {

    return items(be, side).resolve().orElseThrow(() -> new GameTestAssertException("no item capability on " + side));
  }

  static String snapshot(CapabilityTestBlockEntity be) {

    StringBuilder out = new StringBuilder();
    for (int i = 0; i < 2; i++) out.append(be.input.getStackInSlot(i)).append(',');
    for (int i = 0; i < 2; i++) out.append(be.output.getStackInSlot(i)).append(',');
    out.append(be.bin.getStackInSlot(0).getCount()).append(be.bin.getStackInSlot(0).getItem()).append(',');
    out.append(be.tank.getFluidAmount());
    return out.toString();
  }

  static int count(HopperBlockEntity hopper, net.minecraft.world.item.Item item) {

    int total = 0;
    for (int i = 0; i < hopper.getContainerSize(); i++) {
      if (hopper.getItem(i).is(item)) total += hopper.getItem(i).getCount();
    }
    return total;
  }

  private CapabilityGameTests() {
  }
}
