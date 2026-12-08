/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.client;

import com.kuroneko87.athenaeum.api.stage.Stages;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.interaction.DisplayShelfBlockEntity;
import com.kuroneko87.athenaeum.testmod.interaction.ScriptedInteractionServer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * The observer of the A6.3 scripted multiplayer check (D-A54). With {@code -Dathenaeum.scripted.role=observer} (set by
 * {@code -Pathenaeum.scripted=observer}) a second dev client joins the scripted test server while the acting client
 * ({@link ScriptedInteractionClient}) runs, and checks what it receives itself:
 * <ol>
 *   <li><b>late join:</b> the observed display shelf's state set before it joined, and the render shelves' contents,
 *       arrive in full;</li>
 *   <li><b>delta:</b> the actor's real right click fills the observed shelf; the change reaches the observer;</li>
 *   <li><b>tracking range:</b> moved 320 blocks away, the arena's chunk unloads on its client; the actor takes an item
 *       from the shelf meanwhile; back in range, it receives the current state, not the one it last saw;</li>
 *   <li><b>per-player hints</b> (only with GameStages): the actor holds the stage and the observer does not; each
 *       client's own hint decision follows its own player.</li>
 * </ol>
 * Synchronization with the actor uses the server's barriers ({@link ScriptedBarriers}). Ends with
 * {@code [scripted/observer] RESULT ...} and closes the client.
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ScriptedObserverClient {

  public static final boolean ENABLED = Boolean.getBoolean("athenaeum.scripted.client")
      && "observer".equals(System.getProperty("athenaeum.scripted.role"));
  private static final String ADDRESS = System.getProperty("athenaeum.scripted.address", "localhost:25599");
  private static final int JOIN_TIMEOUT_TICKS = 20 * 180;
  private static final int BARRIER_TIMEOUT_TICKS = 20 * 300;
  private static final ResourceLocation GATED = new ResourceLocation(AthenaeumTestMod.MOD_ID, "gated");

  private record Step(int delay, Runnable action) {
  }

  private static boolean skipOnboarding;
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

    if (!ENABLED || connecting) {
      return;
    }
    if (event.getScreen() instanceof AccessibilityOnboardingScreen) {
      skipOnboarding = true; // fresh run folder: leave the one-time screen on the next tick
      return;
    }
    if (event.getScreen() instanceof TitleScreen) {
      connecting = true;
    }
  }

  @SubscribeEvent
  public static void onClientTick(TickEvent.ClientTickEvent event) {

    if (!ENABLED || event.phase != TickEvent.Phase.END) {
      return;
    }
    Minecraft mc = Minecraft.getInstance();

    if (skipOnboarding) {
      skipOnboarding = false;
      mc.options.onboardAccessibility = false;
      mc.options.save();
      mc.setScreen(new TitleScreen());
      return;
    }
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
      if (inArena(mc)) {
        started = true;
        plan();
        log("joined the running arena, " + STEPS.size() + " scripted steps");
      } else if (++waited == ThreadDumps.DUMP_AFTER_TICKS && mc.player == null) {
        ThreadDumps.log("observer still not connected " + waited + " ticks after the connect request (screen: " + mc.screen + ")");
      } else if (waited > JOIN_TIMEOUT_TICKS) {
        FAILURES.add("not connected or not placed in the arena within " + JOIN_TIMEOUT_TICKS + " ticks (screen: " + mc.screen + ")");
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

  private static boolean inArena(Minecraft mc) {

    return mc.player != null && mc.level != null
        && mc.player.position().distanceToSqr(Vec3.atBottomCenterOf(ScriptedInteractionServer.OBSERVER_STAND)) < 0.25;
  }

  private static void plan() {

    if (!ScriptedInteractionServer.CLAIMS.isEmpty()) { // A6.5: the observer only owns a claim and waits
      barrier("claims_joined");
      barrier("done");
      return;
    }
    BlockPos shelf = ScriptedInteractionServer.OBSERVED_SHELF;
    // 1. late join: the state set before this client connected arrives in full
    waitFor("late join: observed shelf state received in full (" + ScriptedInteractionServer.LATE_JOIN_COUNT + " apples)",
        () -> apples(shelf) == ScriptedInteractionServer.LATE_JOIN_COUNT, 100);
    step(1, () -> {
      if (Minecraft.getInstance().level.getBlockEntity(ScriptedInteractionServer.shelf(Direction.SOUTH)) instanceof DisplayShelfBlockEntity render) {
        expect(render.items.getStackInSlot(3).getCount() == 5 && render.items.getStackInSlot(0).getCount() == 1,
            "late join: render shelf contents received (" + render.items.getStackInSlot(3) + ")");
      } else {
        expect(false, "late join: display shelf present on the observer's client");
      }
    });
    barrier("joined");
    // 2. delta from the actor's real right click
    barrier("inserted");
    waitFor("delta: the actor's insert reached the observer (17 apples)", () -> apples(shelf) == 17, 100);
    barrier("delta_seen");
    // 3. leave the tracking range; the actor changes the slot; come back
    step(1, () -> command("athenaeum_scripted observe away"));
    waitFor("out of range: the arena's chunk unloaded on the observer's client", () -> !chunkLoaded(shelf), 400);
    barrier("away");
    barrier("changed");
    step(1, () -> command("athenaeum_scripted observe back"));
    waitFor("back in range: current state received (16 apples), not the stale 17", () -> chunkLoaded(shelf) && apples(shelf) == 16, 400);
    barrier("back");
    // 4. per-player hints (GameStages run only)
    if (ModList.get().isLoaded("gamestages")) {
      barrier("split");
      waitFor("per-player hint: the observer, without the stage, is denied while the actor holds it",
          () -> Stages.check(Minecraft.getInstance().player, GATED) == Stages.Decision.DENIED, 200);
      barrier("hints");
    }
    barrier("done");
  }

  private static int apples(BlockPos pos) {

    return Minecraft.getInstance().level.getBlockEntity(pos) instanceof DisplayShelfBlockEntity shelf
        ? shelf.items.getStackInSlot(ScriptedInteractionServer.OBSERVED_SLOT).getCount() : -1;
  }

  private static boolean chunkLoaded(BlockPos pos) {

    return Minecraft.getInstance().level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
  }

  private static void step(int delayAfter, Runnable action) {

    STEPS.add(new Step(delayAfter, action));
  }

  /** Polls {@code condition} once per tick (a poll step re-queues itself with no delay) for up to {@code timeout} ticks, then records the check. */
  private static void waitFor(String what, BooleanSupplier condition, int timeout) {

    STEPS.add(new Step(0, poller(what, condition, timeout)));
  }

  private static Runnable poller(String what, BooleanSupplier condition, int remaining) {

    return () -> {
      if (condition.getAsBoolean() || remaining <= 0) {
        expect(condition.getAsBoolean(), what);
      } else {
        STEPS.addFirst(new Step(0, poller(what, condition, remaining - 1)));
      }
    };
  }

  /** Arrives at a barrier and waits until the server reports it open (re-sending every second). */
  private static void barrier(String id) {

    STEPS.add(new Step(0, barrierPoller(id, BARRIER_TIMEOUT_TICKS)));
  }

  private static Runnable barrierPoller(String id, int remaining) {

    return () -> {
      if (ScriptedBarriers.isOpen(id)) {
        log("barrier " + id + " open");
      } else if (remaining <= 0) {
        expect(false, "barrier " + id + " opened within " + BARRIER_TIMEOUT_TICKS + " ticks");
        STEPS.clear(); // the actor is gone or stuck: nothing further can be checked
      } else {
        if (remaining % 20 == 0) {
          command("athenaeum_scripted barrier " + id);
        }
        STEPS.addFirst(new Step(0, barrierPoller(id, remaining - 1)));
      }
    };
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

    AthenaeumTestMod.LOGGER.info("[scripted/observer] {}", message);
  }

  private ScriptedObserverClient() {
  }
}
