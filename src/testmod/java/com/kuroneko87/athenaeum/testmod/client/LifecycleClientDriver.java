package com.kuroneko87.athenaeum.testmod.client;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.EchoRecipe;
import com.kuroneko87.athenaeum.testmod.lifecycle.LifecycleChecks;
import com.kuroneko87.athenaeum.testmod.lifecycle.LifecyclePacks;
import com.kuroneko87.athenaeum.testmod.lifecycle.LifecycleScenario;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Client half of the recipe-lifecycle suite (docs/RECIPE_LIFECYCLE_TESTS.md). With
 * {@code -Dathenaeum.lifecycle.client=true} it creates a fresh flat test world from the title screen and, each
 * time JEI's runtime becomes available, verifies on the <em>client</em>:
 * <ul>
 *   <li>the synced recipe set passes {@link LifecycleChecks} (same rules as the server GameTests), and</li>
 *   <li>JEI shows exactly the echo recipes the client has (visibility).</li>
 * </ul>
 * Phases: initial state, after a reload with the extra data pack, after a reload without it (must equal the
 * initial state). The report goes to {@code <run dir>/athenaeum-lifecycle/client-<scenario>.txt}; with
 * {@code -Dathenaeum.lifecycle.exitWhenDone=true} the client then closes itself.
 * <p>
 * Without the property it only logs one JEI/lifecycle check per JEI start (useful during normal dev runs).
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LifecycleClientDriver {

  public static final String WORLD = "athenaeum_lifecycle";
  private static final boolean ENABLED = Boolean.getBoolean("athenaeum.lifecycle.client");
  private static final boolean EXIT_WHEN_DONE = Boolean.getBoolean("athenaeum.lifecycle.exitWhenDone");
  private static final int PHASE_TIMEOUT_TICKS = 20 * 120;

  private enum Phase { IDLE, INITIAL, RELOAD_WITH_EXTRA, RELOAD_WITHOUT_EXTRA, SYNC_FULL, SYNC_DELTA, SYNC_LARGE, DONE }

  private static Phase phase = Phase.IDLE;
  private static int ticksInPhase;
  private static int exitCountdown = -1;
  private static CompletableFuture<Void> reload;
  private static SortedMap<String, String> initialFingerprint;
  private static List<String> lastProblems = List.of();
  private static final List<String> report = new ArrayList<>();
  private static boolean failed;

  @SubscribeEvent
  public static void onScreenInit(ScreenEvent.Init.Post event) {

    if (!ENABLED || phase != Phase.IDLE || !(event.getScreen() instanceof TitleScreen)) {
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    phase = Phase.INITIAL;
    ticksInPhase = 0;
    line("scenario declared=" + LifecycleScenario.declared() + " installed=" + LifecycleScenario.installed());
    deleteWorld(FMLPaths.GAMEDIR.get().resolve("saves").resolve(WORLD));
    LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
        new GameRules(), WorldDataConfiguration.DEFAULT);
    mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(0L, false, false),
        registryAccess -> registryAccess.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions());
  }

  /**
   * Called by the JEI plugin every time JEI's runtime becomes available (world join, after each reload).
   *
   * @param jeiVisibleEchoIds ids of the echo recipes JEI shows (not hidden)
   */
  public static void onJeiRuntime(Supplier<Set<ResourceLocation>> jeiVisibleEchoIds) {

    Minecraft mc = Minecraft.getInstance();

    if (mc.level == null || mc.getConnection() == null) {
      return;
    }
    IntegratedServer server = mc.getSingleplayerServer();
    boolean extra = server != null && LifecyclePacks.isExtraPackEnabled(server);
    List<String> problems = check(mc, jeiVisibleEchoIds.get(), extra);

    if (!ENABLED) {
      AthenaeumTestMod.LOGGER.info("[lifecycle/client] JEI started: {}", problems.isEmpty() ? "recipe lifecycle checks pass"
          : problems.size() + " problem(s): " + problems);
      return;
    }

    switch (phase) {
      case INITIAL -> {
        if (pass("initial state", problems)) {
          initialFingerprint = LifecycleChecks.fingerprint(clientRecipes(mc));
          startReload(server, true, Phase.RELOAD_WITH_EXTRA);
        }
      }
      case RELOAD_WITH_EXTRA -> {
        if (reloadFinished() && extra && pass("after reload WITH extra pack", problems)) {
          startReload(server, false, Phase.RELOAD_WITHOUT_EXTRA);
        }
      }
      case RELOAD_WITHOUT_EXTRA -> {
        if (reloadFinished() && !extra && pass("after reload WITHOUT extra pack", problems)) {
          SortedMap<String, String> now = LifecycleChecks.fingerprint(clientRecipes(mc));

          if (!now.equals(initialFingerprint)) {
            fail("state after the reload round trip differs from the initial state (" + initialFingerprint.size() + " vs " + now.size() + " entries)");
            finish();
          } else {
            startSyncCheck(mc, server);
          }
        }
      }
      default -> {
      }
    }
  }

  @SubscribeEvent
  public static void onClientTick(TickEvent.ClientTickEvent event) {

    if (!ENABLED || event.phase != TickEvent.Phase.END) {
      return;
    }
    if (exitCountdown > 0 && --exitCountdown == 0) {
      Minecraft.getInstance().stop();
      return;
    }
    if (phase == Phase.IDLE || phase == Phase.DONE) {
      return;
    }
    if (phase == Phase.SYNC_FULL || phase == Phase.SYNC_DELTA || phase == Phase.SYNC_LARGE) {
      tickSyncCheck(Minecraft.getInstance());
    }
    if (phase == Phase.DONE) {
      return;
    }
    if (++ticksInPhase > PHASE_TIMEOUT_TICKS) {
      fail("timeout in phase " + phase + " (JEI did not start, or the client never reached the expected state); last problems: " + lastProblems);
      finish();
    }
  }

  // ------------------------------------------------------------------ A2.1 block-entity sync (full + delta)

  private static net.minecraft.core.BlockPos syncPos;

  /**
   * Places the synced test block on the integrated server and sets values that reach the client with the block's
   * full update; {@link #tickSyncCheck} then changes values that can only arrive through Athenaeum's delta packets.
   */
  private static void startSyncCheck(Minecraft mc, IntegratedServer server) {

    if (server == null || mc.player == null) {
      fail("block-entity sync check needs a singleplayer world");
      finish();
      return;
    }
    syncPos = mc.player.blockPosition().above(1).east(2);
    phase = Phase.SYNC_FULL;
    ticksInPhase = 0;
    lastProblems = List.of();
    net.minecraft.core.BlockPos pos = syncPos;
    server.execute(() -> {
      net.minecraft.server.level.ServerLevel level = server.overworld();
      level.setBlock(pos, AthenaeumTestMod.SYNCED_TEST_BLOCK.get().defaultBlockState(), 3);

      if (level.getBlockEntity(pos) instanceof com.kuroneko87.athenaeum.testmod.sync.SyncedTestBlockEntity be) {
        be.count.set(101);
        be.label.set("full");
        be.items.handler().setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 8));
      }
    });
  }

  // A2.2: a 1000-item stack must reach the client exactly (vanilla item encoding stores the count as a byte)
  private static net.minecraft.core.BlockPos largePos;

  private static void startLargeSyncCheck(Minecraft mc) {

    largePos = syncPos.east(2);
    phase = Phase.SYNC_LARGE;
    ticksInPhase = 0;
    IntegratedServer server = mc.getSingleplayerServer();
    net.minecraft.core.BlockPos pos = largePos;
    server.execute(() -> {
      net.minecraft.server.level.ServerLevel level = server.overworld();
      level.setBlock(pos, AthenaeumTestMod.CAPABILITY_TEST_BLOCK.get().defaultBlockState(), 3);

      if (level.getBlockEntity(pos) instanceof com.kuroneko87.athenaeum.testmod.inventory.CapabilityTestBlockEntity be) {
        be.bin.setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, 1000));
      }
    });
  }

  private static void tickLargeSyncCheck(Minecraft mc) {

    if (mc.level != null && mc.level.getBlockEntity(largePos) instanceof com.kuroneko87.athenaeum.testmod.inventory.CapabilityTestBlockEntity be
        && be.bin.getStackInSlot(0).getCount() == 1000) {
      line("PASS block-entity sync: large stack (1000) reached the client exactly");
      finish();
    } else {
      lastProblems = List.of("large stack not on the client yet at " + largePos);
    }
  }

  private static void tickSyncCheck(Minecraft mc) {

    if (phase == Phase.SYNC_LARGE) {
      tickLargeSyncCheck(mc);
      return;
    }

    if (mc.level == null || !(mc.level.getBlockEntity(syncPos) instanceof com.kuroneko87.athenaeum.testmod.sync.SyncedTestBlockEntity be)) {
      lastProblems = List.of("client has no synced test block entity at " + syncPos + " yet");
      return;
    }

    if (phase == Phase.SYNC_FULL) {
      if (be.count.get() == 101 && be.label.get().equals("full") && be.items.handler().getStackInSlot(0).is(net.minecraft.world.item.Items.OAK_LOG)) {
        line("PASS block-entity sync: placement state reached the client");
        be.received.clear();
        phase = Phase.SYNC_DELTA;
        ticksInPhase = 0;
        IntegratedServer server = mc.getSingleplayerServer();
        net.minecraft.core.BlockPos pos = syncPos;
        server.execute(() -> {
          if (server.overworld().getBlockEntity(pos) instanceof com.kuroneko87.athenaeum.testmod.sync.SyncedTestBlockEntity serverBe) {
            // setChanged() sends no block update, so these values can only arrive as Athenaeum delta packets
            serverBe.count.set(202);
            serverBe.items.handler().setStackInSlot(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 3));
            serverBe.tank.tank().setFluid(new net.minecraftforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 500));
          }
        });
      } else {
        lastProblems = List.of("client values not yet equal to the placement state: count=" + be.count.get() + " label=" + be.label.get());
      }
      return;
    }

    if (be.count.get() == 202 && be.items.handler().getStackInSlot(1).is(net.minecraft.world.item.Items.GOLD_INGOT)
        && be.tank.tank().getFluidAmount() == 500 && be.received.containsAll(List.of("count", "items", "tank"))) {
      line("PASS block-entity sync: delta packets applied on the client (count, items, tank)");
      startLargeSyncCheck(mc);
    } else {
      lastProblems = List.of("delta not applied yet: count=" + be.count.get() + " received=" + be.received);
    }
  }

  private static List<String> check(Minecraft mc, Set<ResourceLocation> jeiVisible, boolean extra) {

    LifecycleScenario installed = LifecycleScenario.installed();
    Collection<Recipe<?>> recipes = clientRecipes(mc);
    List<String> problems = new ArrayList<>(LifecycleChecks.check(recipes, mc.level.registryAccess(),
        installed.craftTweaker, installed.kubeJs, extra));
    Set<ResourceLocation> clientEchoes = recipes.stream().filter(r -> r instanceof EchoRecipe)
        .map(Recipe::getId).collect(Collectors.toCollection(TreeSet::new));

    if (!clientEchoes.equals(jeiVisible)) {
      Set<ResourceLocation> missing = new TreeSet<>(clientEchoes);
      missing.removeAll(jeiVisible);
      Set<ResourceLocation> unexpected = new TreeSet<>(jeiVisible);
      unexpected.removeAll(clientEchoes);
      problems.add("JEI visibility mismatch: not shown in JEI " + missing + ", shown but not in client recipes " + unexpected);
    }
    return problems;
  }

  private static boolean pass(String what, List<String> problems) {

    if (problems.isEmpty()) {
      line("PASS " + what);
      return true;
    }
    // JEI may restart more than once per reload; keep waiting until the state is right or the phase times out.
    lastProblems = problems;
    return false;
  }

  private static void startReload(IntegratedServer server, boolean withExtra, Phase next) {

    if (server == null) {
      fail("no integrated server (the client lifecycle check needs a singleplayer world)");
      finish();
      return;
    }
    reload = null;
    phase = next;
    ticksInPhase = 0;
    lastProblems = List.of();
    server.execute(() -> reload = LifecyclePacks.reloadWithExtraPack(server, withExtra));
  }

  private static boolean reloadFinished() {

    if (reload == null || !reload.isDone()) {
      return false;
    }
    if (reload.isCompletedExceptionally()) {
      fail("data reload failed: " + reload.handle((v, t) -> String.valueOf(t)).join());
      finish();
      return false;
    }
    return true;
  }

  private static Collection<Recipe<?>> clientRecipes(Minecraft mc) {

    return mc.getConnection().getRecipeManager().getRecipes();
  }

  private static void fail(String message) {

    failed = true;
    line("FAIL " + message);
  }

  private static void line(String text) {

    report.add(text);
    AthenaeumTestMod.LOGGER.info("[lifecycle/client] {}", text);
  }

  private static void finish() {

    if (phase == Phase.DONE) {
      return;
    }
    phase = Phase.DONE;
    String result = failed ? "RESULT FAIL" : "RESULT PASS";
    line(result);
    lastProblems.forEach(p -> report.add("  problem: " + p));
    LifecycleScenario installed = LifecycleScenario.installed();
    Path out = FMLPaths.GAMEDIR.get().resolve("athenaeum-lifecycle").resolve("client-" + installed.name().toLowerCase(Locale.ROOT) + ".txt");

    try {
      Files.createDirectories(out.getParent());
      Files.write(out, report);
    } catch (IOException e) {
      AthenaeumTestMod.LOGGER.error("[lifecycle/client] could not write {}", out, e);
    }
    AthenaeumTestMod.LOGGER.info("[lifecycle/client] report written to {}", out);

    if (EXIT_WHEN_DONE) {
      exitCountdown = 40;
    }
  }

  private static void deleteWorld(Path dir) {

    if (!Files.isDirectory(dir)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(dir)) {
      for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(p);
      }
    } catch (IOException e) {
      AthenaeumTestMod.LOGGER.warn("[lifecycle/client] could not delete old test world {}", dir, e);
    }
  }

  private LifecycleClientDriver() {
  }
}
