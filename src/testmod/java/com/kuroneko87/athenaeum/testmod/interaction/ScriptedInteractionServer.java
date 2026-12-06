/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server half of the scripted interaction check (A3.4, D-A30): a dedicated server started with
 * {@code -Dathenaeum.scripted.server=true}. On login it builds a small arena in the air and places the player; the
 * scripted client then asks for each case with {@code /athenaeum_scripted prepare <case>}, performs the real input and
 * asks {@code /athenaeum_scripted check <case>}. Verdicts are logged as {@code [scripted/server] CHECK <case> PASS|FAIL},
 * which the verification script evaluates. Inactive (no command, no arena) without the property.
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID)
public final class ScriptedInteractionServer {

  public static final boolean ENABLED = Boolean.getBoolean("athenaeum.scripted.server");
  /**
   * A6.5 (D-A52): the claim mod of a claim scenario ({@code ftbchunks}, {@code openpac}), set by
   * {@code -Pathenaeum.claims}; empty otherwise. The scenario replaces the A3/A4 flow.
   */
  public static final String CLAIMS = System.getProperty("athenaeum.scripted.claims", "");
  /** Claim scenario shelves (y = FLOOR + 1), one per chunk: in the observer's claim, in the actor's claim, unclaimed. */
  public static final String[] CLAIM_CASES = {"other", "own", "free"};
  public static final BlockPos[] CLAIM_SHELVES = {new BlockPos(40, -60, 8), new BlockPos(56, -60, 8), new BlockPos(72, -60, 8)};

