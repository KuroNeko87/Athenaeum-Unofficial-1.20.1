package com.kuroneko87.athenaeum.testmod;

import com.kuroneko87.athenaeum.api.integration.IntegrationLoader;
import com.kuroneko87.athenaeum.api.module.ModuleSpec;
import com.kuroneko87.athenaeum.api.module.ModuleManager;
import com.kuroneko87.athenaeum.internal.module.ModuleEnabledCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootDataId;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Optional;

/**
 * Athenaeum A1 GameTests. Run with {@code gradlew runGameTestServer}; results land in
 * {@code run/gametest} / the console (the run exits non-zero if a required test fails).
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AthenaeumGameTests {

  private static final String T = "empty";

  // ------------------------------------------------------------------ modules

  @GameTest(template = T)
  public static void modulesResolveDefaultsAndDependencies(GameTestHelper helper) {

    ModuleManager m = AthenaeumTestMod.MODULES;
    helper.assertTrue(m.isEnabled("alpha"), "alpha should be enabled");
    helper.assertTrue(m.isEnabled("beta"), "beta (depends on alpha) should be enabled");
    helper.assertFalse(m.isEnabled("gamma"), "gamma is disabled by default");
    helper.assertFalse(m.isEnabled("delta.sub"), "delta.sub depends on disabled gamma");
    helper.assertFalse(m.isEnabled("unknown"), "unknown module must report disabled");
    helper.assertTrue(ModuleManager.isEnabled(AthenaeumTestMod.MOD_ID, "alpha"), "static lookup");
    helper.assertFalse(ModuleManager.isEnabled("no_such_mod", "alpha"), "unknown mod must report disabled");
    helper.succeed();
  }

  @GameTest(template = T)
  public static void moduleGraphRejectsCyclesAndUnknownDependencies(GameTestHelper helper) {

    expectFailure(helper, "cycle", () -> ModuleManager.create("athenaeum_testmod_cycle")
        .add(ModuleSpec.of("a").dependsOn("b"))
        .add(ModuleSpec.of("b").dependsOn("a"))
        .defineConfig(new net.minecraftforge.common.ForgeConfigSpec.Builder()));
    expectFailure(helper, "unknown dependency", () -> ModuleManager.create("athenaeum_testmod_unknown")
        .add(ModuleSpec.of("a").dependsOn("missing"))
        .defineConfig(new net.minecraftforge.common.ForgeConfigSpec.Builder()));
    expectFailure(helper, "config key collision", () -> ModuleManager.create("athenaeum_testmod_keys")
        .add(ModuleSpec.of("a.b"))
        .add(ModuleSpec.of("a_b"))
        .defineConfig(new net.minecraftforge.common.ForgeConfigSpec.Builder()));
    expectFailure(helper, "invalid id", () -> ModuleSpec.of("Not Valid"));
    expectFailure(helper, "second manager for same mod", () -> ModuleManager.create(AthenaeumTestMod.MOD_ID));
    helper.succeed();
  }

  // ------------------------------------------------------------------ recipe condition

  @GameTest(template = T)
  public static void recipeConditionGatesRecipes(GameTestHelper helper) {

    RecipeManager rm = helper.getLevel().getServer().getRecipeManager();
    helper.assertTrue(rm.byKey(rl("echo_alpha")).isPresent(), "recipe gated on enabled module 'alpha' must load");
    helper.assertFalse(rm.byKey(rl("echo_gamma")).isPresent(), "recipe gated on disabled module 'gamma' must not load");
    helper.assertFalse(rm.byKey(rl("echo_unknown_module")).isPresent(), "recipe gated on an unknown module must not load");
    helper.succeed();
  }

  @GameTest(template = T)
  public static void conditionSerializerRoundTrip(GameTestHelper helper) {

    ModuleEnabledCondition condition = new ModuleEnabledCondition(AthenaeumTestMod.MOD_ID, "beta");
    ICondition parsed = CraftingHelper.getCondition(CraftingHelper.serialize(condition));
    helper.assertTrue(condition.equals(parsed), "condition must survive JSON round-trip, got " + parsed);
    helper.assertTrue(parsed.test(ICondition.IContext.EMPTY), "beta is enabled");
    helper.succeed();
  }

  // ------------------------------------------------------------------ loot condition

  @GameTest(template = T)
  public static void lootConditionParses(GameTestHelper helper) {

    LootTable table = helper.getLevel().getServer().getLootData()
        .getElement(new LootDataId<>(LootDataType.TABLE, rl("test/module_gated")));
    helper.assertTrue(table != null && table != LootTable.EMPTY, "loot table using athenaeum:module_enabled must load");
    helper.succeed();
  }

  // ------------------------------------------------------------------ recipe post-processing (inheritance spike)

  @GameTest(template = T)
  public static void postProcessorDerivesRecipes(GameTestHelper helper) {

    RecipeManager rm = helper.getLevel().getServer().getRecipeManager();
    List<? extends Recipe<?>> campfire = rm.getAllRecipesFor(RecipeType.CAMPFIRE_COOKING);
    helper.assertTrue(!campfire.isEmpty(), "vanilla campfire recipes expected");

    int derived = 0;

    for (Recipe<?> source : campfire) {
      ResourceLocation id = rl(AthenaeumTestMod.DERIVED_PREFIX + source.getId().getNamespace() + "/" + source.getId().getPath());
      Optional<? extends Recipe<?>> echo = rm.byKey(id);
      helper.assertTrue(echo.isPresent(), "derived recipe missing: " + id);
      helper.assertTrue(echo.get().getType() == AthenaeumTestMod.ECHO_TYPE.get(), "derived recipe has wrong type: " + id);
      derived++;
    }
    helper.assertTrue(derived == campfire.size(), "one derived recipe per campfire recipe");
    helper.succeed();
  }

  @GameTest(template = T)
  public static void explicitRecipeWinsOverDerived(GameTestHelper helper) {

    // data/athenaeum_testmod/recipes/derived/minecraft/cooked_beef_from_campfire_cooking.json exists explicitly
    RecipeManager rm = helper.getLevel().getServer().getRecipeManager();
    ResourceLocation id = rl(AthenaeumTestMod.DERIVED_PREFIX + "minecraft/cooked_beef_from_campfire_cooking");
    Optional<? extends Recipe<?>> recipe = rm.byKey(id);
    helper.assertTrue(recipe.isPresent(), "explicit recipe must exist");
    ItemStack result = recipe.get().getResultItem(helper.getLevel().registryAccess());
    helper.assertTrue(result.is(Items.DIAMOND), "explicit datapack recipe must win over the derived one, got " + result);
    helper.succeed();
  }

  // ------------------------------------------------------------------ registry + integration loader

  @GameTest(template = T)
  public static void registryBundleRegistersBlockAndItem(GameTestHelper helper) {

    ResourceLocation id = rl("test_block");
    helper.assertTrue(ForgeRegistries.BLOCKS.containsKey(id), "block registered");
    helper.assertTrue(ForgeRegistries.ITEMS.containsKey(id), "block item registered");
    helper.succeed();
  }

  @GameTest(template = T)
  public static void partialBlockFlags(GameTestHelper helper) {

    BlockPos pos = new BlockPos(1, 1, 1);
    helper.setBlock(pos, AthenaeumTestMod.PARTIAL_BLOCK.get());
    BlockPos abs = helper.absolutePos(pos);
    BlockState state = helper.getLevel().getBlockState(abs);
    helper.assertFalse(state.canOcclude(), "partial block must not occlude");
    helper.assertFalse(state.isRedstoneConductor(helper.getLevel(), abs), "partial block must not conduct redstone");
    helper.assertFalse(state.isSuffocating(helper.getLevel(), abs), "partial block must not suffocate");
    helper.assertFalse(state.isViewBlocking(helper.getLevel(), abs), "partial block must not block view");
    helper.succeed();
  }

  @GameTest(template = T)
  public static void integrationLoaderLoadsOnlyPresentMods(GameTestHelper helper) {

    helper.assertTrue(AthenaeumTestMod.integrationPluginRan, "plugin for a present mod must have run during construction");

    List<String> loaded = IntegrationLoader.create("athenaeum_testmod_il", modId -> true)
        .add("present_but_broken", "com.kuroneko87.athenaeum.testmod.DoesNotExist")
        .add("disabled", TestIntegrationPlugin.class.getName(), () -> false)
        .add("not_a_plugin", String.class.getName())
        .load(net.minecraftforge.eventbus.api.BusBuilder.builder().build());
    helper.assertTrue(loaded.isEmpty(), "broken, disabled and non-plugin entries must be skipped without throwing, got " + loaded);
    helper.succeed();
  }

  // ------------------------------------------------------------------ helpers

  private static ResourceLocation rl(String path) {

    return new ResourceLocation(AthenaeumTestMod.MOD_ID, path);
  }

  private static void expectFailure(GameTestHelper helper, String what, Runnable action) {

    try {
      action.run();

    } catch (RuntimeException expected) {
      return;
    }
    helper.fail("expected failure: " + what);
  }

  private AthenaeumGameTests() {
  }
}
