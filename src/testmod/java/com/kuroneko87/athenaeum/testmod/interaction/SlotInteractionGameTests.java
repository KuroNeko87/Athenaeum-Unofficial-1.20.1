/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.ItemSlotInteraction.CreativePolicy;
import com.kuroneko87.athenaeum.internal.interaction.InteractionExecutor;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Random;

import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.abs;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.aim;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.clickFront;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.expect;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.frontPoint;
import static com.kuroneko87.athenaeum.testmod.interaction.InteractionGameTests.player;

/**
 * A3.2 GameTests: {@code ItemSlotInteraction} (partial insertion, extraction to the inventory, routing between
 * handlers, validation, scroll ±1 with the inventory search, full-inventory drop, creative policies, callbacks with
 * the transferred quantity, conservation over a long random sequence) and a custom tool interaction written without a
 * library class (item damage, creative, cooldown, PASS for other items). Scroll requests go straight to the server
 * executor here; the network path is A3.3.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SlotInteractionGameTests {

  private static final String T = "empty";
  private static final String BATCH = "interaction";
  private static final BlockPos POS = new BlockPos(1, 1, 1);

  @GameTest(template = T, batch = BATCH)
  public static void slotPartialInsertAndExtract(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, 20));

    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("insert:16 oak_log"), "partial insertion: 16 of 20 (slot limit)");
    check(helper, be.input.getStackInSlot(0).getCount() == 16 && player.getMainHandItem().getCount() == 4, "16 in, 4 kept");

    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of(), "full slot: nothing moves, no callback");
    check(helper, player.getMainHandItem().getCount() == 4, "held stack untouched when nothing fits");

    player.getInventory().setItem(5, player.getMainHandItem().copy());
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("extract:16 oak_log"), "empty hand extracts the whole slot");
    check(helper, be.input.getStackInSlot(0).isEmpty() && count(player, Items.OAK_LOG) == 20, "all 20 logs back in the inventory");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void slotRoutingAndValidation(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT, 3));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("insert:3 dirt"), "non-log goes to the second handler");
    check(helper, be.output.getStackInSlot(0).getCount() == 3 && be.input.getStackInSlot(0).isEmpty(), "routed to output");

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of(), "occupied handler wins; a log does not stack onto dirt");
    check(helper, player.getMainHandItem().getCount() == 1, "log kept");

    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of("extract:3 dirt"), "extraction searches the handlers in order");

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEDROCK));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    expect(helper, be.log, List.of(), "validator refuses bedrock");
    check(helper, be.output.getStackInSlot(0).isEmpty() && player.getMainHandItem().getCount() == 1, "bedrock kept");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void slotScrollOneAtATime(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 2));
    player.getInventory().setItem(9, new ItemStack(Items.OAK_LOG, 10));

    scroll(helper, player, InteractionType.SCROLL_UP);
    expect(helper, be.log, List.of("insert:1 oak_log"), "scroll up with an empty hand takes from the inventory");
    check(helper, be.input.getStackInSlot(0).getCount() == 3 && player.getInventory().getItem(9).getCount() == 9, "one from slot 9");

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, 5));
    scroll(helper, player, InteractionType.SCROLL_UP);
    check(helper, player.getMainHandItem().getCount() == 4 && be.input.getStackInSlot(0).getCount() == 4, "held logs are used first");

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
    scroll(helper, player, InteractionType.SCROLL_UP);
    check(helper, player.getMainHandItem().getCount() == 1 && player.getInventory().getItem(9).getCount() == 8
        && be.input.getStackInSlot(0).getCount() == 5, "held item that does not fit: the inventory supplies one");

    be.log.clear();
    scroll(helper, player, InteractionType.SCROLL_DOWN);
    expect(helper, be.log, List.of("extract:1 oak_log"), "scroll down extracts one");
    check(helper, be.input.getStackInSlot(0).getCount() == 4 && count(player, Items.OAK_LOG) == 9, "the one log reached the inventory (slot 9: 8 + 1)");

    be.input.setStackInSlot(0, ItemStack.EMPTY);
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    scroll(helper, player, InteractionType.SCROLL_UP);
    expect(helper, be.log, List.of(), "empty slot + empty hand: no inventory search (1.12)");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void slotFullInventoryDropsOnTop(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    be.input.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 5));
    for (int i = 0; i < player.getInventory().items.size(); i++) {
      player.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
    }
    scroll(helper, player, InteractionType.SCROLL_DOWN);
    List<ItemEntity> drops = drops(helper);
    int dropped = drops.stream().filter(e -> e.getItem().is(Items.OAK_LOG)).mapToInt(e -> e.getItem().getCount()).sum();
    Vec3 top = Vec3.atBottomCenterOf(abs(helper)).add(0, 1.5, 0);
    boolean placed = drops.stream().allMatch(e -> e.position().distanceToSqr(top) < 1.0E-6);
    drops.forEach(ItemEntity::discard);
    expect(helper, be.log, List.of("extract:1 oak_log"), "extraction still reported");
    check(helper, dropped == 1 && be.input.getStackInSlot(0).getCount() == 4, "full inventory: the item drops, none lost, none duplicated");
    check(helper, placed, "dropped on top of the block (1.12: centre, 1.0 above the top)");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH)
  public static void slotCreativePolicies(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    player.getAbilities().instabuild = true;
    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);

    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, 5));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(helper, be.input.getStackInSlot(0).getCount() == 5 && player.getMainHandItem().isEmpty(), "CONSUME (1.12 default): creative stack shrinks");
    expect(helper, be.log, List.of("insert:5 oak_log"), "callback quantity");

    be.input.setStackInSlot(0, ItemStack.EMPTY);
    be.setCreativePolicy(CreativePolicy.KEEP);
    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, 20));
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(helper, be.input.getStackInSlot(0).getCount() == 16 && player.getMainHandItem().getCount() == 20, "KEEP: device filled, held stack kept");
    expect(helper, be.log, List.of("insert:16 oak_log"), "callback reports what the device received");

    player.getAbilities().instabuild = false;
    be.input.setStackInSlot(0, ItemStack.EMPTY);
    clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
    check(helper, player.getMainHandItem().getCount() == 4, "KEEP only affects creative: survival still consumes");
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH, timeoutTicks = 200)
  public static void slotConservesItems(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    SlotTestBlockEntity be = place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
    player.getInventory().setItem(0, new ItemStack(Items.OAK_LOG, 32));
    player.getInventory().setItem(1, new ItemStack(Items.DIRT, 32));
    Random random = new Random(20261204);
    InteractionType[] types = {InteractionType.USE, InteractionType.SCROLL_UP, InteractionType.SCROLL_DOWN};

    for (int i = 0; i < 300; i++) {
      player.getInventory().selected = random.nextInt(9);
      InteractionType type = types[random.nextInt(types.length)];

      if (type == InteractionType.USE) {
        clickFront(helper, player, Direction.NORTH, 0.5, 0.5);
      } else {
        scroll(helper, player, type);
      }
      int logs = count(player, Items.OAK_LOG) + be.input.getStackInSlot(0).getCount() + inOutput(be, Items.OAK_LOG);
      int dirt = count(player, Items.DIRT) + inOutput(be, Items.DIRT);

      if (logs != 32 || dirt != 32 || !drops(helper).isEmpty()) {
        throw new GameTestAssertException("step " + i + " (" + type + "): logs " + logs + ", dirt " + dirt + ", drops " + drops(helper).size());
      }
    }
    be.log.clear();
    helper.succeed();
  }

  @GameTest(template = T, batch = BATCH, timeoutTicks = 100)
  public static void toolCustomInteractionWithoutLibraryClass(GameTestHelper helper) {

    ServerPlayer player = player(helper);
    ToolTestBlockEntity be = place(helper, AthenaeumTestMod.TOOL_TEST_BLOCK.get(), ToolTestBlockEntity.class);
    ItemStack axe = new ItemStack(Items.IRON_AXE);
    player.setItemInHand(InteractionHand.MAIN_HAND, axe);

    clickFront(helper, player, Direction.NORTH, 0.5, 0.75);
    check(helper, be.hits == 1 && axe.getDamageValue() == 1, "axe hit: counted, 1 durability used");
    clickFront(helper, player, Direction.NORTH, 0.5, 0.75);
    check(helper, be.hits == 1 && axe.getDamageValue() == 1, "cooldown: second hit ignored, no durability used");
    clickFront(helper, player, Direction.NORTH, 0.5, 0.25);
    check(helper, be.hits == 1, "lower half is outside the zone");

    helper.runAfterDelay(ToolTestBlockEntity.COOLDOWN_TICKS + 1, () -> {
      player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
      clickFront(helper, player, Direction.NORTH, 0.5, 0.75);
      check(helper, be.hits == 1, "not an axe: PASS, nothing happens");

      player.setItemInHand(InteractionHand.MAIN_HAND, axe);
      clickFront(helper, player, Direction.NORTH, 0.5, 0.75);
      check(helper, be.hits == 2 && axe.getDamageValue() == 2, "after the cooldown: counted again");

      helper.runAfterDelay(ToolTestBlockEntity.COOLDOWN_TICKS + 1, () -> {
        player.getAbilities().instabuild = true;
        clickFront(helper, player, Direction.NORTH, 0.5, 0.75);
        check(helper, be.hits == 3 && axe.getDamageValue() == 2, "creative: counted, no durability used");
        helper.succeed();
      });
    });
  }

  // ------------------------------------------------------------------ helpers

  static <E extends BlockEntity> E place(GameTestHelper helper, Block block, Class<E> type) {

    helper.setBlock(POS, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    BlockEntity be = helper.getBlockEntity(POS);

    if (!type.isInstance(be)) {
      throw new GameTestAssertException("expected " + type.getSimpleName() + ", got " + be);
    }
    return type.cast(be);
  }

  static void scroll(GameTestHelper helper, ServerPlayer player, InteractionType type) {

    Vec3 hit = frontPoint(helper, Direction.NORTH, 0.5, 0.5);
    aim(player, hit, Direction.NORTH, 2.0);
    InteractionExecutor.run(player, helper.getLevel(), abs(helper), helper.getBlockState(POS), InteractionHand.MAIN_HAND, type, hit);
  }

  static int count(ServerPlayer player, Item item) {

    int n = 0;
    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
      ItemStack stack = player.getInventory().getItem(i);
      if (stack.is(item)) {
        n += stack.getCount();
      }
    }
    return n;
  }

  static int inOutput(SlotTestBlockEntity be, Item item) {

    ItemStack stack = be.output.getStackInSlot(0);
    return stack.is(item) ? stack.getCount() : 0;
  }

  static List<ItemEntity> drops(GameTestHelper helper) {

    return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs(helper)).inflate(3));
  }

  static void check(GameTestHelper helper, boolean ok, String what) {

    if (!ok) {
      throw new GameTestAssertException(what);
    }
  }

  private SlotInteractionGameTests() {
  }
}
