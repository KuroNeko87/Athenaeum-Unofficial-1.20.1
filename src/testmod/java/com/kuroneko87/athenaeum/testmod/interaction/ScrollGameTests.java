/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.AthenaeumConfig;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.internal.interaction.ScrollRequests;
import com.kuroneko87.athenaeum.internal.network.ScrollInteractionPacket;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.abs;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.aim;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.frontPoint;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.player;
import static com.kuroneko87.athenaeum.testmod.interaction.SlotInteractionGameTests.check;
import static com.kuroneko87.athenaeum.testmod.interaction.SlotInteractionGameTests.place;

/**
 * A3.3 GameTests: the server handler of the scroll request ({@link ScrollRequests#handle}, the method the network
 * handler calls) with valid and hostile payloads: server-side sneak check, reach pre-check, unloaded target (never
 * loaded on request), wrong block, hit point outside the block or non-finite, spectator, rate limit and its cleanup on
 * logout, {@code InteractionEvent} cancellation and the server switch {@code allow_scroll_interactions}.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ScrollGameTests {

  private static final String T = "empty";
  private static final String BATCH = "interaction";
  private static final BlockPos POS = new BlockPos(1, 1, 1);

  @GameTest(template = T, batch = BATCH)
  public static void scrollRequestsAreValidatedOnTheServer(GameTestHelper helper) {

    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 10));
    Vec3 hit = frontPoint(helper, Direction.NORTH, 0.5, 0.5);
    // a fresh player per request keeps the per-tick rate limit out of these checks

    ServerPlayer standing = sneaker(helper, 2.0);
    standing.setShiftKeyDown(false);
    expectRefused(helper, be, standing, request(helper, false, hit), ScrollRequests.Result.NOT_SNEAKING, "not sneaking on the server");

    check(helper, ScrollRequests.handle(sneaker(helper, 2.0), request(helper, false, hit)) == ScrollRequests.Result.ACCEPTED
        && be.input.getStackInSlot(0).getCount() == 9, "valid scroll down takes one");

    expectRefused(helper, be, sneaker(helper, 12), request(helper, false, hit), ScrollRequests.Result.TOO_FAR, "out of reach");

    ServerLevel level = helper.getLevel();
    BlockPos unloaded = abs(helper).offset(200_000, 0, 0);
    boolean loadedBefore = level.isLoaded(unloaded);
    ScrollRequests.Result r = ScrollRequests.handle(sneaker(helper, 2.0), new ScrollInteractionPacket(unloaded, false, Vec3.atCenterOf(unloaded)));
    check(helper, r == ScrollRequests.Result.TOO_FAR || r == ScrollRequests.Result.NOT_LOADED, "far, unloaded target refused, got " + r);
    check(helper, !loadedBefore && !level.isLoaded(unloaded), "the request did not load the chunk");

    int before = be.input.getStackInSlot(0).getCount();
    ScrollInteractionPacket[] hostile = {
        new ScrollInteractionPacket(abs(helper).above(), false, hit.add(0, 1, 0)), // not an interactable block
        new ScrollInteractionPacket(abs(helper), false, hit.add(0, 0, 3)),          // hit point outside the block
        new ScrollInteractionPacket(abs(helper), false, new Vec3(Double.NaN, hit.y, hit.z)),
        new ScrollInteractionPacket(abs(helper), false, new Vec3(hit.x, Double.POSITIVE_INFINITY, hit.z))};
    for (ScrollInteractionPacket packet : hostile) {
      ScrollRequests.Result result = ScrollRequests.handle(sneaker(helper, 2.0), packet);
      check(helper, result == ScrollRequests.Result.ACCEPTED, "pre-checks pass, so the executor's own checks are what refuse it (got " + result + ")");
    }
    check(helper, be.input.getStackInSlot(0).getCount() == before, "wrong block, hit outside the block, NaN and infinite hit points change nothing");

    ServerPlayer spectator = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "a3-spectator")) {

      @Override
      public boolean isSpectator() {

        return true;
      }
    };
    spectator.setShiftKeyDown(true);
    aim(spectator, hit, Direction.NORTH, 2.0);
    ScrollRequests.handle(spectator, request(helper, false, hit));
    check(helper, be.input.getStackInSlot(0).getCount() == before, "spectators cannot scroll");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void scrollRateLimitAndCleanup(GameTestHelper helper) {

    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 16));
    ServerPlayer player = player(helper);
    player.setShiftKeyDown(true);
    Vec3 hit = aimed(helper, player, 2.0);

    int limited = 0;
    for (int i = 0; i < 10; i++) {
      if (ScrollRequests.handle(player, request(helper, false, hit)) == ScrollRequests.Result.RATE_LIMITED) {
        limited++;
      }
    }
    int afterBurst = be.input.getStackInSlot(0).getCount();
    check(helper, afterBurst == 16 - ScrollRequests.MAX_PER_TICK && limited == 10 - ScrollRequests.MAX_PER_TICK,
        "burst of 10 in one tick: " + ScrollRequests.MAX_PER_TICK + " run, the rest refused (left " + afterBurst + ", refused " + limited + ")");

    helper.runAfterDelay(1, () -> {
      ScrollRequests.handle(player, request(helper, false, hit));
      check(helper, be.input.getStackInSlot(0).getCount() == afterBurst - 1, "next tick: accepted again");
      check(helper, ScrollRequests.isTracked(player.getUUID()), "rate-limit state exists while online");
      MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
      check(helper, !ScrollRequests.isTracked(player.getUUID()), "rate-limit state removed on logout");
      helper.succeed();
    });
  }

  @GameTest(template = T, batch = BATCH)
  public static void scrollRespectsEventAndServerSwitch(GameTestHelper helper) {

    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 10));
    ServerPlayer player = player(helper);
    player.setShiftKeyDown(true);
    Vec3 hit = aimed(helper, player, 2.0);

    try {
      InteractionTestEvents.watch(abs(helper), "slot");
      ScrollRequests.handle(player, request(helper, false, hit));
      check(helper, InteractionTestEvents.SEEN.size() == 1 && InteractionTestEvents.SEEN.get(0).getType() == InteractionType.SCROLL_DOWN,
          "scroll is announced through InteractionEvent with its type");
      check(helper, be.input.getStackInSlot(0).getCount() == 10, "cancelled scroll changes nothing");
    } finally {
      InteractionTestEvents.clear();
    }

    try {
      AthenaeumConfig.overrideAllowScrollInteractionsForTests(false);
      check(helper, ScrollRequests.handle(player, request(helper, false, hit)) == ScrollRequests.Result.DISABLED
          && be.input.getStackInSlot(0).getCount() == 10, "server switch off: refused");
    } finally {
      AthenaeumConfig.overrideAllowScrollInteractionsForTests(null);
    }
    helper.runAfterDelay(1, () -> {
      ScrollRequests.handle(player, request(helper, false, hit));
      check(helper, be.input.getStackInSlot(0).getCount() == 9, "switch back on: works again");
      helper.succeed();
    });
  }

  private static ServerPlayer sneaker(GameTestHelper helper, double distance) {

    ServerPlayer player = player(helper);
    player.setShiftKeyDown(true);
    aimed(helper, player, distance);
    return player;
  }

  private static Vec3 aimed(GameTestHelper helper, ServerPlayer player, double distance) {

    Vec3 hit = frontPoint(helper, Direction.NORTH, 0.5, 0.5);
    aim(player, hit, Direction.NORTH, distance);
    return hit;
  }

  private static ScrollInteractionPacket request(GameTestHelper helper, boolean up, Vec3 hit) {

    return new ScrollInteractionPacket(abs(helper), up, hit);
  }

  private static void expectRefused(GameTestHelper helper, SlotTestBlockEntity be, ServerPlayer player, ScrollInteractionPacket packet,
                                    ScrollRequests.Result expected, String what) {

    int before = be.input.getStackInSlot(0).getCount();
    ScrollRequests.Result result = ScrollRequests.handle(player, packet);
    check(helper, result == expected && be.input.getStackInSlot(0).getCount() == before, what + ": expected " + expected + ", got " + result);
  }

  private ScrollGameTests() {
  }
}
