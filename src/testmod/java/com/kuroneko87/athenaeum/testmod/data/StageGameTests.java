/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.data;

import com.kuroneko87.athenaeum.api.stage.StageProvider;
import com.kuroneko87.athenaeum.api.stage.Stages;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.interaction.SlotTestBlockEntity;
import com.kuroneko87.athenaeum.testmod.lifecycle.LifecyclePacks;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static com.kuroneko87.athenaeum.testmod.interaction.SlotInteractionGameTestsAccess.clickFront;
import static com.kuroneko87.athenaeum.testmod.interaction.SlotInteractionGameTestsAccess.player;

/**
 * A5.2 GameTests: stage gating through the vanilla click path with an in-memory stage provider (GameStages itself is
 * covered by the scripted GameStages run). Data: {@code data/athenaeum_testmod/athenaeum/stage_requirements/}; the
 * malformed fixture logs one expected ERROR per load. Own batches: the provider override is global.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StageGameTests {

  private static final String T = "empty";

  /** Mutable in-memory provider: the stages a test grants. */
  static final class TestProvider implements StageProvider {

    final Set<String> stages = new HashSet<>();

    @Override
    public String name() {

      return "test";
    }

    @Override
    public boolean hasStage(Player player, String stage) {

      return this.stages.contains(stage);
    }
  }

  static ResourceLocation key(String path) {

    return new ResourceLocation(AthenaeumTestMod.MOD_ID, path);
  }

  static SlotTestBlockEntity gated(GameTestHelper helper, String gate) {

    SlotTestBlockEntity be = com.kuroneko87.athenaeum.testmod.interaction.SlotInteractionGameTestsAccess.place(helper);
    be.gate = gate == null ? null : key(gate);
    return be;
  }

  static void check(boolean ok, String what) {

    if (!ok) {
      throw new GameTestAssertException(what);
    }
  }

  @GameTest(template = T, batch = "stages")
  public static void stageGatingFollowsStages(GameTestHelper helper) {

    TestProvider provider = new TestProvider();
    Stages.overrideProviderForTests(provider);

    try {
      ServerPlayer player = player(helper);
      SlotTestBlockEntity be = gated(helper, "gated");
      check(Stages.check(player, key("gated")) == Stages.Decision.DENIED, "no stage: denied");
      player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, 3));
      clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      check(be.log.isEmpty() && be.input.getStackInSlot(0).isEmpty() && player.getMainHandItem().getCount() == 3,
          "refused click changes nothing (server decides; held stack kept, slot empty, no callback): " + be.log);

      provider.stages.add("athenaeum_test"); // stage acquired
      clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      check(be.input.getStackInSlot(0).getCount() == 3 && player.getMainHandItem().isEmpty(), "after acquiring the stage: inserted");

      provider.stages.remove("athenaeum_test"); // stage removed
      clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      check(be.input.getStackInSlot(0).getCount() == 3 && player.getMainHandItem().isEmpty(), "after removal: extraction refused, item stays");
      helper.succeed();

    } finally {
      Stages.clearTestOverride();
    }
  }

  @GameTest(template = T, batch = "stages")
  public static void stageRequirementStates(GameTestHelper helper) {

    TestProvider provider = new TestProvider();
    ServerPlayer player = player(helper);

    try {
      Stages.overrideProviderForTests(null); // GameStages absent
      check(Stages.check(player, key("gated")) == Stages.Decision.ALLOWED_NO_PROVIDER, "no provider: allowed (1.12)");
      check(Stages.check(player, key("gated_malformed")) == Stages.Decision.ALLOWED_NO_PROVIDER, "no provider: malformed does not lock anything");
      SlotTestBlockEntity be = gated(helper, "gated");
      player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG));
      clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      check(be.input.getStackInSlot(0).getCount() == 1, "no provider: the gated block works normally");

      Stages.overrideProviderForTests(provider);
      check(Stages.check(player, key("not_defined")) == Stages.Decision.ALLOWED_NO_REQUIREMENT, "absent requirement: allowed");
      check(Stages.check(player, key("gated_disabled")) == Stages.Decision.ALLOWED_NO_REQUIREMENT, "disabled requirement: allowed");
      check(Stages.REQUIREMENTS.entry(key("gated_malformed")).map(e -> e.status().name()).orElse("absent").equals("MALFORMED"), "malformed kept");
      provider.stages.add("athenaeum_test");
      check(Stages.check(player, key("gated_malformed")) == Stages.Decision.DENIED_MALFORMED, "malformed: denied even with stages (fail closed)");
      // nested any_of[all_of[...], not(...)], names lower-cased on load
      check(Stages.check(player, key("gated_nested")) == Stages.Decision.ALLOWED, "nested: not(banned) holds");
      provider.stages.add("athenaeum_banned");
      check(Stages.check(player, key("gated_nested")) == Stages.Decision.DENIED, "nested: banned, and all_of incomplete");
      provider.stages.add("athenaeum_extra");
      check(Stages.check(player, key("gated_nested")) == Stages.Decision.ALLOWED, "nested: all_of [athenaeum_test (from Athenaeum_Test), athenaeum_extra] holds");
      helper.succeed();

    } finally {
      Stages.clearTestOverride();
    }
  }

  /** A requirement set by a script changes on reload; the stale form does not survive. */
  @GameTest(template = T, batch = "stages_reload", timeoutTicks = 6000)
  public static void stageRequirementFollowsReload(GameTestHelper helper) {

    MinecraftServer server = helper.getLevel().getServer();
    ServerPlayer player = player(helper);
    TestProvider provider = new TestProvider();
    provider.stages.add("athenaeum_test");
    AtomicReference<CompletableFuture<Void>> reload = new AtomicReference<>();
    Stages.overrideProviderForTests(provider);
    check(!DataRegistryFixtures.scriptRequiresTestStage, "starts with the any_of[athenaeum_other] form");
    check(Stages.check(player, key("gated_script")) == Stages.Decision.DENIED, "script form 1: needs athenaeum_other");

    helper.startSequence()
        .thenExecute(() -> {
          DataRegistryFixtures.scriptRequiresTestStage = true;
          reload.set(LifecyclePacks.reloadWithExtraPack(server, false));
        })
        .thenWaitUntil(() -> await(reload.get()))
        .thenExecute(() -> check(Stages.check(player, key("gated_script")) == Stages.Decision.ALLOWED, "after reload: script form 2 (athenaeum_test) applies"))
        .thenExecute(() -> {
          DataRegistryFixtures.scriptRequiresTestStage = false;
          reload.set(LifecyclePacks.reloadWithExtraPack(server, false));
        })
        .thenWaitUntil(() -> await(reload.get()))
        .thenExecute(() -> {
          check(Stages.check(player, key("gated_script")) == Stages.Decision.DENIED, "after the second reload: back to form 1, form 2 did not persist");
          Stages.clearTestOverride();
        })
        .thenSucceed();
  }

  private static void await(CompletableFuture<Void> future) {

    if (future == null || !future.isDone()) {
      throw new GameTestAssertException("waiting for data reload");
    }
    if (future.isCompletedExceptionally()) {
      future.join();
    }
  }

  private StageGameTests() {
  }
}
