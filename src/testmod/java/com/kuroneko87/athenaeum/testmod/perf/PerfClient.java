/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.perf;

import com.kuroneko87.athenaeum.internal.client.ClientSyncHandler;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Client half of the A6.4 performance measurement (D-A51; {@code -Pathenaeum.perf=client}). Joins the perf server,
 * starts the run, and reports what only the client sees: the delta packets and bytes it received in each "changing"
 * window (sent back to the server for the report), and, informationally, its frame time with vsync off and no frame
 * cap while the {@value PerfServer#BLOCK_ENTITIES} block entities change in view. Ends with
 * {@code [perf/client] RESULT ...} when the server announces the end of the run.
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PerfClient {

  private static final boolean ENABLED = Boolean.getBoolean("athenaeum.perf.client");
  private static final String ADDRESS = System.getProperty("athenaeum.perf.address", "localhost:25596");
  private static final int JOIN_TIMEOUT_TICKS = 20 * 180;
  private static final int RUN_TIMEOUT_TICKS = 20 * 60 * 20;
  private static final int PROBE_FRAMES = 600;

  private static boolean skipOnboarding;
  private static boolean connecting;
  private static boolean connectSent;
  private static boolean joined;
  private static int ticks;
  private static long packetsAtStart;
  private static long bytesAtStart;
  private static boolean probing;
  private static long lastFrame;
  private static final List<Long> FRAMES = new ArrayList<>();
  private static int stopIn = -1;

  @SubscribeEvent
  public static void onScreenInit(ScreenEvent.Init.Post event) {

    if (!ENABLED || connecting) {
      return;
    }
    if (event.getScreen() instanceof AccessibilityOnboardingScreen) {
      skipOnboarding = true;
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
    mc.options.pauseOnLostFocus = false; // the client must keep rendering and ticking without focus (A6.3 lesson)
    if (mc.screen instanceof PauseScreen) {
      mc.setScreen(null);
    }
    if (!connectSent) {
      if (mc.screen instanceof TitleScreen title) {
        connectSent = true;
        log("connecting to " + ADDRESS);
        ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(ADDRESS), new ServerData("athenaeum-perf", ADDRESS, false), false);
      }
      return;
    }
    ticks++;
    if (!joined) {
      if (mc.player != null && mc.level != null && ticks > 40) {
        joined = true;
        ticks = 0;
        log("joined; starting the run");
        mc.player.connection.sendCommand("athenaeum_perf run");
      } else if (ticks > JOIN_TIMEOUT_TICKS) {
        finish("FAIL not connected within " + JOIN_TIMEOUT_TICKS + " ticks (screen: " + mc.screen + ")");
      }
      return;
    }
    if (ticks > RUN_TIMEOUT_TICKS) {
      finish("FAIL the server did not finish the run within " + RUN_TIMEOUT_TICKS + " ticks");
    }
  }

  @SubscribeEvent
  public static void onChat(ClientChatReceivedEvent event) {

    if (!ENABLED) {
      return;
    }
    String text = event.getMessage().getString();

    if (!text.startsWith("[perf] ")) {
      return;
    }
    String message = text.substring("[perf] ".length());
    Minecraft mc = Minecraft.getInstance();

    if (message.startsWith("mark changing_") && message.endsWith("_start")) {
      packetsAtStart = ClientSyncHandler.packetsReceived();
      bytesAtStart = ClientSyncHandler.bytesReceived();
      if (message.equals("mark changing_0_start")) {
        startProbe(mc);
      }
    } else if (message.startsWith("mark changing_") && message.endsWith("_end")) {
      String window = message.substring("mark ".length(), message.length() - "_end".length());
      long packets = ClientSyncHandler.packetsReceived() - packetsAtStart;
      long bytes = ClientSyncHandler.bytesReceived() - bytesAtStart;
      log("window " + window + ": received " + packets + " delta packets, " + bytes + " bytes");
      mc.player.connection.sendCommand("athenaeum_perf client " + window + " " + packets + " " + bytes);
    } else if (message.startsWith("done ")) {
      finish(message.equals("done complete") ? "PASS run complete" : "FAIL run " + message.substring(5));
    }
  }

  private static void startProbe(Minecraft mc) {

    mc.options.enableVsync().set(false);
    mc.options.framerateLimit().set(260); // the slider's "unlimited"
    mc.getWindow().updateVsync(false);
    FRAMES.clear();
    lastFrame = 0;
    probing = true;
  }

  @SubscribeEvent
  public static void onRenderTick(TickEvent.RenderTickEvent event) {

    if (!probing || event.phase != TickEvent.Phase.START) {
      return;
    }
    long now = System.nanoTime();

    if (lastFrame != 0) {
      FRAMES.add(now - lastFrame);
    }
    lastFrame = now;

    if (FRAMES.size() >= PROBE_FRAMES) {
      probing = false;
      long[] sorted = FRAMES.stream().mapToLong(Long::longValue).sorted().toArray();
      double avg = java.util.Arrays.stream(sorted).average().orElse(0) / 1e6;
      double p95 = sorted[(int) (sorted.length * 0.95)] / 1e6;
      log(String.format(Locale.ROOT, "INFO frame time while %d synced block entities change in view: avg %.2f ms, p95 %.2f ms over %d frames (vsync off, no frame cap)",
          PerfServer.BLOCK_ENTITIES, avg, p95, sorted.length));
    }
  }

  private static void finish(String result) {

    if (stopIn >= 0) {
      return;
    }
    log("RESULT " + result);
    stopIn = 40;
  }

  private static void log(String message) {

    AthenaeumTestMod.LOGGER.info("[perf/client] {}", message);
  }

  private PerfClient() {
  }
}
