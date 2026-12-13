/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.kuroneko87.athenaeum.api.integration.IntegrationLoader;
import com.kuroneko87.athenaeum.api.module.ModuleConditions;
import com.kuroneko87.athenaeum.api.module.ModuleManager;
import com.kuroneko87.athenaeum.api.module.ModuleSpec;
import com.kuroneko87.athenaeum.api.recipe.RecipePostProcessors;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceRule;
import com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance;
import com.kuroneko87.athenaeum.api.registry.RegistryBundle;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegistryObject;

/**
 * A small mod built on Athenaeum's public API: a shelf that holds one item, dries it into something else and is
 * gated by a module toggle. Every snippet in docs/DEVELOPER_GUIDE.md is a region of these files.
 */
@Mod(ExampleShelves.MOD_ID)
public final class ExampleShelves {

  public static final String MOD_ID = "exampleshelves";

  // region:modules
  public static final String SHELVES = "shelves";

  public static final ModuleManager MODULES = ModuleManager.create(MOD_ID)
      .add(ModuleSpec.of(SHELVES).describedAs("Drying shelves"));
  // endregion:modules

  // region:registry
  public static final RegistryBundle REG = RegistryBundle.create(MOD_ID);

  public static final RegistryObject<ShelfBlock> SHELF = REG.blockWithItem("shelf",
      () -> new ShelfBlock(BlockBehaviour.Properties.of().strength(1.0f).noOcclusion()), new Item.Properties());

  public static final RegistryObject<BlockEntityType<ShelfBlockEntity>> SHELF_BLOCK_ENTITY =
      REG.blockEntity("shelf", ShelfBlockEntity::new, SHELF);

  public static final RegistryObject<RecipeType<DryingRecipe>> DRYING = REG.register(Registries.RECIPE_TYPE, "drying",
      () -> RecipeType.simple(new ResourceLocation(MOD_ID, "drying")));

  public static final RegistryObject<RecipeSerializer<DryingRecipe>> DRYING_SERIALIZER =
      REG.register(Registries.RECIPE_SERIALIZER, "drying", DryingRecipe.Serializer::new);
  // endregion:registry

  /** The fluid example (developer guide section 4): a water basin. */
  public static final RegistryObject<BasinBlock> BASIN = REG.blockWithItem("basin",
      () -> new BasinBlock(BlockBehaviour.Properties.of().strength(1.0f).noOcclusion()), new Item.Properties());

  public static final RegistryObject<BlockEntityType<BasinBlockEntity>> BASIN_BLOCK_ENTITY =
      REG.blockEntity("basin", BasinBlockEntity::new, BASIN);

  // region:data-registry
  /** Values from data/<namespace>/exampleshelves/heat_sources/<path>.json, reloaded with every /reload. */
  public static final DataRegistry<HeatSource> HEAT_SOURCES = DataRegistry.create(MOD_ID, "heat_sources", HeatSource.CODEC);
  // endregion:data-registry

  public ExampleShelves() {

    IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

    // region:module-config
    ForgeConfigSpec.Builder modules = new ForgeConfigSpec.Builder();
    MODULES.defineConfig(modules);
    ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, modules.build(), MOD_ID + "/modules.toml");
    // endregion:module-config

    REG.register(modBus);

    // region:integrations
    IntegrationLoader.create(MOD_ID)
        .add("jei", "com.example.shelves.JeiIntegration") // loaded only when JEI is installed
        .load(modBus);
    // endregion:integrations

    // region:inheritance
    // Every campfire recipe also becomes a shelf drying recipe with the same input and result (ids get "campfire/").
    RecipeInheritance.register(InheritanceRule.<CampfireCookingRecipe, DryingRecipe>builder(
            new ResourceLocation(MOD_ID, "campfire_to_shelf"), () -> RecipeType.CAMPFIRE_COOKING, DRYING,
            CampfireCookingRecipe.class, "campfire")
        .enabledWhen(() -> MODULES.isEnabled(SHELVES))
        .transform((campfire, id, access) -> new DryingRecipe(id, campfire.getIngredients().get(0),
            campfire.getResultItem(access).copy(), campfire.getCookingTime() * 4))
        .build());
    // endregion:inheritance

    // region:post-processor
    // Runs after datapacks and scripts on every data load; changes are applied atomically (or rolled back on failure).
    RecipePostProcessors.register(new ResourceLocation(MOD_ID, "no_rotten_drying"), context -> {
      for (DryingRecipe recipe : context.recipesOfType(DRYING.get())) {
        if (recipe.result().is(net.minecraft.world.item.Items.ROTTEN_FLESH)) {
          context.remove(recipe.getId());
        }
      }
    });
    // endregion:post-processor
  }

  // region:module-condition
  /** For data generation: a recipe that exists only while the shelves module is enabled. */
  public static ICondition shelvesEnabled() {

    return ModuleConditions.recipe(MOD_ID, SHELVES);
  }
  // endregion:module-condition
}