  /** Shared with the client driver: the arena is at fixed coordinates. */
  /**
   * The arena floor: the flat world's grass layer. Run 20261205-015953 built it at y 200 in the empty sky, where the
   * client showed it unlit (black floor, unreadable screenshots); at the surface it gets normal light.
   */
  public static final int FLOOR = -61;
  public static final BlockPos SLOT = new BlockPos(0, FLOOR + 1, -2);
  public static final BlockPos QUADRANTS = new BlockPos(2, FLOOR + 1, -2);
  public static final BlockPos STAND = new BlockPos(0, FLOOR + 1, 0);
  /** A4 render arena: four display shelves around this point, fronts facing it (one per facing). */
  public static final BlockPos RENDER_CENTRE = new BlockPos(9, FLOOR + 1, 0);
  public static final Direction[] RENDER_FACINGS = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};

  public static BlockPos shelf(Direction facing) {

    return RENDER_CENTRE.relative(facing.getOpposite(), 2); // a shelf facing F sits 2 blocks against F from the centre
  }

  /** A6.3 (D-A54): the acting client's and the observer client's usernames (build.gradle sets them). */
  public static final String ACTOR = "ScriptedA3";
  public static final String OBSERVER = "ScriptedObs";
  /** Where the observer stands: inside the arena, beside the actor's line of sight to the slot block. */
  public static final BlockPos OBSERVER_STAND = new BlockPos(3, FLOOR + 1, 1);
  /** Far outside the tracking range (server view distance 4): the arena's chunks unload on the observer's client. */
  public static final BlockPos AWAY = new BlockPos(320, FLOOR + 1, 0);
  /**
   * The synced device the observer watches (a display shelf facing south, slot 3 = zone x1y1). The slot test block
   * cannot serve: it deliberately syncs nothing (V10 checks that its client copy never changes); run 20261205-235618.
   */
  public static final BlockPos OBSERVED_SHELF = new BlockPos(-2, FLOOR + 1, -2);
  public static final int OBSERVED_SLOT = 3;
  /** Late-join state: apples on the observed shelf when the observer is asked to join. */
  public static final int LATE_JOIN_COUNT = 7;
  private static final java.util.Map<String, java.util.Set<String>> BARRIERS = new java.util.HashMap<>();

  public static final String[] CASES = {"use_insert", "use_extract", "scroll_down", "scroll_up", "scroll_not_sneaking", "block_item"};

  @SubscribeEvent
  public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {

    if (!ENABLED || !(event.getEntity() instanceof ServerPlayer player)) {
      return;
    }
    ServerLevel level = player.serverLevel();

    if (OBSERVER.equals(player.getGameProfile().getName())) {
      // A6.3: the observer joins a running arena; rebuilding it would hide what it should receive
      player.getInventory().clearContent();
      player.connection.teleport(OBSERVER_STAND.getX() + 0.5, OBSERVER_STAND.getY(), OBSERVER_STAND.getZ() + 0.5, 180, 0);
      log("observer joined: " + player.getScoreboardName());
      return;
    }
    BARRIERS.clear();

    for (int x = -2; x <= 4; x++) {
      for (int z = -4; z <= 2; z++) {
        level.setBlockAndUpdate(new BlockPos(x, FLOOR, z), Blocks.STONE.defaultBlockState());
        for (int y = FLOOR + 1; y <= FLOOR + 3; y++) {
          level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
        }
      }
    }
    level.setBlockAndUpdate(SLOT, AthenaeumTestMod.SLOT_TEST_BLOCK.get().defaultBlockState()
        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
    level.setBlockAndUpdate(OBSERVED_SHELF, AthenaeumTestMod.DISPLAY_SHELF.get().defaultBlockState()
        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
    level.setBlockAndUpdate(QUADRANTS, AthenaeumTestMod.INTERACTION_TEST_BLOCK.get().defaultBlockState()
        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
    for (int x = 5; x <= 13; x++) {
      for (int z = -4; z <= 4; z++) {
        level.setBlockAndUpdate(new BlockPos(x, FLOOR, z), Blocks.STONE.defaultBlockState());
        for (int y = FLOOR + 1; y <= FLOOR + 3; y++) {
          level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
        }
      }
    }
    if (!CLAIMS.isEmpty()) {
      for (BlockPos pos : CLAIM_SHELVES) {
        for (int x = -2; x <= 2; x++) {
          for (int z = -1; z <= 4; z++) {
            level.setBlockAndUpdate(pos.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            for (int y = 0; y <= 2; y++) {
              level.setBlockAndUpdate(pos.offset(x, y, z), Blocks.AIR.defaultBlockState());
            }
          }
        }
        level.setBlockAndUpdate(pos, AthenaeumTestMod.DISPLAY_SHELF.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
      }
    }
    for (Direction facing : RENDER_FACINGS) {
      BlockPos pos = shelf(facing);
      level.setBlockAndUpdate(pos, AthenaeumTestMod.DISPLAY_SHELF.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
      if (level.getBlockEntity(pos) instanceof DisplayShelfBlockEntity shelf) {
        // flat item, block item, tool, and a stack of 5 (quantity text); the SOUTH shelf keeps slot 1 empty for the ghost
        shelf.items.setStackInSlot(0, new ItemStack(Items.STICK));
        shelf.items.setStackInSlot(1, facing == Direction.SOUTH ? ItemStack.EMPTY : new ItemStack(Items.OAK_LOG));
        shelf.items.setStackInSlot(2, new ItemStack(Items.IRON_PICKAXE));
        shelf.items.setStackInSlot(3, new ItemStack(Items.APPLE, 5));
      }
    }
    player.connection.teleport(STAND.getX() + 0.5, STAND.getY(), STAND.getZ() + 0.5, 180, 0);
    player.getInventory().clearContent();
    log("arena ready for " + player.getScoreboardName());
  }

  @SubscribeEvent
  public static void onCommands(RegisterCommandsEvent event) {

    if (!ENABLED) {
      return;
    }
    event.getDispatcher().register(Commands.literal("athenaeum_scripted")
        .then(Commands.literal("prepare").then(Commands.argument("case", StringArgumentType.word()).executes(context -> {
          prepare(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "case"));
          return 1;
        })))
        .then(Commands.literal("stage").then(Commands.argument("action", StringArgumentType.word()).executes(context -> {
          stage(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "action"));
          return 1;
        })))
        .then(Commands.literal("barrier").then(Commands.argument("id", StringArgumentType.word()).executes(context -> {
          String id = StringArgumentType.getString(context, "id");
          boolean open = barrier(context.getSource().getPlayerOrException(), id);
          context.getSource().sendSuccess(() -> Component.literal("[barrier] " + id + (open ? " open" : " waiting")), false);
          return 1;
        })))
        .then(Commands.literal("claims").then(Commands.argument("action", StringArgumentType.word()).executes(context -> {
          claims(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "action"));
          return 1;
        })))
        .then(Commands.literal("observe").then(Commands.argument("action", StringArgumentType.word()).executes(context -> {
          observe(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "action"));
          return 1;
        })))
        .then(Commands.literal("check").then(Commands.argument("case", StringArgumentType.word()).executes(context -> {
          check(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "case"));
          context.getSource().sendSuccess(() -> Component.literal("checked"), false);
          return 1;
        }))));
  }

  private static void prepare(ServerPlayer player, String name) {

    SlotTestBlockEntity be = slot(player);
    Inventory inventory = player.getInventory();
    inventory.clearContent();
    be.input.setStackInSlot(0, ItemStack.EMPTY);
    be.output.setStackInSlot(0, ItemStack.EMPTY);
    be.gate = null;
    player.serverLevel().setBlockAndUpdate(SLOT.relative(Direction.SOUTH), Blocks.AIR.defaultBlockState());

    switch (name) {
      case "use_insert" -> inventory.setItem(0, new ItemStack(Items.OAK_LOG, 20));
      case "use_extract" -> be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 16));
      case "scroll_down", "scroll_not_sneaking" -> be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 5));
      case "scroll_up" -> {
        be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 5));
        inventory.setItem(0, new ItemStack(Items.OAK_LOG, 3));
      }
      case "block_item" -> {
        be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 16));
        inventory.setItem(0, new ItemStack(Items.STONE, 4));
      }
      case "observe_start" -> { // A6.3: the state the late-joining observer must receive in full
        observedShelf(player).items.setStackInSlot(OBSERVED_SLOT, new ItemStack(Items.APPLE, LATE_JOIN_COUNT));
        inventory.setItem(0, new ItemStack(Items.APPLE, 10));
        player.connection.teleport(STAND.getX() + 0.5, STAND.getY(), STAND.getZ() + 0.5, 180, 0);
        log("OBSERVER WANTED (observed shelf: " + LATE_JOIN_COUNT + " apples)");
      }
      case "render_view" -> player.connection.teleport(RENDER_CENTRE.getX() + 0.5, RENDER_CENTRE.getY(), RENDER_CENTRE.getZ() + 0.5, 180, 0);
      case "render_hold_stick" -> inventory.setItem(0, new ItemStack(Items.STICK));
      case "render_perf" -> {
        ServerLevel level = player.serverLevel();
        for (int x = -8; x < 8; x++) {
          for (int y = 0; y < 16; y++) {
            BlockPos pos = new BlockPos(RENDER_CENTRE.getX() + x, FLOOR + 1 + y, RENDER_CENTRE.getZ() - 10);
            level.setBlockAndUpdate(pos, AthenaeumTestMod.DISPLAY_SHELF.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            if (level.getBlockEntity(pos) instanceof DisplayShelfBlockEntity shelf) {
              for (int i = 0; i < 4; i++) {
                shelf.items.setStackInSlot(i, new ItemStack(i % 2 == 0 ? Items.APPLE : Items.OAK_LOG, 1 + i));
              }
            }
          }
        }
        BlockPos stand = RENDER_CENTRE.offset(0, 0, 10); // 20 blocks in front of a 16 x 16 wall of shelves, on a block of stone
        level.setBlockAndUpdate(stand.below(), Blocks.STONE.defaultBlockState());
        player.connection.teleport(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 180, -15);
      }
      case "stage_setup" -> { // A5.2, GameStages run: gated slot, one log in hand, the stage not held
        be.gate = new net.minecraft.resources.ResourceLocation(AthenaeumTestMod.MOD_ID, "gated");
        inventory.setItem(0, new ItemStack(Items.OAK_LOG));
        run(player, "gamestage remove " + player.getGameProfile().getName() + " athenaeum_test");
        // back in front of the slot block: the A4 render scenes moved the player away (run 20261205-153137)
        player.connection.teleport(STAND.getX() + 0.5, STAND.getY(), STAND.getZ() + 0.5, 180, 0);
      }
      default -> log("unknown case " + name);
    }
    inventory.selected = 0;
    player.inventoryMenu.broadcastChanges();
    log("prepared " + name);
  }

  /** A5.2 GameStages run: grant or revoke the test stage, or switch the scripted requirement and reload. */
  private static void stage(ServerPlayer player, String action) {

    String name = player.getGameProfile().getName();

    switch (action) {
      case "grant" -> run(player, "gamestage add " + name + " athenaeum_test");
      case "revoke" -> run(player, "gamestage remove " + name + " athenaeum_test");
      case "reload_test_stage", "reload_other_stage" -> {
        com.kuroneko87.athenaeum.testmod.data.DataRegistryFixtures.scriptRequiresTestStage = action.equals("reload_test_stage");
        run(player, "reload");
      }
      default -> log("unknown stage action " + action);
    }
    // GameStages' commands return 0 on success, so the command result is no evidence: log the decision instead
    log("stage " + action + ": gated decision " + com.kuroneko87.athenaeum.api.stage.Stages.check(player,
        new net.minecraft.resources.ResourceLocation(AthenaeumTestMod.MOD_ID, "gated")));
  }

  /**
   * A6.3 barrier: a player arrives at {@code id}; it opens once both the actor and the observer have arrived. Clients
   * poll it with the command and read the reply.
   */
  private static boolean barrier(ServerPlayer player, String id) {

    java.util.Set<String> arrived = BARRIERS.computeIfAbsent(id, key -> new java.util.HashSet<>());
    boolean first = arrived.add(player.getGameProfile().getName());
    boolean open = arrived.contains(ACTOR) && arrived.contains(OBSERVER);

    if (first) {
      log("barrier " + id + ": " + player.getGameProfile().getName() + " arrived" + (open ? ", open" : ""));
    }
    return open;
  }

  /** A6.3: moves the observer out of and back into tracking range; splits the stages between the two players. */
  private static void observe(ServerPlayer player, String action) {

    switch (action) {
      case "away" -> player.connection.teleport(AWAY.getX() + 0.5, AWAY.getY(), AWAY.getZ() + 0.5, 180, 0);
      case "back" -> player.connection.teleport(OBSERVER_STAND.getX() + 0.5, OBSERVER_STAND.getY(), OBSERVER_STAND.getZ() + 0.5, 180, 0);
      case "stage_split" -> { // GameStages run: the actor holds the stage, the observer does not
        slot(player).gate = new net.minecraft.resources.ResourceLocation(AthenaeumTestMod.MOD_ID, "gated");
        run(player, "gamestage add " + ACTOR + " athenaeum_test");
        run(player, "gamestage remove " + OBSERVER + " athenaeum_test");
      }
      default -> log("unknown observe action " + action);
    }
    log("observe " + action + " by " + player.getGameProfile().getName());
  }

  /**
   * A6.5 claim scenario. {@code setup}: asks for the observer (the claim owner). {@code claim}: claims the first shelf's
   * chunk for the observer and the second's for the actor, with the claim mod's own commands. {@code other|own|free}:
   * restocks that shelf (5 apples in slot 3), gives the actor 3 apples and places it in front of the shelf.
   */
  private static void claims(ServerPlayer actor, String action) {

    net.minecraft.server.MinecraftServer server = actor.getServer();
    switch (action) {
      case "setup" -> log("OBSERVER WANTED (claim owner, claims=" + CLAIMS + ")");
      case "claim" -> {
        ServerPlayer owner = server.getPlayerList().getPlayerByName(OBSERVER);
        if (owner == null) {
          log("claims: observer not online, cannot claim");
          return;
        }
        claim(owner, CLAIM_SHELVES[0]);
        claim(actor, CLAIM_SHELVES[1]);
        owner.connection.teleport(OBSERVER_STAND.getX() + 0.5, OBSERVER_STAND.getY(), OBSERVER_STAND.getZ() + 0.5, 180, 0);
      }
      default -> {
        int index = java.util.Arrays.asList(CLAIM_CASES).indexOf(action);
        if (index < 0) {
          log("unknown claims action " + action);
          return;
        }
        DisplayShelfBlockEntity shelf = (DisplayShelfBlockEntity) actor.serverLevel().getBlockEntity(CLAIM_SHELVES[index]);
        for (int i = 0; i < 4; i++) {
          shelf.items.setStackInSlot(i, i == 3 ? new ItemStack(Items.APPLE, 5) : ItemStack.EMPTY);
        }
        actor.getInventory().clearContent();
        actor.getInventory().setItem(0, new ItemStack(Items.APPLE, 3));
        actor.getInventory().selected = 0;
        actor.inventoryMenu.broadcastChanges();
        BlockPos stand = CLAIM_SHELVES[index].south(2);
        actor.connection.teleport(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 180, 0);
        log("claims: at " + action + " shelf " + CLAIM_SHELVES[index].toShortString());
      }
    }
  }

  /** Claims the chunk of {@code pos} for {@code player} with the claim mod's own command (run as the player where needed). */
  private static void claim(ServerPlayer player, BlockPos pos) {

    net.minecraft.server.MinecraftServer server = player.getServer();
    player.connection.teleport(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 180, 0); // stand in the chunk
    String name = player.getGameProfile().getName();
    String command;
    net.minecraft.commands.CommandSourceStack source;
    switch (CLAIMS) {
      case "ftbchunks" -> {
        command = "ftbchunks claim";
        source = player.createCommandSourceStack();
      }
      case "openpac" -> {
        command = "openpac-claims claim";
        source = player.createCommandSourceStack();
      }
      default -> {
        log("claims: unknown claim mod " + CLAIMS);
        return;
      }
    }
    int result = server.getCommands().performPrefixedCommand(source, command);
    log("claims: '" + command + "' as " + (source.getEntity() == null ? "console" : name) + " -> " + result + " (chunk " + (pos.getX() >> 4) + ","
        + (pos.getZ() >> 4) + " for " + name + ")");
  }

  private static int claimShelf(ServerPlayer player, int index) {

    return ((DisplayShelfBlockEntity) player.serverLevel().getBlockEntity(CLAIM_SHELVES[index])).items.getStackInSlot(3).getCount();
  }

  private static void run(ServerPlayer player, String command) {

    net.minecraft.server.MinecraftServer server = player.getServer();
    int result = server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    log("command '" + command + "' -> " + result);
  }

  private static void check(ServerPlayer player, String name) {

    SlotTestBlockEntity be = slot(player);
    int input = be.input.getStackInSlot(0).getCount();
    int logs = count(player, Items.OAK_LOG);
    if (name.startsWith("claims_")) { // the claim scenario's own state: the shelf and the actor's apples
      int index = java.util.Arrays.asList(CLAIM_CASES).indexOf(name.split("_")[1]);
      DisplayShelfBlockEntity shelf = (DisplayShelfBlockEntity) player.serverLevel().getBlockEntity(CLAIM_SHELVES[index]);
      String contents = "slots=" + shelf.items.getStackInSlot(0) + "," + shelf.items.getStackInSlot(1) + "," + shelf.items.getStackInSlot(2) + ","
          + shelf.items.getStackInSlot(3);
      boolean others = shelf.items.getStackInSlot(0).isEmpty() && shelf.items.getStackInSlot(1).isEmpty() && shelf.items.getStackInSlot(2).isEmpty();
      boolean ok = others && switch (name) {
        case "claims_other_insert", "claims_other_extract" -> claimShelf(player, 0) == 5 && count(player, Items.APPLE) == 3;
        case "claims_own_insert", "claims_free_insert" -> claimShelf(player, index) == 6 && count(player, Items.APPLE) == 2;
        case "claims_own_extract", "claims_free_extract" -> claimShelf(player, index) == 5 && count(player, Items.APPLE) == 3;
        default -> false;
      };
      log("CHECK " + name + " " + (ok ? "PASS" : "FAIL") + " (" + contents + " apples=" + count(player, Items.APPLE) + " claims=" + CLAIMS + ")");
      return;
    }
    String state = "input=" + input + " logs=" + logs + " stone=" + count(player, Items.STONE) + " sneaking=" + player.isShiftKeyDown()
        + (name.startsWith("observe_") ? " shelf=" + shelfApples(player) + " apples=" + count(player, Items.APPLE) : "");
    boolean ok = switch (name) {
      case "use_insert" -> input == 16 && logs == 4;
      case "use_extract" -> input == 0 && logs == 16;
      case "scroll_down" -> input == 4 && logs == 1;
      case "scroll_up" -> input == 6 && logs == 2;
      case "scroll_not_sneaking" -> input == 5 && logs == 0;
      case "stage_refused" -> input == 0 && logs == 1;
      case "observe_insert" -> shelfApples(player) == 17 && count(player, Items.APPLE) == 0; // 7 + the 10 held
      case "observe_scroll" -> shelfApples(player) == 16 && count(player, Items.APPLE) == 1; // sneak + scroll down, observer away
      case "stage_allowed", "stage_revoked" -> input == 1 && logs == 0;
      case "block_item" -> input == 16 && count(player, Items.STONE) == 4
          && player.serverLevel().getBlockState(SLOT.relative(Direction.SOUTH)).isAir();
      default -> false;
    };
    log("CHECK " + name + " " + (ok ? "PASS" : "FAIL") + " (" + state + ")");
  }

  private static DisplayShelfBlockEntity observedShelf(ServerPlayer player) {

    if (player.serverLevel().getBlockEntity(OBSERVED_SHELF) instanceof DisplayShelfBlockEntity shelf) {
      return shelf;
    }
    throw new IllegalStateException("observed shelf missing at " + OBSERVED_SHELF);
  }

  private static int shelfApples(ServerPlayer player) {

    return observedShelf(player).items.getStackInSlot(OBSERVED_SLOT).getCount();
  }

  private static SlotTestBlockEntity slot(ServerPlayer player) {

    if (player.serverLevel().getBlockEntity(SLOT) instanceof SlotTestBlockEntity be) {
      return be;
    }
    throw new IllegalStateException("scripted arena missing at " + SLOT);
  }

  private static int count(ServerPlayer player, Item item) {

    int n = 0;
    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
      ItemStack stack = player.getInventory().getItem(i);
      if (stack.is(item)) {
        n += stack.getCount();
      }
    }
    return n;
  }

  private static void log(String message) {

    AthenaeumTestMod.LOGGER.info("[scripted/server] {}", message);
  }

  private ScriptedInteractionServer() {
  }
}
