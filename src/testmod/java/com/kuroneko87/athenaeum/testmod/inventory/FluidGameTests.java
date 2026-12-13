/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.capability.FluidAccess;
import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.kuroneko87.athenaeum.testmod.interaction.SlotInteractionGameTestsAccess.clickFront;
import static com.kuroneko87.athenaeum.testmod.interaction.SlotInteractionGameTestsAccess.player;

/**
 * Athenaeum 1.2.0 fluid contracts (D-A69, D-A70): when observation and mutation listeners fire (never for simulation,
 * rejection, no-change, load or sync; once per mutation; queued, not nested, when a listener mutates), outside rules
 * versus the internal view (capacity, validator and conservation kept; never exposable), tag rules, and the fluid
 * container interaction (vanilla buckets both ways, partial and refused transfers, creative, stacked containers with a
 * full inventory, eligibility, conservation).
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FluidGameTests {

  private static final String T = "empty";
  private static final String BATCH = "fluid";
  private static final BlockPos POS = new BlockPos(1, 1, 1);

  @GameTest(template = T, batch = BATCH)
  public static void fluidNotificationContract(GameTestHelper helper) {

    ObservableFluidTank tank = new ObservableFluidTank(1000);
    int[] observed = {0};
    List<String> log = new ArrayList<>();
    tank.addListener(t -> observed[0]++).addMutationListener((t, m) -> log.add(FluidTestBlockEntity.describe(m)));

    check(tank.fill(water(400), FluidAction.SIMULATE) == 400 && tank.isEmpty(), "simulated fill reports, changes nothing");
    check(observed[0] == 0 && log.isEmpty(), "simulation notifies nobody");
    check(tank.fill(FluidStack.EMPTY, FluidAction.EXECUTE) == 0 && observed[0] == 0 && log.isEmpty(), "empty offer notifies nobody");

    check(tank.fill(water(400), FluidAction.EXECUTE) == 400, "fill 400");
    expect(log, List.of("FILL:400 water:outside"), "one FILL mutation with the amount moved");
    check(observed[0] == 1, "one observation per fill");

    check(tank.fill(new FluidStack(Fluids.LAVA, 100), FluidAction.EXECUTE) == 0 && observed[0] == 1 && log.isEmpty(), "incompatible fluid: rejected, silent");
    check(tank.fill(water(5000), FluidAction.EXECUTE) == 600, "partial fill to capacity");
    expect(log, List.of("FILL:600 water:outside"), "mutation carries the amount actually moved, not the offer");
    check(tank.fill(water(1), FluidAction.EXECUTE) == 0 && log.isEmpty() && observed[0] == 2, "full tank: zero transfer, silent");

    check(tank.drain(300, FluidAction.SIMULATE).getAmount() == 300 && tank.getFluidAmount() == 1000 && log.isEmpty(), "simulated drain silent");
    check(tank.drain(new FluidStack(Fluids.LAVA, 100), FluidAction.EXECUTE).isEmpty() && log.isEmpty(), "drain of another fluid: silent");
    check(tank.drain(300, FluidAction.EXECUTE).getAmount() == 300, "drain 300");
    expect(log, List.of("DRAIN:300 water:outside"), "one DRAIN mutation");

    int before = observed[0];
    tank.setFluid(water(700));
    check(observed[0] == before && log.isEmpty(), "setFluid with identical contents notifies nobody");
    tank.setFluid(water(250));
    check(observed[0] == before + 1, "setFluid with new contents: one observation");
    expect(log, List.of("SET:250 water:inside"), "setFluid: one SET mutation, internal");

    tank.loadFluid(new FluidStack(Fluids.LAVA, 50));
    check(observed[0] == before + 2 && tank.getFluid().getFluid().isSame(Fluids.LAVA), "loadFluid applies and is observed");
    check(log.isEmpty(), "loadFluid is not a mutation");
    tank.readFromNBT(water(900).writeToNBT(new CompoundTag()));
    check(observed[0] == before + 3 && tank.getFluidAmount() == 900 && log.isEmpty(), "readFromNBT: observed, no mutation");
    tank.readFromNBT(water(900).writeToNBT(new CompoundTag()));
    check(observed[0] == before + 3, "loading identical contents: no observation");

    check(tank.internal().drain(100, FluidAction.EXECUTE).getAmount() == 100, "internal drain");
    expect(log, List.of("DRAIN:100 water:inside"), "internal operations are marked internal");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void fluidReentrantMutationsAreQueued(GameTestHelper helper) {

    ObservableFluidTank tank = new ObservableFluidTank(1000);
    List<String> first = new ArrayList<>();
    List<String> second = new ArrayList<>();
    tank.addMutationListener((t, m) -> {
      first.add(FluidTestBlockEntity.describe(m));
      if (m.kind() == ObservableFluidTank.Kind.FILL) {
        check(t.getFluidAmount() == 500, "listener sees the tank already in its new state");
        t.internal().drain(200, FluidAction.EXECUTE); // reaction from inside a listener
      }
    });
    tank.addMutationListener((t, m) -> second.add(FluidTestBlockEntity.describe(m)));

    tank.fill(water(500), FluidAction.EXECUTE);
    List<String> order = List.of("FILL:500 water:outside", "DRAIN:200 water:inside");
    check(first.equals(order), "first listener: FILL then the queued DRAIN, " + first);
    check(second.equals(order), "second listener sees FILL before DRAIN (no nesting), exactly once each, " + second);
    check(tank.getFluidAmount() == 300, "conservation: 500 in, 200 out");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void fluidOutsideRulesAndInternalView(GameTestHelper helper) {

    ObservableFluidTank tank = new ObservableFluidTank(1000, fluid -> !fluid.getFluid().isSame(Fluids.LAVA));
    boolean[] locked = {false};
    tank.outsideFillIf(FluidAccess.inTag(FluidTags.WATER)).outsideDrainIf(fluid -> !locked[0]);
    IFluidHandler internal = tank.internal();

    check(tank.internal() == internal && ObservableFluidTank.isInternalView(internal) && !ObservableFluidTank.isInternalView(tank), "one internal view, recognisable");
    check(!tank.isFluidValid(0, new FluidStack(Fluids.LAVA, 1)) && !internal.isFluidValid(0, new FluidStack(Fluids.LAVA, 1)), "validator applies to both");

    tank.setFluid(FluidStack.EMPTY);
    check(internal.fill(new FluidStack(Fluids.LAVA, 100), FluidAction.EXECUTE) == 0, "internal keeps the validator (compatibility)");
    check(internal.fill(water(5000), FluidAction.EXECUTE) == 1000, "internal keeps the capacity");
    check(internal.fill(water(1), FluidAction.SIMULATE) == 0, "internal full is full");

    locked[0] = true;
    check(tank.drain(100, FluidAction.EXECUTE).isEmpty() && tank.drain(water(100), FluidAction.EXECUTE).isEmpty(), "outside drain rule refuses both drain forms");
    check(tank.drain(100, FluidAction.SIMULATE).isEmpty(), "outside simulation applies the same rule");
    FluidStack out = internal.drain(water(400), FluidAction.EXECUTE);
    check(out.getAmount() == 400 && tank.getFluidAmount() == 600, "internal drain ignores the outside rule, conserves");
    locked[0] = false;
    check(tank.drain(100, FluidAction.EXECUTE).getAmount() == 100, "live rule: unlocked drains again");

    boolean refused;
    try {
      FluidAccess.full(internal);
      refused = false;
    } catch (IllegalArgumentException expected) {
      refused = true;
    }
    check(refused, "an internal view cannot be wrapped for a capability");
    check(FluidAccess.inTag(FluidTags.WATER).test(water(1)) && !FluidAccess.inTag(FluidTags.WATER).test(new FluidStack(Fluids.LAVA, 1))
        && !FluidAccess.inTag(FluidTags.WATER).test(FluidStack.EMPTY), "tag rule");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void fluidCapabilitiesApplyTankAndFaceRules(GameTestHelper helper) {

    FluidTestBlockEntity be = place(helper);
    IFluidHandler top = be.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.UP).resolve().orElseThrow();
    IFluidHandler unsided = be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).resolve().orElseThrow();

    check(top.fill(new FluidStack(Fluids.LAVA, 100), FluidAction.EXECUTE) == 0, "tank's outside tag rule reaches the capability");
    check(!top.isFluidValid(0, new FluidStack(Fluids.LAVA, 100)) && top.isFluidValid(0, water(1)), "isFluidValid includes the outside rule");
    check(top.fill(water(1000), FluidAction.EXECUTE) == 1000, "water fills from the top");
    check(unsided.fill(water(100), FluidAction.EXECUTE) == 0 && unsided.drain(100, FluidAction.EXECUTE).isEmpty(), "unsided face rule: read only");
    be.locked = true;
    check(top.fill(water(100), FluidAction.EXECUTE) == 0 && top.drain(100, FluidAction.EXECUTE).isEmpty(), "locked: capability refuses both ways");
    check(be.tank.internal().fill(new FluidStack(Fluids.LAVA, 0), FluidAction.EXECUTE) == 0, "zero-amount internal fill is a no-op");
    be.locked = false;
    expect(be.mutations, List.of("FILL:1000 water:outside"), "only the one real transfer is a mutation");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void fluidLoadAndSyncHaveNoGameplaySideEffects(GameTestHelper helper) {

    FluidTestBlockEntity be = place(helper);
    be.tank.internal().fill(new FluidStack(Fluids.LAVA, 700), FluidAction.EXECUTE);
    CompoundTag saved = be.saveWithoutMetadata();
    be.tank.internal().drain(700, FluidAction.EXECUTE);
    be.mutations.clear();
    int observed = be.observations;

    be.load(saved);
    check(be.tank.getFluidAmount() == 700 && be.tank.getFluid().getFluid().isSame(Fluids.LAVA), "load restores the contents");
    check(be.mutations.isEmpty(), "load is not a mutation: " + be.mutations);
    check(be.observations == observed + 1, "load is observed once");

    FluidTestBlockEntity client = new FluidTestBlockEntity(be.getBlockPos(), be.getBlockState());
    client.handleUpdateTag(be.getUpdateTag());
    check(client.tank.getFluidAmount() == 700 && client.mutations.isEmpty(), "initial client sync: contents, no mutation");

    be.syncedData().clearDirty();
    be.tank.internal().drain(200, FluidAction.EXECUTE);
    FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
    check(be.syncedData().writeDelta(buffer), "a mutation marks the tank for sync");
    client.syncedData().readDelta(buffer);
    check(client.tank.getFluidAmount() == 500 && client.mutations.isEmpty(), "delta sync: contents, no mutation");
    check(!client.syncedData().isDirty(), "applying sync does not mark the client dirty");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void fluidContainerInteractionTransfers(GameTestHelper helper) {

    FluidTestBlockEntity be = place(helper);
    ServerPlayer player = player(helper);

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.getFluidAmount() == 1000 && player.getMainHandItem().is(Items.BUCKET), "water bucket empties into the tank");
    expect(be.mutations, List.of("FILL:1000 water:outside"), "the transfer is an outside fill");

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LAVA_BUCKET));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.getFluidAmount() == 1000 && player.getMainHandItem().is(Items.LAVA_BUCKET), "outside tag rule refuses lava; bucket kept");
    check(be.mutations.isEmpty(), "refused transfer: no mutation");

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.isEmpty() && player.getMainHandItem().is(Items.WATER_BUCKET), "empty bucket fills from the tank");
    expect(be.mutations, List.of("DRAIN:1000 water:outside"), "the transfer is an outside drain");

    be.tank.internal().fill(water(500), FluidAction.EXECUTE);
    be.mutations.clear();
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.getFluidAmount() == 500 && player.getMainHandItem().is(Items.BUCKET), "a bucket takes only 1000: nothing moves from 500");
    check(be.mutations.isEmpty(), "no partial bucket, no mutation");

    be.locked = true;
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.getFluidAmount() == 500 && player.getMainHandItem().is(Items.WATER_BUCKET), "locked tank: players refused too");
    be.locked = false;

    be.refuseContainers = true;
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.getFluidAmount() == 500 && player.getMainHandItem().is(Items.WATER_BUCKET), "eligibility rule refuses");
    be.refuseContainers = false;

    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.getFluidAmount() == 1500 && player.getMainHandItem().is(Items.BUCKET), "eligible again: 500 + 1000");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void fluidContainerCreativeAndRemainders(GameTestHelper helper) {

    FluidTestBlockEntity be = place(helper);
    ServerPlayer player = player(helper);
    player.getAbilities().instabuild = true; // creative abilities (a test player has no connection for setGameMode)
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.getFluidAmount() == 1000 && player.getMainHandItem().is(Items.WATER_BUCKET), "creative: tank fills, bucket stays");

    player.getAbilities().instabuild = false;
    for (int i = 0; i < player.getInventory().items.size(); i++) {
      player.getInventory().items.set(i, new ItemStack(Items.STONE, 64)); // full inventory
    }
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET, 2));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(be.tank.isEmpty(), "the tank gave its 1000");
    check(player.getMainHandItem().is(Items.BUCKET) && player.getMainHandItem().getCount() == 1, "one empty bucket left in hand");
    // conservation: the one filled bucket is somewhere (Forge stows it in the inventory if it fits, else drops it at the player)
    int inInventory = 0;
    for (ItemStack stack : player.getInventory().items) {
      inInventory += stack.is(Items.WATER_BUCKET) ? stack.getCount() : 0;
    }
    inInventory += player.getOffhandItem().is(Items.WATER_BUCKET) ? player.getOffhandItem().getCount() : 0;
    AABB around = new AABB(helper.absolutePos(POS)).inflate(8);
    List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, around, e -> e.getItem().is(Items.WATER_BUCKET));
    int onGround = dropped.stream().mapToInt(e -> e.getItem().getCount()).sum();
    check(inInventory + onGround == 1, "the filled bucket is neither lost nor duplicated: inventory " + inInventory + ", dropped "
        + onGround + " (player at " + player.blockPosition() + ")");
    dropped.forEach(ItemEntity::discard);
    helper.succeed();
  }

  // ------------------------------------------------------------------ helpers

  private static FluidStack water(int amount) {

    return new FluidStack(Fluids.WATER, amount);
  }

  private static FluidTestBlockEntity place(GameTestHelper helper) {

    helper.setBlock(POS, AthenaeumTestMod.FLUID_TEST_BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    BlockEntity be = helper.getBlockEntity(POS);

    if (!(be instanceof FluidTestBlockEntity test)) {
      throw new GameTestAssertException("expected FluidTestBlockEntity, got " + be);
    }
    return test;
  }

  private static void expect(List<String> log, List<String> expected, String what) {

    if (!log.equals(expected)) {
      throw new GameTestAssertException(what + ": expected " + expected + ", got " + log);
    }
    log.clear();
  }

  private static void check(boolean ok, String what) {

    if (!ok) {
      throw new GameTestAssertException(what);
    }
  }

  private FluidGameTests() {
  }
}
