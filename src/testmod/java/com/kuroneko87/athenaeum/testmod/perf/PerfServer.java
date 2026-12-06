/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.perf;

import com.kuroneko87.athenaeum.api.recipe.RecipeLookup;
import com.kuroneko87.athenaeum.internal.blockentity.SyncTracker;
import com.kuroneko87.athenaeum.internal.recipe.RecipePostProcessingListener;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.inherit.TierRecipe;
import com.kuroneko87.athenaeum.testmod.sync.SyncedTestBlockEntity;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Server half of the A6.4 performance measurement (D-A51): a dedicated server started with
 * {@code -Dathenaeum.perf.server=true} ({@code -Pathenaeum.perf=server}) with one connected client ({@link PerfClient}).
 * The client starts the run with {@code /athenaeum_perf run}; the server then measures, in this order:
 * <ol>
 *   <li><b>baseline:</b> server tick time with no synced block entities;</li>
 *   <li><b>initial sync:</b> {@value #BLOCK_ENTITIES} synced test block entities placed in view of the player; the size of
 *       their full update tags (what a joining or approaching client receives for them);</li>
 *   <li><b>idle:</b> tick time and delta traffic while nothing changes (expected: no traffic);</li>
 *   <li><b>changing:</b> every block entity changes one value once a second (staggered: {@value #BLOCK_ENTITIES}/20 per
 *       tick); tick time and delta traffic, as sent and as the client received it;</li>
 *   <li><b>recipes:</b> a generated datapack with {@value #RECIPES} source recipes (mixed item, tag and NBT ingredients),
 *       {@value #INHERITED_SOURCES} of them inherited along the a → b → c rules, written and loaded once (cold, untimed
 *       for the run) when the server starts: warm {@code /reload}-equivalent reload time, Athenaeum's post-processing
 *       (inheritance) time, {@link RecipeLookup} index construction and steady-state lookups.</li>
 * </ol>
 * Every timed phase has a warm-up and {@value #WINDOWS} repeated windows. The report goes to
 * {@code athenaeum-perf/report.txt} in the server folder as {@code key=value} lines; progress and marks are announced to
 * the client as system messages {@code [perf] ...}. Inactive without the property.
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID)
public final class PerfServer {

  public static final boolean ENABLED = Boolean.getBoolean("athenaeum.perf.server");
  public static final int BLOCK_ENTITIES = 500;
  public static final int RECIPES = 10_000;
  public static final int INHERITED_SOURCES = 5_000;
  static final int WINDOWS = 3;
  private static final int WARMUP_TICKS = 100;
  private static final int WINDOW_TICKS = 200;
  private static final int CHANGE_PERIOD = 20;
  private static final int FLOOR = -61;
  private static final BlockPos GRID_ORIGIN = new BlockPos(4, FLOOR + 1, 4); // 25 x 20 blocks, every other column
  private static final BlockPos STAND = new BlockPos(16, FLOOR + 1, -6);
  private static final String PACK = "athenaeum_perf";
  private static final int LOOKUPS = 10_000;
  private static final int LOOKUP_ROUNDS = 5;
  private static final int RELOADS = 3;

  private enum Stage { WAITING, BASELINE, PLACE, IDLE, CHANGING, RECIPES, DONE }

  private static Stage stage = Stage.WAITING;
  private static int stageTick;
  private static long tickStart;
  private static final List<Long> TICK_NANOS = new ArrayList<>();
  private static boolean recording;
  private static final List<BlockPos> PLACED = new ArrayList<>();
  private static long packetsAtStart;
  private static long bytesAtStart;
  private static final Map<String, String> REPORT = new LinkedHashMap<>();
  private static final Map<String, List<Double>> SERIES = new LinkedHashMap<>();
  private static final Set<String> CLIENT_WINDOWS = new LinkedHashSet<>();
  private static int window;
  private static int reloadsDone;
  private static long reloadStart;
  private static boolean reloadPending;

  /**
   * Writes the recipe workload and loads it once, untimed for the run, before any client can join. The first load of
   * 10,000 freshly written files is dominated by cold file reads (run 20261206-013121: 53.9 s, then 1.7 s and 1.6 s for
   * the same pack); it blocks the server thread, as {@code /reload} does, long enough to time a client out. Its duration
   * is reported as {@code reload.coldMs}, informational.
   */
  @SubscribeEvent
  public static void onServerStarted(net.minecraftforge.event.server.ServerStartedEvent event) {

    if (!ENABLED) {
      return;
    }
    MinecraftServer server = event.getServer();
    writePack(server);
    server.getPackRepository().reload();
    List<String> selected = new ArrayList<>(server.getPackRepository().getSelectedIds());
    if (!selected.contains("file/" + PACK)) {
      selected.add("file/" + PACK);
    }
    long start = System.nanoTime();
    server.reloadResources(selected).join(); // no players yet; blocks the server thread while it loads
    REPORT.put("reload.coldMs", fmt((System.nanoTime() - start) / 1e6) + " [informational: first load of freshly written files]");
    REPORT.put("inheritance.coldMs", fmt(RecipePostProcessingListener.lastDurationNanos() / 1e6) + " [informational]");
    log(String.format(Locale.ROOT, "cold load of the recipe workload: %.0f ms (post-processing %.0f ms)", (System.nanoTime() - start) / 1e6,
        RecipePostProcessingListener.lastDurationNanos() / 1e6));
  }

  @SubscribeEvent
  public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {

    if (!ENABLED || !(event.getEntity() instanceof ServerPlayer player)) {
      return;
    }
    ServerLevel level = player.serverLevel();
    for (int x = GRID_ORIGIN.getX() - 2; x <= GRID_ORIGIN.getX() + 52; x++) {
      for (int z = STAND.getZ() - 2; z <= GRID_ORIGIN.getZ() + 22; z++) {
        level.setBlockAndUpdate(new BlockPos(x, FLOOR + 1, z), Blocks.AIR.defaultBlockState());
      }
    }
    player.connection.teleport(STAND.getX() + 0.5, STAND.getY(), STAND.getZ() + 0.5, 0, 30); // facing the grid (south)
    log("perf arena ready for " + player.getScoreboardName());
  }

  @SubscribeEvent
  public static void onCommands(RegisterCommandsEvent event) {

    if (!ENABLED) {
      return;
    }
    event.getDispatcher().register(Commands.literal("athenaeum_perf")
        .then(Commands.literal("run").executes(context -> {
          if (stage == Stage.WAITING) {
            start(context.getSource().getServer());
          }
          return 1;
        }))
        .then(Commands.literal("client").then(Commands.argument("window", StringArgumentType.word())
            .then(Commands.argument("packets", LongArgumentType.longArg(0)).then(Commands.argument("bytes", LongArgumentType.longArg(0))
                .executes(context -> {
                  // the client's own count of delta packets and bytes received in one window
                  String w = StringArgumentType.getString(context, "window");
                  CLIENT_WINDOWS.add(w);
                  add("sync.changing.client.packetsPerSec", LongArgumentType.getLong(context, "packets") * 20.0 / WINDOW_TICKS);
                  add("sync.changing.client.bytesPerSec", LongArgumentType.getLong(context, "bytes") * 20.0 / WINDOW_TICKS);
                  return 1;
                }))))));
  }

  private static void start(MinecraftServer server) {

    Runtime rt = Runtime.getRuntime();
    REPORT.put("env.os", System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch"));
    REPORT.put("env.java", System.getProperty("java.vm.name") + " " + System.getProperty("java.runtime.version"));
    REPORT.put("env.cpus", String.valueOf(rt.availableProcessors()));
    REPORT.put("env.maxHeapMb", String.valueOf(rt.maxMemory() / (1024 * 1024)));
    REPORT.put("env.viewDistance", String.valueOf(server.getPlayerList().getViewDistance()));
    REPORT.put("env.players", String.valueOf(server.getPlayerCount()));
    REPORT.put("workload.blockEntities", String.valueOf(BLOCK_ENTITIES));
    REPORT.put("workload.changePeriodTicks", String.valueOf(CHANGE_PERIOD));
    REPORT.put("workload.recipeSources", String.valueOf(RECIPES));
    REPORT.put("workload.inheritedSources", String.valueOf(INHERITED_SOURCES));
    REPORT.put("workload.windows", WINDOWS + " x " + WINDOW_TICKS + " ticks after " + WARMUP_TICKS + " warm-up ticks");
    log("run started");
    enter(server, Stage.BASELINE);
  }

  // ------------------------------------------------------------------ tick-time measurement

  @SubscribeEvent
  public static void onServerTick(TickEvent.ServerTickEvent event) {

    if (!ENABLED) {
      return;
    }
    if (event.phase == TickEvent.Phase.START) {
      tickStart = System.nanoTime();
      return;
    }
    if (recording) {
      TICK_NANOS.add(System.nanoTime() - tickStart);
    }
    if (stage == Stage.WAITING || stage == Stage.DONE) {
      return;
    }
    try {
      step(event.getServer());
    } catch (RuntimeException e) {
      log("ERROR " + e);
      AthenaeumTestMod.LOGGER.error("[perf] run failed", e);
      finish(event.getServer(), false);
    }
  }

  private static void step(MinecraftServer server) {

    stageTick++;
    switch (stage) {
      case BASELINE, IDLE, CHANGING -> {
        if (stage == Stage.CHANGING) {
          change(server);
        }
        windows(server, stage.name().toLowerCase(Locale.ROOT));
      }
      case PLACE -> {
        place(server);
        enter(server, Stage.IDLE);
      }
      case RECIPES -> recipes(server);
      default -> {
      }
    }
  }

  /** Warm-up, then {@link #WINDOWS} windows: tick times and delta traffic per window. */
  private static void windows(MinecraftServer server, String phase) {

    int t = stageTick - WARMUP_TICKS;

    if (t < 0) {
      return;
    }
    if (t % WINDOW_TICKS == 0) {
      if (t > 0) {
        closeWindow(server, phase);
      }
      if (window == WINDOWS) {
        enter(server, switch (stage) {
          case BASELINE -> Stage.PLACE;
          case IDLE -> Stage.CHANGING;
          default -> Stage.RECIPES;
        });
        return;
      }
      TICK_NANOS.clear();
      recording = true;
      packetsAtStart = SyncTracker.packetsSent();
      bytesAtStart = SyncTracker.bytesSent();
      announce(server, "mark " + phase + "_" + window + "_start");
    }
  }

  private static void closeWindow(MinecraftServer server, String phase) {

    recording = false;
    long[] sorted = TICK_NANOS.stream().mapToLong(Long::longValue).sorted().toArray();
    double avg = Arrays.stream(sorted).average().orElse(0) / 1e6;
    add("tick." + phase + ".avgMs", avg);
    add("tick." + phase + ".p95Ms", sorted.length == 0 ? 0 : sorted[(int) (sorted.length * 0.95)] / 1e6);
    add("tick." + phase + ".maxMs", sorted.length == 0 ? 0 : sorted[sorted.length - 1] / 1e6);
    add("tick." + phase + ".over50ms", Arrays.stream(sorted).filter(n -> n > 50_000_000L).count());
    add("tick." + phase + ".tps", Math.min(20.0, 1000.0 / Math.max(avg, 1e-6))); // 20 while the average tick fits in 50 ms
    if (!phase.equals("baseline")) {
      add("sync." + phase + ".packetsPerSec", (SyncTracker.packetsSent() - packetsAtStart) * 20.0 / WINDOW_TICKS);
      add("sync." + phase + ".bytesPerSec", (SyncTracker.bytesSent() - bytesAtStart) * 20.0 / WINDOW_TICKS);
    }
    announce(server, "mark " + phase + "_" + window + "_end");
    window++;
  }

  private static void enter(MinecraftServer server, Stage next) {

    stage = next;
    stageTick = 0;
    window = 0;
    recording = false;
    log("stage " + next);
    announce(server, "stage " + next.name().toLowerCase(Locale.ROOT));
  }

  // ------------------------------------------------------------------ synced block entities

  private static void place(MinecraftServer server) {

    ServerLevel level = server.overworld();
    long updateTagBytes = 0;

    for (int i = 0; i < BLOCK_ENTITIES; i++) {
      BlockPos pos = GRID_ORIGIN.offset((i % 25) * 2, 0, i / 25);
      level.setBlockAndUpdate(pos, AthenaeumTestMod.SYNCED_TEST_BLOCK.get().defaultBlockState());
      PLACED.add(pos);
    }
    for (BlockPos pos : PLACED) {
      if (level.getBlockEntity(pos) instanceof SyncedTestBlockEntity be) {
        updateTagBytes += nbtSize(be.getUpdateTag());
      }
    }
    REPORT.put("sync.initial.blockEntitiesTracked", String.valueOf(SyncTracker.trackedCount(level)));
    REPORT.put("sync.initial.updateTagBytes", String.valueOf(updateTagBytes));
    REPORT.put("sync.initial.updateTagBytesPerBlockEntity", fmt((double) updateTagBytes / BLOCK_ENTITIES));
    log("placed " + PLACED.size() + " synced block entities; update tags " + updateTagBytes + " bytes");
  }

  /** Each block entity changes {@code count} once per {@link #CHANGE_PERIOD} ticks, a twentieth of them per tick. */
  private static void change(MinecraftServer server) {

    ServerLevel level = server.overworld();

    for (int i = stageTick % CHANGE_PERIOD; i < PLACED.size(); i += CHANGE_PERIOD) {
      if (level.getBlockEntity(PLACED.get(i)) instanceof SyncedTestBlockEntity be) {
        be.count.add(1);
      }
    }
  }

  private static long nbtSize(CompoundTag tag) {

    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (DataOutputStream data = new DataOutputStream(out)) {
      NbtIo.write(tag, data);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    return out.size();
  }

  // ------------------------------------------------------------------ recipes, inheritance, lookup, reload

  private static final RecipeLookup<Container, TierRecipe> LOOKUP =
      RecipeLookup.of(() -> AthenaeumTestMod.TIER_TYPES.get("tier_a").get(), TierRecipe::input);
  private static final String[] TAGS = {"minecraft:logs", "minecraft:planks", "minecraft:wool", "minecraft:saplings", "minecraft:leaves",
      "minecraft:sand", "minecraft:coals", "minecraft:fishes", "minecraft:flowers", "minecraft:stone_bricks"};

  private static void recipes(MinecraftServer server) {

    if (reloadPending) {
      return;
    }
    if (reloadsDone == RELOADS) {
      summarizeRecipes();
      finish(server, true);
      return;
    }
    // next reload: rescan packs, select the generated one, reload everything (as /reload does)
    server.getPackRepository().reload();
    List<String> selected = new ArrayList<>(server.getPackRepository().getSelectedIds());
    if (!selected.contains("file/" + PACK)) {
      selected.add("file/" + PACK);
    }
    reloadPending = true;
    reloadStart = System.nanoTime();
    server.reloadResources(selected).whenComplete((ok, error) -> server.execute(() -> afterReload(server, error)));
  }

  private static void afterReload(MinecraftServer server, Throwable error) {

    long reloadNanos = System.nanoTime() - reloadStart;
    reloadPending = false;
    reloadStart = 0;
    reloadsDone++;

    if (error != null) {
      log("ERROR reload failed: " + error);
      finish(server, false);
      return;
    }
    add("reload.ms", reloadNanos / 1e6);
    add("inheritance.ms", RecipePostProcessingListener.lastDurationNanos() / 1e6);
    REPORT.put("inheritance.added", String.valueOf(RecipePostProcessingListener.lastAdded()));
    int sources = server.getRecipeManager().getAllRecipesFor(AthenaeumTestMod.TIER_TYPES.get("tier_a").get()).size();
    REPORT.put("recipes.tierA", String.valueOf(sources));
    REPORT.put("recipes.tierB", String.valueOf(server.getRecipeManager().getAllRecipesFor(AthenaeumTestMod.TIER_TYPES.get("tier_b").get()).size()));
    REPORT.put("recipes.tierC", String.valueOf(server.getRecipeManager().getAllRecipesFor(AthenaeumTestMod.TIER_TYPES.get("tier_c").get()).size()));
    REPORT.put("recipes.total", String.valueOf(server.getRecipeManager().getRecipes().size()));
    lookups(server);
    log(String.format(Locale.ROOT, "reload %d: %.0f ms, post-processing %.0f ms, %d tier_a recipes", reloadsDone, reloadNanos / 1e6,
        RecipePostProcessingListener.lastDurationNanos() / 1e6, sources));
  }

  /** Index construction (first lookup after the reload), then steady-state lookups over a fixed set of stacks. */
  private static void lookups(MinecraftServer server) {

    ServerLevel level = server.overworld();
    List<ItemStack> stacks = new ArrayList<>(LOOKUPS);
    List<Item> items = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValues().stream().filter(item -> item != Items.AIR).toList();

    for (int i = 0; i < LOOKUPS; i++) {
      ItemStack stack = new ItemStack(items.get((i * 7919) % items.size()));
      if (i % 10 == 0) {
        stack.getOrCreateTag().putInt("perf", 1); // the NBT ingredients' tag
      }
      stacks.add(stack);
    }
    long t0 = System.nanoTime();
    LOOKUP.find(level, stacks.get(0));
    add("lookup.indexBuildMs", (System.nanoTime() - t0) / 1e6);

    int matched = 0;
    for (int round = 0; round <= LOOKUP_ROUNDS; round++) { // round 0 is warm-up
      long start = System.nanoTime();
      int hits = 0;
      for (ItemStack stack : stacks) {
        if (LOOKUP.find(level, stack).isPresent()) {
          hits++;
        }
      }
      long nanos = System.nanoTime() - start;
      if (round > 0) {
        add("lookup.steadyNsPerLookup", (double) nanos / LOOKUPS);
        matched = hits;
      }
    }
    REPORT.put("lookup.matchedFraction", fmt((double) matched / LOOKUPS));
    // non-vanilla ingredients (here the forge:nbt ones) cannot be indexed and are checked on every lookup (D-A39)
    REPORT.put("lookup.fallbackRecipes", String.valueOf(server.getRecipeManager().getAllRecipesFor(AthenaeumTestMod.TIER_TYPES.get("tier_a").get())
        .stream().filter(recipe -> !recipe.input().isVanilla()).count()));
  }

  private static void summarizeRecipes() {

    REPORT.put("lookup.stacks", String.valueOf(LOOKUPS));
    REPORT.put("lookup.rounds", LOOKUP_ROUNDS + " per reload after 1 warm-up round");
  }

  /** {@link #RECIPES} tier_a recipes; ingredient kinds: 70 % item, 20 % tag, 10 % NBT; {@link #INHERITED_SOURCES} inheritable. */
  private static void writePack(MinecraftServer server) {

    Path pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK);
    Path dir = pack.resolve("data/athenaeum_perf/recipes/tier_a");
    List<Item> items = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValues().stream().filter(item -> item != Items.AIR).toList();
    try {
      Files.createDirectories(dir);
      Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":15,\"description\":\"Athenaeum A6.4 performance workload\"}}",
          StandardCharsets.UTF_8);
      for (int i = 0; i < RECIPES; i++) {
        String input;
        if (i % 10 < 7) {
          input = "{\"item\":\"" + net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(items.get((i * 31) % items.size())) + "\"}";
        } else if (i % 10 < 9) {
          input = "{\"tag\":\"" + TAGS[i % TAGS.length] + "\"}";
        } else {
          input = "{\"type\":\"forge:nbt\",\"item\":\"" + net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(items.get((i * 17) % items.size())) + "\",\"nbt\":\"{perf:1}\"}";
        }
        boolean inherit = i < INHERITED_SOURCES;
        Files.writeString(dir.resolve(String.format(Locale.ROOT, "r%05d.json", i)),
            "{\"type\":\"athenaeum_testmod:tier_a\",\"input\":" + input + ",\"result\":{\"item\":\"minecraft:paper\"},\"time\":" + (10 + i % 90)
                + ",\"inherit\":" + inherit + "}", StandardCharsets.UTF_8);
      }
    } catch (IOException e) {
      throw new IllegalStateException("could not write the perf datapack", e);
    }
    log("wrote " + RECIPES + " recipes to " + pack);
  }

  // ------------------------------------------------------------------ report

  private static void add(String key, double value) {

    SERIES.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
  }

  private static void finish(MinecraftServer server, boolean ok) {

    stage = Stage.DONE;
    recording = false;
    for (Map.Entry<String, List<Double>> e : SERIES.entrySet()) {
      double[] v = e.getValue().stream().mapToDouble(Double::doubleValue).sorted().toArray();
      REPORT.put(e.getKey(), fmt(v[v.length / 2])); // median of the repeated windows
      REPORT.put(e.getKey() + ".range", fmt(v[0]) + ".." + fmt(v[v.length - 1]) + " (n=" + v.length + ")");
    }
    REPORT.put("result", ok ? "complete" : "aborted");
    StringBuilder text = new StringBuilder("# Athenaeum A6.4 performance report (D-A51); medians of repeated windows, range in .range\n");
    REPORT.forEach((k, v) -> text.append(k).append('=').append(v).append('\n'));
    try {
      Path dir = server.getServerDirectory().toPath().resolve("athenaeum-perf");
      Files.createDirectories(dir);
      Files.writeString(dir.resolve("report.txt"), text.toString(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      log("ERROR could not write the report: " + e);
    }
    log("DONE " + (ok ? "complete" : "aborted"));
    announce(server, "done " + (ok ? "complete" : "aborted"));
  }

  private static String fmt(double value) {

    return String.format(Locale.ROOT, "%.3f", value);
  }

  private static void announce(MinecraftServer server, String message) {

    server.getPlayerList().broadcastSystemMessage(Component.literal("[perf] " + message), false);
  }

  private static void log(String message) {

    AthenaeumTestMod.LOGGER.info("[perf/server] {}", message);
  }

  private PerfServer() {
  }
}
