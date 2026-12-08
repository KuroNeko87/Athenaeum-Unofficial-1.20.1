/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.client;

import com.kuroneko87.athenaeum.AthenaeumClientConfig;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.Interactions;
import com.kuroneko87.athenaeum.api.interaction.ZoneHit;
import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.interaction.ScriptedInteractionServer;
import com.kuroneko87.athenaeum.testmod.interaction.SlotTestBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Client half of the scripted interaction check (A3.4, D-A30). With {@code -Dathenaeum.scripted.client=true} the dev
 * client connects to a dedicated test server ({@code athenaeum.scripted.address}, default {@code localhost:25599})
 * running {@link ScriptedInteractionServer}, then drives the real client paths:
 * {@code MultiPlayerGameMode#useItemOn} for right clicks (client prediction, use packet, vanilla server handling) and a
 * posted {@code InputEvent.MouseScrollingEvent} for sneak + scroll (Athenaeum's input listener, scroll packet, server
 * validation). The server judges the results ({@code CHECK} lines); the client checks what only it can see: the click
 * result it predicts, the wheel event's cancellation, that its own copy of the device never changes (no client-side
 * simulation), and that its outline pick names the expected zone. Ends with {@code [scripted/client] RESULT ...} and
 * closes the client.
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ScriptedInteractionClient {

  private static final boolean ENABLED = Boolean.getBoolean("athenaeum.scripted.client") && !ScriptedObserverClient.ENABLED;
  /** The actor waits this long for the observer client to start and join (a second Gradle launch). */
  private static final int OBSERVER_TIMEOUT_TICKS = 20 * 600;
  private static final String ADDRESS = System.getProperty("athenaeum.scripted.address", "localhost:25599");
  private static final int JOIN_TIMEOUT_TICKS = 20 * 120;
  private static final double[][] QUADRANT_CENTRES = {{0.25, 0.25}, {0.75, 0.25}, {0.25, 0.75}, {0.75, 0.75}};
  private static final String[] QUADRANT_IDS = {"x0y0", "x1y0", "x0y1", "x1y1"};

  private record Step(int delay, Runnable action) {
  }

  private static boolean connecting;
  private static boolean connectSent;
  private static boolean started;
  private static int waited;
  private static int delay;
  private static final Deque<Step> STEPS = new ArrayDeque<>();
  private static final List<String> FAILURES = new ArrayList<>();
  private static int checks;
  private static int stopIn = -1;

  @SubscribeEvent
  public static void onScreenInit(ScreenEvent.Init.Post event) {

    if (!ENABLED || connecting || !(event.getScreen() instanceof TitleScreen)) {
      return;
    }
    connecting = true; // connect on the next tick, not while the title screen is still initialising
  }

  @SubscribeEvent
  public static void onClientTick(TickEvent.ClientTickEvent event) {

    if (!ENABLED || event.phase != TickEvent.Phase.END) {
      return;
    }
    Minecraft mc = Minecraft.getInstance();

    if (stopIn > 0 && --stopIn == 0) {
      mc.stop();
      return;
    }
    if (!connecting || stopIn >= 0) {
      return;
    }
    if (!connectSent) {
      if (mc.screen instanceof TitleScreen title) {
        connectSent = true;
        log("connecting to " + ADDRESS);
        ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(ADDRESS), new ServerData("athenaeum-scripted", ADDRESS, false), false);
      }
      return;
    }
    if (!started) {
      if (arenaVisible(mc)) {
        started = true;
        plan();
        log("arena visible, " + STEPS.size() + " scripted steps");
      } else if (++waited == ThreadDumps.DUMP_AFTER_TICKS && mc.player == null) {
        ThreadDumps.log("client still not connected " + waited + " ticks after the connect request (screen: " + mc.screen + ")");
      } else if (waited > JOIN_TIMEOUT_TICKS) {
        FAILURES.add("not connected or arena never became visible within " + JOIN_TIMEOUT_TICKS + " ticks (screen: " + mc.screen + ")");
        finish();
      }
      return;
    }
    // A6.3: several game windows run at once and take focus from each other; a window that loses focus opens the
    // pause screen, which then receives the mouse wheel instead of the device (run 20261206-002027). Scripted input
    // does not need focus, so the pause screen is suppressed.
    if (mc.options.pauseOnLostFocus) {
      mc.options.pauseOnLostFocus = false;
    }
    if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) {
      log("closing the pause screen (window lost focus)");
      mc.setScreen(null);
    }
    if (delay > 0) {
      delay--;
      return;
    }
    Step step = STEPS.poll();

    if (step == null) {
      finish();
      return;
    }
    try {
      step.action().run();
    } catch (RuntimeException e) {
      FAILURES.add("step threw " + e);
    }
    delay = step.delay();
  }

  private static boolean arenaVisible(Minecraft mc) {

    return mc.player != null && mc.level != null && mc.level.getBlockEntity(ScriptedInteractionServer.SLOT) instanceof SlotTestBlockEntity
        && mc.player.position().distanceToSqr(Vec3.atBottomCenterOf(ScriptedInteractionServer.STAND)) < 0.25;
  }

  private static void plan() {

    if (!ScriptedInteractionServer.CLAIMS.isEmpty()) {
      planClaims();
      return;
    }
    BlockPos slot = ScriptedInteractionServer.SLOT;
    Vec3 slotFront = new Vec3(slot.getX() + 0.5, slot.getY() + 0.5, slot.getZ() + 1.0); // facing SOUTH: front is the south face

    for (String name : ScriptedInteractionServer.CASES) {
      boolean sneak = name.equals("scroll_down") || name.equals("scroll_up");
      STEPS.add(new Step(10, () -> command("athenaeum_scripted prepare " + name)));
      STEPS.add(new Step(6, () -> sneak(sneak)));
      STEPS.add(new Step(3, () -> aim(slotFront)));
      STEPS.add(new Step(10, () -> act(name, slot)));
      STEPS.add(new Step(2, () -> clientChecks(name, slot)));
      STEPS.add(new Step(10, () -> command("athenaeum_scripted check " + name)));
    }
    STEPS.add(new Step(6, () -> sneak(false)));
    BlockPos quadrants = ScriptedInteractionServer.QUADRANTS;

    for (int q = 0; q < 4; q++) {
      int index = q;
      Vec3 point = ZoneSpace.toLocal(new Vec3(QUADRANT_CENTRES[q][0], QUADRANT_CENTRES[q][1], 0), Direction.SOUTH)
          .add(quadrants.getX(), quadrants.getY(), quadrants.getZ());
      STEPS.add(new Step(3, () -> aim(point)));
      STEPS.add(new Step(1, () -> outline(quadrants, QUADRANT_IDS[index])));
    }
    STEPS.add(new Step(1, () -> expect(AthenaeumClientConfig.showZoneOutlines(), "zone outlines enabled by default")));
    planObserver();
    planRender();

    if (net.minecraftforge.fml.ModList.get().isLoaded("gamestages")) {
      planStages();
    }
  }

  // ------------------------------------------------------------------ A6.5: claim scenario (D-A52)

  /**
   * One claim mod per run ({@code -Pathenaeum.claims}): the observer owns the first shelf's chunk, the actor the
   * second's, the third is unclaimed. On each shelf the actor scrolls up (insert one apple) and down (take one); the
   * server checks the shelf and the actor's inventory after each: unchanged in the observer's claim, changed in its own
   * claim and outside claims.
   */
  private static void planClaims() {

    STEPS.add(new Step(10, () -> command("athenaeum_scripted claims setup")));
    barrier("claims_joined", OBSERVER_TIMEOUT_TICKS);
    STEPS.add(new Step(40, () -> command("athenaeum_scripted claims claim")));
    for (int i = 0; i < ScriptedInteractionServer.CLAIM_CASES.length; i++) {
      String name = ScriptedInteractionServer.CLAIM_CASES[i];
      BlockPos shelf = ScriptedInteractionServer.CLAIM_SHELVES[i];
      STEPS.add(new Step(20, () -> command("athenaeum_scripted claims " + name)));
      STEPS.add(new Step(6, () -> sneak(true)));
      STEPS.add(new Step(3, () -> aim(front(shelf, 0.75, 0.75))));
      STEPS.add(new Step(1, () -> pickIs(shelf, "x1y1", "claims " + name + ": crosshair on the stocked slot")));
      STEPS.add(new Step(10, () -> act("scroll_up", shelf)));
      STEPS.add(new Step(10, () -> command("athenaeum_scripted check claims_" + name + "_insert")));
      STEPS.add(new Step(3, () -> aim(front(shelf, 0.75, 0.75))));
      STEPS.add(new Step(10, () -> act("scroll_down", shelf)));
      STEPS.add(new Step(10, () -> command("athenaeum_scripted check claims_" + name + "_extract")));
      STEPS.add(new Step(6, () -> sneak(false)));
    }
    barrier("done", 20 * 60);
    waitFor("observer left", () -> Minecraft.getInstance().getConnection().getOnlinePlayers().size() == 1, 400);
    STEPS.add(new Step(OBSERVER_PHASE_END, () -> log("claim scenario end")));
  }

  // ------------------------------------------------------------------ A6.3: observer client (D-A54)

  /**
   * The actor's half of the multiplayer check: sets the late-join state and asks for the observer (the verification
   * script starts it on the server's {@code OBSERVER WANTED} line), then acts at the barriers the observer checks
   * between. See {@link ScriptedObserverClient} for what the observer verifies.
   */
  private static void planObserver() {

    BlockPos shelf = ScriptedInteractionServer.OBSERVED_SHELF;
    STEPS.add(new Step(6, () -> sneak(false)));
    STEPS.add(new Step(10, () -> command("athenaeum_scripted prepare observe_start")));
    barrier("joined", OBSERVER_TIMEOUT_TICKS);
    STEPS.add(new Step(3, () -> aim(front(shelf, 0.75, 0.75))));
    STEPS.add(new Step(1, () -> pickIs(shelf, "x1y1", "observer phase: crosshair on the observed slot")));
    STEPS.add(new Step(10, () -> click(shelf))); // real right click: the 10 held apples go in
    STEPS.add(new Step(10, () -> command("athenaeum_scripted check observe_insert")));
    barrier("inserted", 20 * 60);
    barrier("delta_seen", 20 * 60);
    barrier("away", 20 * 60);
    STEPS.add(new Step(6, () -> sneak(true)));
    STEPS.add(new Step(3, () -> aim(front(shelf, 0.75, 0.75))));
    STEPS.add(new Step(10, () -> act("scroll_down", shelf)));
    STEPS.add(new Step(6, () -> sneak(false)));
    STEPS.add(new Step(10, () -> command("athenaeum_scripted check observe_scroll")));
    barrier("changed", 20 * 60);
    barrier("back", 20 * 60);
    if (net.minecraftforge.fml.ModList.get().isLoaded("gamestages")) {
      STEPS.add(new Step(30, () -> command("athenaeum_scripted observe stage_split"))); // wait for GameStages' client sync
      barrier("split", 20 * 60);
      waitFor("per-player hint: the actor, holding the stage, is allowed while the observer is not",
          () -> com.kuroneko87.athenaeum.api.stage.Stages.check(Minecraft.getInstance().player, GATED)
              == com.kuroneko87.athenaeum.api.stage.Stages.Decision.ALLOWED, 200);
      barrier("hints", 20 * 60);
    }
    barrier("done", 20 * 60);
    // the observer disconnects; keep it out of the A4 screenshots
    waitFor("observer left before the render scenes", () -> Minecraft.getInstance().getConnection().getOnlinePlayers().size() == 1, 400);
    STEPS.add(new Step(OBSERVER_PHASE_END, () -> log("observer phase end")));
  }

  /** Delay value marking the end of the observer phase (a negative delay waits nothing). */
  private static final int OBSERVER_PHASE_END = -1;

  /** Polls {@code condition} once per tick for up to {@code timeout} ticks, then records the check. */
  private static void waitFor(String what, java.util.function.BooleanSupplier condition, int timeout) {

    STEPS.add(new Step(0, poller(what, condition, timeout)));
  }

  private static Runnable poller(String what, java.util.function.BooleanSupplier condition, int remaining) {

    return () -> {
      if (condition.getAsBoolean() || remaining <= 0) {
        expect(condition.getAsBoolean(), what);
      } else {
        STEPS.addFirst(new Step(0, poller(what, condition, remaining - 1)));
      }
    };
  }

  /** Arrives at a barrier and waits until the server reports it open (re-sending every second). */
  private static void barrier(String id, int timeout) {

    STEPS.add(new Step(0, barrierPoller(id, timeout, timeout)));
  }

  private static Runnable barrierPoller(String id, int remaining, int timeout) {

    return () -> {
      if (ScriptedBarriers.isOpen(id)) {
        log("barrier " + id + " open");
      } else if (remaining <= 0) {
        expect(false, "barrier " + id + " opened within " + timeout + " ticks (observer client missing or stuck)");
        // drop the rest of the observer phase; the later checks still run
        while (!STEPS.isEmpty() && STEPS.peek().delay() != OBSERVER_PHASE_END) {
          STEPS.poll();
        }
      } else {
        if (remaining % 20 == 0) {
          command("athenaeum_scripted barrier " + id);
        }
        STEPS.addFirst(new Step(0, barrierPoller(id, remaining - 1, timeout)));
      }
    };
  }

  // ------------------------------------------------------------------ A4.3: renderer, screenshots, frame time

  /** Screenshots written to {@code run/scripted-client/screenshots}; the verification script collects them. */
  public static final String[] SCREENSHOTS = {"a4_solid_south", "a4_solid_west", "a4_solid_north", "a4_solid_east", "a4_ghost_held",
      "a4_sneak_quantity"};
  private static final int PROBE_FRAMES = 300;
  private static final List<Long> FRAME_NANOS = new ArrayList<>();
  private static long lastFrame;
  private static boolean probing;

  private static void planRender() {

    STEPS.add(new Step(30, () -> command("athenaeum_scripted prepare render_view")));
    STEPS.add(new Step(1, () -> Minecraft.getInstance().options.hideGui = true));
    STEPS.add(new Step(1, ScriptedInteractionClient::rendererChecks));

    for (int i = 0; i < 4; i++) {
      Direction facing = ScriptedInteractionServer.RENDER_FACINGS[i];
      String name = SCREENSHOTS[i];
      // look just beside the shelf: it is not targeted, so only the solid pass draws, and the whole face is in frame
      STEPS.add(new Step(15, () -> aim(Vec3.atCenterOf(ScriptedInteractionServer.shelf(facing)).relative(facing.getClockWise(), 1.1))));
      STEPS.add(new Step(10, () -> screenshot(name)));
    }
    BlockPos south = ScriptedInteractionServer.shelf(Direction.SOUTH);
    STEPS.add(new Step(10, () -> command("athenaeum_scripted prepare render_hold_stick")));
    STEPS.add(new Step(15, () -> aim(front(south, 0.75, 0.25))));
    STEPS.add(new Step(1, () -> pickIs(south, "x1y0", "ghost scene: crosshair on the empty slot")));
    STEPS.add(new Step(10, () -> screenshot("a4_ghost_held")));
    STEPS.add(new Step(10, () -> command("athenaeum_scripted prepare render_view")));
    STEPS.add(new Step(6, () -> sneak(true)));
    STEPS.add(new Step(15, () -> aim(front(south, 0.75, 0.75))));
    STEPS.add(new Step(1, () -> pickIs(south, "x1y1", "quantity scene: crosshair on the stack of 5")));
    STEPS.add(new Step(10, () -> screenshot("a4_sneak_quantity")));
    STEPS.add(new Step(6, () -> sneak(false)));
    STEPS.add(new Step(1, () -> {
      for (String shot : SCREENSHOTS) {
        expect(new java.io.File(Minecraft.getInstance().gameDirectory, "screenshots/" + shot + ".png").isFile(), "screenshot written: " + shot);
      }
    }));
    // informational frame-time probe (refinement 4; formal performance work is A6)
    STEPS.add(new Step(40, () -> command("athenaeum_scripted prepare render_perf")));
    STEPS.add(new Step(1, () -> startProbe()));
    STEPS.add(new Step(1, () -> waitProbe()));
    STEPS.add(new Step(1, () -> Minecraft.getInstance().options.hideGui = false));
  }

  // ------------------------------------------------------------------ A5.2: real GameStages (verify step 'stages')

  private static final net.minecraft.resources.ResourceLocation GATED = new net.minecraft.resources.ResourceLocation(AthenaeumTestMod.MOD_ID, "gated");
  private static final net.minecraft.resources.ResourceLocation GATED_SCRIPT = new net.minecraft.resources.ResourceLocation(AthenaeumTestMod.MOD_ID, "gated_script");

  private static void planStages() {

    BlockPos slot = ScriptedInteractionServer.SLOT;
    Vec3 slotFront = new Vec3(slot.getX() + 0.5, slot.getY() + 0.5, slot.getZ() + 1.0);
    STEPS.add(new Step(30, () -> command("athenaeum_scripted prepare stage_setup")));
    STEPS.add(new Step(3, () -> {
      expect(com.kuroneko87.athenaeum.api.stage.Stages.provider().map(p -> p.name()).orElse("none").equals("gamestages"), "GameStages adapter is the active provider");
      expect(com.kuroneko87.athenaeum.internal.stage.ClientStageRequirements.get(GATED) != null, "requirement synced to the client at login");
      stageHint(com.kuroneko87.athenaeum.api.stage.Stages.Decision.DENIED, "no stage: client hint denied");
    }));
    STEPS.add(new Step(3, () -> aim(slotFront)));
    STEPS.add(new Step(10, () -> click(slot)));
    STEPS.add(new Step(10, () -> command("athenaeum_scripted check stage_refused")));
    STEPS.add(new Step(30, () -> command("athenaeum_scripted stage grant"))); // wait for GameStages' client sync
    STEPS.add(new Step(3, () -> stageHint(com.kuroneko87.athenaeum.api.stage.Stages.Decision.ALLOWED, "stage acquired: client hint allowed (GameStages sync)")));
    STEPS.add(new Step(3, () -> aim(slotFront)));
    STEPS.add(new Step(10, () -> click(slot)));
    STEPS.add(new Step(10, () -> command("athenaeum_scripted check stage_allowed")));
    STEPS.add(new Step(30, () -> command("athenaeum_scripted stage revoke"))); // wait for GameStages' client sync
    STEPS.add(new Step(3, () -> stageHint(com.kuroneko87.athenaeum.api.stage.Stages.Decision.DENIED, "stage removed: client hint denied again")));
    STEPS.add(new Step(3, () -> aim(slotFront)));
    STEPS.add(new Step(10, () -> click(slot))); // empty hand: extraction must be refused
    STEPS.add(new Step(10, () -> command("athenaeum_scripted check stage_revoked")));
    // requirement change on reload reaches the client after the final state
    STEPS.add(new Step(5, () -> expect(requirementOf(GATED_SCRIPT).contains("athenaeum_other"), "scripted requirement, form 1, synced")));
    STEPS.add(new Step(100, () -> command("athenaeum_scripted stage reload_test_stage"))); // Step waits after its action
    STEPS.add(new Step(5, () -> expect(requirementOf(GATED_SCRIPT).contains("athenaeum_test"), "after /reload: form 2 synced (" + requirementOf(GATED_SCRIPT) + ")")));
    STEPS.add(new Step(100, () -> command("athenaeum_scripted stage reload_other_stage")));
    STEPS.add(new Step(5, () -> expect(requirementOf(GATED_SCRIPT).contains("athenaeum_other"), "after the second /reload: form 1 again (" + requirementOf(GATED_SCRIPT) + ")")));
  }

  private static void stageHint(com.kuroneko87.athenaeum.api.stage.Stages.Decision expected, String what) {

    com.kuroneko87.athenaeum.api.stage.Stages.Decision got = com.kuroneko87.athenaeum.api.stage.Stages.check(Minecraft.getInstance().player, GATED);
    expect(got == expected, what + " (got " + got + ")");
  }

  private static String requirementOf(net.minecraft.resources.ResourceLocation key) {

    com.kuroneko87.athenaeum.internal.stage.ClientStageRequirements.State state = com.kuroneko87.athenaeum.internal.stage.ClientStageRequirements.get(key);
    return state == null ? "none" : String.valueOf(state.requirement());
  }

  private static void click(BlockPos slot) {

    Minecraft mc = Minecraft.getInstance();

    if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(slot)) {
      FAILURES.add("click: crosshair not on " + slot.toShortString() + " (" + mc.hitResult + ")");
      return;
    }
    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
  }

  private static Vec3 front(BlockPos pos, double x, double y) {

    BlockPos shelf = pos;
    Direction facing = Minecraft.getInstance().level.getBlockState(shelf).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
    return ZoneSpace.toLocal(new Vec3(x, y, 0), facing).add(shelf.getX(), shelf.getY(), shelf.getZ());
  }

  private static void rendererChecks() {

    Minecraft mc = Minecraft.getInstance();

    for (Direction facing : ScriptedInteractionServer.RENDER_FACINGS) {
      BlockPos pos = ScriptedInteractionServer.shelf(facing);

      if (!(mc.level.getBlockEntity(pos) instanceof com.kuroneko87.athenaeum.testmod.interaction.DisplayShelfBlockEntity shelf)) {
        FAILURES.add("display shelf " + facing + " missing on the client");
        continue;
      }
      expect(mc.getBlockEntityRenderDispatcher().getRenderer(shelf) instanceof com.kuroneko87.athenaeum.api.client.render.InteractableRenderer<?>,
          "shelf " + facing + ": InteractableRenderer registered");
      int sky = mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos.relative(facing));
      expect(sky >= 14, "shelf " + facing + ": arena lit for the screenshots (sky light in front of the face " + sky + ")");
      expect(shelf.items.getStackInSlot(3).getCount() == 5 && shelf.items.getStackInSlot(1).isEmpty() == (facing == Direction.SOUTH),
          "shelf " + facing + ": stored items synced to the client");
    }
  }

  private static void pickIs(BlockPos pos, String expected, String what) {

    Minecraft mc = Minecraft.getInstance();
    // mc.hitResult is refreshed per rendered frame; a check one tick after aim() could read the previous aim when no
    // frame was drawn in between (run 20261206-165643, ghost scene). Re-pick from the current rotation first.
    mc.gameRenderer.pick(1.0f);
    String got = mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(pos)
        ? Interactions.pick(mc.level, pos, mc.player.getEyePosition(), hit.getLocation(), InteractionHand.MAIN_HAND, InteractionType.USE)
            .map(ZoneHit::zone).map(zone -> zone.id()).orElse("none")
        : "not on the shelf";
    expect(got.equals(expected), what + " (" + got + ")");
  }

  private static void screenshot(String name) {

    Minecraft mc = Minecraft.getInstance();
    net.minecraft.client.Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> log("screenshot " + name));
  }

  private static void startProbe() {

    FRAME_NANOS.clear();
    lastFrame = 0;
    probing = true;
  }

  private static void waitProbe() {

    if (probing) {
      STEPS.addFirst(new Step(5, ScriptedInteractionClient::waitProbe)); // poll until the probe has its frames
      return;
    }
    long[] sorted = FRAME_NANOS.stream().mapToLong(Long::longValue).sorted().toArray();
    double avg = java.util.Arrays.stream(sorted).average().orElse(0) / 1e6;
    double p95 = sorted.length == 0 ? 0 : sorted[(int) (sorted.length * 0.95)] / 1e6;
    log(String.format(java.util.Locale.ROOT, "INFO frame time with 256 display shelves (1024 items) in view: avg %.2f ms, p95 %.2f ms over %d frames (fps limit %d, vsync %s)",
        avg, p95, sorted.length, Minecraft.getInstance().options.framerateLimit().get(), Minecraft.getInstance().options.enableVsync().get()));
  }

  @SubscribeEvent
  public static void onRenderTick(TickEvent.RenderTickEvent event) {

    if (!probing || event.phase != TickEvent.Phase.START) {
      return;
    }
    long now = System.nanoTime();

    if (lastFrame != 0) {
      FRAME_NANOS.add(now - lastFrame);
    }
    lastFrame = now;

    if (FRAME_NANOS.size() >= PROBE_FRAMES) {
      probing = false;
    }
  }

  private static void act(String name, BlockPos slot) {

    Minecraft mc = Minecraft.getInstance();
    LocalPlayer player = mc.player;

    switch (name) {
      case "use_insert", "use_extract", "block_item" -> {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(slot)) {
          FAILURES.add(name + ": crosshair not on the device (" + mc.hitResult + ")");
          return;
        }
        InteractionResult result = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        expect(result == InteractionResult.SUCCESS, name + ": client returns SUCCESS (arm swing, consumed), got " + result);
      }
      case "scroll_down", "scroll_up", "scroll_not_sneaking" -> {
        double delta = name.equals("scroll_up") ? 1 : -1;
        InputEvent.MouseScrollingEvent event = new InputEvent.MouseScrollingEvent(delta, false, false, false, 0, 0);
        MinecraftForge.EVENT_BUS.post(event);
        boolean expectCancel = !name.equals("scroll_not_sneaking");
        expect(event.isCanceled() == expectCancel, name + ": wheel event " + (expectCancel ? "taken" : "left to vanilla")
            + " (sneaking=" + player.isShiftKeyDown() + ", screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getName())
            + ", target=" + (mc.hitResult instanceof BlockHitResult b ? b.getType() + " " + b.getBlockPos().toShortString()
                + ", trace=" + (Interactions.trace(mc.level, b.getBlockPos(), player.getEyePosition(), b.getLocation(), InteractionHand.MAIN_HAND,
                    delta > 0 ? InteractionType.SCROLL_UP : InteractionType.SCROLL_DOWN).isEmpty() ? "empty" : "hit")
                : String.valueOf(mc.hitResult)) + ")");
      }
      default -> FAILURES.add("unknown case " + name);
    }
  }

  private static void clientChecks(String name, BlockPos slot) {

    Minecraft mc = Minecraft.getInstance();

    if (mc.level.getBlockEntity(slot) instanceof SlotTestBlockEntity be) {
      expect(be.input.getStackInSlot(0).isEmpty() && be.output.getStackInSlot(0).isEmpty(),
          name + ": client copy unchanged (no client-side simulation)");
    }
    if (name.equals("use_insert")) {
      expect(mc.player.getMainHandItem().is(Items.OAK_LOG) && mc.player.getMainHandItem().getCount() == 4,
          "use_insert: server-authoritative inventory reached the client (4 logs left)");
    }
  }

  private static void outline(BlockPos pos, String expected) {

    Minecraft mc = Minecraft.getInstance();

    if (!(mc.hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) {
      FAILURES.add("outline " + expected + ": crosshair not on the quadrant block");
      return;
    }
    String got = Interactions.pick(mc.level, pos, mc.player.getEyePosition(), hit.getLocation(), InteractionHand.MAIN_HAND, InteractionType.USE)
        .map(ZoneHit::zone).map(zone -> zone.id()).orElse("none");
    expect(got.equals(expected), "outline pick under the crosshair: expected " + expected + ", got " + got);
  }

  /**
   * Sneaks through the player's movement input, the source {@code LocalPlayer#isShiftKeyDown} reads and the
   * shift-key command to the server follows. Pressing the key mapping does not work for an unfocused window, where
   * keyboard input is re-read from the physical keys (run 20261205-001056: the player never sneaked).
   */
  private static void sneak(boolean down) {

    LocalPlayer player = Minecraft.getInstance().player;

    if (!(player.input instanceof ForcedSneakInput)) {
      player.input = new ForcedSneakInput(player.input);
    }
    ((ForcedSneakInput) player.input).sneak = down;
  }

  /** Delegates movement to the real input and overrides only the sneak flag. */
  private static final class ForcedSneakInput extends Input {

    private final Input delegate;
    private boolean sneak;

    private ForcedSneakInput(Input delegate) {

      this.delegate = delegate;
    }

    @Override
    public void tick(boolean slowDown, float slowDownFactor) {

      this.delegate.tick(slowDown, slowDownFactor);
      this.leftImpulse = this.delegate.leftImpulse;
      this.forwardImpulse = this.delegate.forwardImpulse;
      this.up = this.delegate.up;
      this.down = this.delegate.down;
      this.left = this.delegate.left;
      this.right = this.delegate.right;
      this.jumping = this.delegate.jumping;
      this.shiftKeyDown = this.sneak;
    }
  }

  private static void aim(Vec3 target) {

    LocalPlayer player = Minecraft.getInstance().player;
    Vec3 d = target.subtract(player.getEyePosition());
    float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
    float pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
    player.setYRot(yaw);
    player.setXRot(pitch);
    player.yRotO = yaw;
    player.xRotO = pitch;
    player.setYHeadRot(yaw);
  }

  private static void command(String command) {

    Minecraft.getInstance().player.connection.sendCommand(command);
  }

  private static void expect(boolean ok, String what) {

    checks++;
    if (ok) {
      log("ok " + what);
    } else {
      FAILURES.add(what);
      log("FAIL " + what);
    }
  }

  private static void finish() {

    log("RESULT " + (FAILURES.isEmpty() ? "PASS " + checks + " checks" : "FAIL " + FAILURES.size() + "/" + checks + ": " + FAILURES));
    stopIn = 40;
  }

  private static void log(String message) {

    AthenaeumTestMod.LOGGER.info("[scripted/client] {}", message);
  }

  private ScriptedInteractionClient() {
  }
}
