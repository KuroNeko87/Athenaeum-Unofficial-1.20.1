/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.api.interaction.InteractionEvent;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.Interactions;
import com.kuroneko87.athenaeum.api.interaction.ZoneHit;
import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlockEntity.Scenario;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A3.1 GameTests: clicks go through the real vanilla server path ({@code ServerPlayerGameMode#useItemOn}, which fires
 * Forge's {@code RightClickBlock}, applies the sneak rule and places items) with a server player that is not added to
 * the world (it loads no chunks and leaves nothing behind). Covered: orientation × zones, priority, distance and
 * declaration order, PASS/FAIL/CONSUME_PARTIAL semantics, click consumption, sneaking, fall-through, hands, sides,
 * invalid requests (obstruction, reach, hit point, removed or replaced block), gating, event context and cancellation,
 * single execution per click, and client/server ranking agreement ({@link Interactions#pick}).
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class InteractionGameTests {

  private static final String T = "empty";
  private static final String BATCH = "interaction";
  private static final BlockPos POS = new BlockPos(1, 1, 1);
  private static final double[][] QUADRANT_CENTRES = {{0.25, 0.25}, {0.75, 0.25}, {0.25, 0.75}, {0.75, 0.75}};
  private static final String[] QUADRANT_IDS = {"x0y0", "x1y0", "x0y1", "x1y1"};

  @GameTest(template = T, batch = BATCH)
  public static void intZonesFollowFacing(GameTestHelper helper) {

    ServerPlayer player = player(helper);

    for (Direction facing : Direction.Plane.HORIZONTAL) {
      for (int q = 0; q < 4; q++) {
        InteractionTestBlockEntity be = place(helper, facing, Scenario.QUADRANTS);
        Vec3 hit = frontPoint(helper, facing, QUADRANT_CENTRES[q][0], QUADRANT_CENTRES[q][1]);
        aim(player, hit, front(facing), 2.0);
        InteractionResult result = click(helper, player, hit, front(facing), InteractionHand.MAIN_HAND);
        expect(helper, be.log, List.of(QUADRANT_IDS[q] + ":USE:MAIN_HAND"), facing + " quadrant " + QUADRANT_IDS[q]);
        helper.assertTrue(result == InteractionResult.CONSUME, facing + ": server returns CONSUME (no second swing), got " + result);
        Optional<ZoneHit> pick = Interactions.pick(helper.getLevel(), abs(helper), player.getEyePosition(), hit,
            InteractionHand.MAIN_HAND, InteractionType.USE);
        helper.assertTrue(pick.isPresent() && pick.get().zone().id().equals(QUADRANT_IDS[q]),
            facing + ": pick (client outline) agrees with the server, got " + pick.map(h -> h.zone().id()).orElse("none"));
      }
    }
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void intPriorityDistanceDeclaration(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    String[][] cases = {{"OVERLAP", "far_high", "priority beats distance"}, {"NEAREST", "near", "equal priority: nearer wins"},
        {"TWINS", "twin_a", "equal priority and distance: declaration order"}};

    for (String[] c : cases) {
      InteractionTestBlockEntity be = place(helper, Direction.NORTH, Scenario.valueOf(c[0]));
      clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      expect(helper, be.log, List.of(c[1] + ":USE:MAIN_HAND"), c[2]);
    }
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void intResultSemantics(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    InteractionTestBlockEntity be = place(helper, Direction.NORTH, Scenario.CHAIN);
    be.results.put("first", InteractionResult.PASS);
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("first:USE:MAIN_HAND", "second:USE:MAIN_HAND"), "PASS falls through to the next zone only");

    be.setScenario(Scenario.CHAIN);
    be.results.put("first", InteractionResult.FAIL);
    InteractionResult result = clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("first:USE:MAIN_HAND"), "FAIL stops the chain");
    helper.assertTrue(result == InteractionResult.CONSUME, "FAIL keeps the click consumed");

    be.setScenario(Scenario.CHAIN);
    be.results.put("first", InteractionResult.PASS);
    be.results.put("second", InteractionResult.CONSUME_PARTIAL);
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("first:USE:MAIN_HAND", "second:USE:MAIN_HAND"), "CONSUME_PARTIAL stops the chain");

    be.setScenario(Scenario.CHAIN);
    for (String id : new String[]{"first", "second", "third"}) {
      be.results.put(id, InteractionResult.PASS);
    }
    result = clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("first:USE:MAIN_HAND", "second:USE:MAIN_HAND", "third:USE:MAIN_HAND"), "all PASS: each zone once");
    helper.assertTrue(result == InteractionResult.CONSUME, "all PASS: still consumed (1.12)");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void intConsumptionAndSneaking(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    BlockPos inFront = POS.relative(Direction.NORTH);
    InteractionTestBlockEntity be = place(helper, Direction.NORTH, Scenario.QUADRANTS);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE, 4));

    clickFront(helper, player, Direction.NORTH, 0.25, 0.25);
    expect(helper, be.log, List.of("x0y0:USE:MAIN_HAND"), "held item: the zone runs");
    helper.assertBlockNotPresent(Blocks.STONE, inFront);
    helper.assertTrue(player.getMainHandItem().getCount() == 4, "consumed click places nothing and uses no item");

    be.log.clear();
    Vec3 top = Vec3.atBottomCenterOf(abs(helper)).add(0, 1, 0.4); // top face at canonical z 0.9: outside every quadrant zone
    aim(player, top, Direction.UP, 2.0);
    InteractionResult result = click(helper, player, top, Direction.UP, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "no zone under the cursor");
    helper.assertTrue(result == InteractionResult.CONSUME, "unhandled click still consumed (1.12)");
    helper.assertBlockNotPresent(Blocks.STONE, POS.above());

    player.setShiftKeyDown(true);
    clickFront(helper, player, Direction.NORTH, 0.25, 0.25);
    expect(helper, be.log, List.of(), "sneak + item: vanilla skips the block, no zone runs");
    helper.assertBlockPresent(Blocks.STONE, inFront);
    helper.assertTrue(player.getMainHandItem().getCount() == 3, "sneak + item places the item (vanilla, 1.12)");

    helper.setBlock(inFront, Blocks.AIR);
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    clickFront(helper, player, Direction.NORTH, 0.75, 0.75);
    expect(helper, be.log, List.of("x1y1:USE:MAIN_HAND"), "sneak with empty hands reaches the zones (1.12)");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void intFallThroughIsGeometric(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    BlockPos inFront = POS.relative(Direction.NORTH);
    InteractionTestBlockEntity be = place(helper, Direction.NORTH, Scenario.FALL_THROUGH);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE, 2));

    InteractionResult result = clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("small:USE:MAIN_HAND"), "inside the zone: runs");
    helper.assertTrue(result == InteractionResult.CONSUME, "inside the zone: consumed");
    helper.assertBlockNotPresent(Blocks.STONE, inFront);

    be.log.clear();
    be.results.put("small", InteractionResult.PASS);
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    helper.assertBlockNotPresent(Blocks.STONE, inFront);
    helper.assertTrue(player.getMainHandItem().getCount() == 2, "a zone that PASSes does not turn the click into item use");

    be.log.clear();
    clickFront(helper, player, Direction.NORTH, 0.1, 0.1);
    expect(helper, be.log, List.of(), "outside the zone: nothing runs");
    helper.assertBlockPresent(Blocks.STONE, inFront);
    helper.assertTrue(player.getMainHandItem().getCount() == 1, "outside the zone: the click falls through to item use");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void intHandsAndSides(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    InteractionTestBlockEntity be = place(helper, Direction.NORTH, Scenario.QUADRANTS);
    InteractionResult result = clickFront(helper, player, Direction.NORTH, 0.25, 0.25, InteractionHand.OFF_HAND);
    expect(helper, be.log, List.of(), "default zones ignore the off hand (a duplicate off-hand request runs nothing)");
    helper.assertTrue(result == InteractionResult.CONSUME, "off-hand request still consumed");

    be.setScenario(Scenario.HANDS);
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of(), "off-hand-only zone ignores the main hand");
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5, InteractionHand.OFF_HAND);
    expect(helper, be.log, List.of("off_only:USE:OFF_HAND"), "off-hand-only zone runs for the off hand");

    be.setScenario(Scenario.SIDES);
    Vec3 top = Vec3.atBottomCenterOf(abs(helper)).add(0, 1, 0);
    aim(player, top, Direction.UP, 2.0);
    click(helper, player, top, Direction.UP, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "NORTH-only zone ignores a hit from the top");
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("front_only:USE:MAIN_HAND"), "NORTH-only zone runs from the front");

    place(helper, Direction.EAST, Scenario.SIDES);
    be = (InteractionTestBlockEntity) helper.getBlockEntity(POS);
    clickFront(helper, player, Direction.EAST, 0.5, 0.5);
    expect(helper, be.log, List.of("front_only:USE:MAIN_HAND"), "canonical sides rotate with the block (EAST facing, east face)");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void intInvalidRequestsRunNothing(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    InteractionTestBlockEntity be = place(helper, Direction.NORTH, Scenario.QUADRANTS);
    Vec3 hit = frontPoint(helper, Direction.NORTH, 0.25, 0.25);

    helper.setBlock(POS.relative(Direction.NORTH), Blocks.STONE);
    aim(player, hit, Direction.NORTH, 2.5);
    click(helper, player, hit, Direction.NORTH, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "obstructed: no clicking through blocks");
    helper.setBlock(POS.relative(Direction.NORTH), Blocks.AIR);

    aim(player, hit, Direction.NORTH, 12);
    click(helper, player, hit, Direction.NORTH, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "out of reach");

    aim(player, hit, Direction.NORTH, 2.0);
    Vec3 beyond = hit.add(0, 0, 3);
    click(helper, player, beyond, Direction.NORTH, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "claimed hit point outside the block's cube");
    click(helper, player, new Vec3(Double.NaN, hit.y, hit.z), Direction.NORTH, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "non-finite hit point");

    be.allow = false;
    click(helper, player, hit, Direction.NORTH, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "canInteract refused (module, stages, permission)");
    be.allow = true;
    be.cooldown = 5;
    click(helper, player, hit, Direction.NORTH, InteractionHand.MAIN_HAND);
    expect(helper, be.log, List.of(), "cooldown");
    be.cooldown = 0;

    BlockState oldState = helper.getBlockState(POS);
    BlockPos abs = abs(helper);
    helper.setBlock(POS, Blocks.STONE);
    InteractionResult result = Interactions.use(oldState, helper.getLevel(), abs, player, InteractionHand.MAIN_HAND,
        new BlockHitResult(hit, Direction.NORTH, abs, false));
    expect(helper, be.log, List.of(), "block removed: the stale block entity never runs");
    helper.assertTrue(result == InteractionResult.PASS, "block removed: PASS (not interactable)");

    InteractionTestBlockEntity fresh = place(helper, Direction.NORTH, Scenario.QUADRANTS);
    result = Interactions.use(Blocks.STONE.defaultBlockState(), helper.getLevel(), abs, player, InteractionHand.MAIN_HAND,
        new BlockHitResult(hit, Direction.NORTH, abs, false));
    expect(helper, fresh.log, List.of(), "caller's block state does not match the block at the position");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void intEventContextAndCancellation(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    BlockPos abs = abs(helper);
    InteractionTestBlockEntity be = place(helper, Direction.NORTH, Scenario.CHAIN);
    be.results.put("first", InteractionResult.PASS);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK, 3));

    try {
      InteractionTestEvents.watch(abs, null);
      clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      helper.assertTrue(InteractionTestEvents.SEEN.size() == 2, "one event per attempted zone (first, second), got " + InteractionTestEvents.SEEN.size());
      InteractionEvent e = InteractionTestEvents.SEEN.get(0);
      helper.assertTrue(e.getPlayer() == player && e.getLevel() == helper.getLevel() && e.getPos().equals(abs)
          && e.getBlockEntity() == be && e.getZone().id().equals("first") && e.getType() == InteractionType.USE
          && e.getHand() == InteractionHand.MAIN_HAND && e.getHeldItem().is(Items.STICK) && e.getHeldItem().getCount() == 3,
          "event carries player, level, pos, block entity, zone, type, hand and held item");

      be.setScenario(Scenario.CHAIN);
      be.results.put("first", InteractionResult.PASS);
      InteractionTestEvents.watch(abs, "second");
      InteractionResult result = clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      expect(helper, be.log, List.of("first:USE:MAIN_HAND"), "cancelling 'second' stops it and keeps 'third' from running instead");
      helper.assertTrue(result == InteractionResult.CONSUME, "cancelled interaction stays consumed");

      be.setScenario(Scenario.CHAIN);
      InteractionTestEvents.watch(abs, "first");
      clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      expect(helper, be.log, List.of(), "cancelled before any mutation: nothing runs");
    } finally {
      InteractionTestEvents.clear();
    }
    helper.succeed();
  }

  // ------------------------------------------------------------------ helpers

  /** A server player outside the world's player list: never ticks, loads no chunks, needs no cleanup. */
  static ServerPlayer player(GameTestHelper helper) {

    ServerLevel level = helper.getLevel();
    return new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "a3-test"));
  }

  static InteractionTestBlockEntity place(GameTestHelper helper, Direction facing, Scenario scenario) {

    helper.setBlock(POS, AthenaeumTestMod.INTERACTION_TEST_BLOCK.get().defaultBlockState()
        .setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
    BlockEntity be = helper.getBlockEntity(POS);

    if (!(be instanceof InteractionTestBlockEntity test)) {
      throw new GameTestAssertException("expected InteractionTestBlockEntity, got " + be);
    }
    test.setScenario(scenario);
    return test;
  }

  static BlockPos abs(GameTestHelper helper) {

    return helper.absolutePos(POS);
  }

  /** The world-space side showing the canonical NORTH face. */
  static Direction front(Direction facing) {

    return ZoneSpace.toLocal(Direction.NORTH, facing);
  }

  /** World point on the canonical front face (canonical z = 0) at canonical (x, y). */
  static Vec3 frontPoint(GameTestHelper helper, Direction facing, double x, double y) {

    BlockPos abs = abs(helper);
    return ZoneSpace.toLocal(new Vec3(x, y, 0), facing).add(abs.getX(), abs.getY(), abs.getZ());
  }

  /** Puts the player's eyes {@code distance} blocks out from {@code hit} along {@code outward}. */
  static void aim(ServerPlayer player, Vec3 hit, Direction outward, double distance) {

    Vec3 eye = hit.add(Vec3.atLowerCornerOf(outward.getNormal()).scale(distance));
    player.moveTo(eye.x, eye.y - player.getEyeHeight(), eye.z, 0, 0);
  }

  static InteractionResult click(GameTestHelper helper, ServerPlayer player, Vec3 hit, Direction face, InteractionHand hand) {

    return player.gameMode.useItemOn(player, helper.getLevel(), player.getItemInHand(hand), hand,
        new BlockHitResult(hit, face, abs(helper), false));
  }

  static InteractionResult clickFront(GameTestHelper helper, ServerPlayer player, Direction facing, double x, double y) {

    return clickFront(helper, player, facing, x, y, InteractionHand.MAIN_HAND);
  }

  static InteractionResult clickFront(GameTestHelper helper, ServerPlayer player, Direction facing, double x, double y, InteractionHand hand) {

    Vec3 hit = frontPoint(helper, facing, x, y);
    aim(player, hit, front(facing), 2.0);
    return click(helper, player, hit, front(facing), hand);
  }

  static void expect(GameTestHelper helper, List<String> log, List<String> expected, String what) {

    if (!log.equals(expected)) {
      throw new GameTestAssertException(what + ": expected " + expected + ", got " + log);
    }
    log.clear();
  }

  private InteractionGameTests() {
  }
}
