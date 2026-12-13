package com.kuroneko87.athenaeum.testmod;

import com.kuroneko87.athenaeum.api.block.PartialBlocks;
import com.kuroneko87.athenaeum.api.integration.IntegrationLoader;
import com.kuroneko87.athenaeum.api.module.ModuleSpec;
import com.kuroneko87.athenaeum.api.module.ModuleManager;
import com.kuroneko87.athenaeum.api.recipe.RecipePostProcessors;
import com.kuroneko87.athenaeum.api.registry.RegistryBundle;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegistryObject;
import com.kuroneko87.athenaeum.testmod.lifecycle.LifecyclePacks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development-only consumer of the Athenaeum API. Everything here is exercised by {@link AthenaeumGameTests}.
 */
@Mod(AthenaeumTestMod.MOD_ID)
public final class AthenaeumTestMod {

  public static final String MOD_ID = "athenaeum_testmod";

  private static final RegistryBundle REG = RegistryBundle.create(MOD_ID);

  public static final RegistryObject<RecipeType<EchoRecipe>> ECHO_TYPE =
      REG.register(Registries.RECIPE_TYPE, "echo", () -> RecipeType.simple(new ResourceLocation(MOD_ID, "echo")));
  public static final RegistryObject<RecipeSerializer<EchoRecipe>> ECHO_SERIALIZER =
      REG.register(Registries.RECIPE_SERIALIZER, "echo", EchoRecipe.Serializer::new);

  /** A5.3 inheritance fixtures: six recipe types sharing {@link com.kuroneko87.athenaeum.testmod.inherit.TierRecipe}. */
  public static final java.util.List<String> TIER_NAMES = java.util.List.of("tier_a", "tier_b", "tier_c", "tier_d", "cycle_x", "cycle_y");
  public static final java.util.Map<String, RegistryObject<RecipeType<com.kuroneko87.athenaeum.testmod.inherit.TierRecipe>>> TIER_TYPES = new java.util.LinkedHashMap<>();
  public static final java.util.Map<String, RegistryObject<RecipeSerializer<com.kuroneko87.athenaeum.testmod.inherit.TierRecipe>>> TIER_SERIALIZERS = new java.util.LinkedHashMap<>();

  static {
    for (String name : TIER_NAMES) {
      TIER_TYPES.put(name, REG.register(Registries.RECIPE_TYPE, name, () -> RecipeType.simple(new ResourceLocation(MOD_ID, name))));
      TIER_SERIALIZERS.put(name, REG.register(Registries.RECIPE_SERIALIZER, name, () -> new com.kuroneko87.athenaeum.testmod.inherit.TierRecipe.Serializer(name)));
    }
  }
  public static final RegistryObject<Block> TEST_BLOCK =
      REG.blockWithItem("test_block", () -> new Block(BlockBehaviour.Properties.of()), new Item.Properties());
  public static final RegistryObject<Block> SYNCED_TEST_BLOCK =
      REG.blockWithItem("synced_test_block", () -> new com.kuroneko87.athenaeum.testmod.sync.SyncedTestBlock(BlockBehaviour.Properties.of()), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.sync.SyncedTestBlockEntity>> SYNCED_TEST_BLOCK_ENTITY =
      REG.blockEntity("synced_test_block", com.kuroneko87.athenaeum.testmod.sync.SyncedTestBlockEntity::new, SYNCED_TEST_BLOCK);
  public static final RegistryObject<Block> CAPABILITY_TEST_BLOCK =
      REG.blockWithItem("capability_test_block", () -> new com.kuroneko87.athenaeum.testmod.inventory.CapabilityTestBlock(BlockBehaviour.Properties.of()), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.inventory.CapabilityTestBlockEntity>> CAPABILITY_TEST_BLOCK_ENTITY =
      REG.blockEntity("capability_test_block", com.kuroneko87.athenaeum.testmod.inventory.CapabilityTestBlockEntity::new, CAPABILITY_TEST_BLOCK);
  // 1.1.0: LifoItemHandler (campfire-like stack of logs)
  public static final RegistryObject<Block> LIFO_TEST_BLOCK =
      REG.blockWithItem("lifo_test_block", () -> new com.kuroneko87.athenaeum.testmod.inventory.LifoTestBlock(BlockBehaviour.Properties.of()), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.inventory.LifoTestBlockEntity>> LIFO_TEST_BLOCK_ENTITY =
      REG.blockEntity("lifo_test_block", com.kuroneko87.athenaeum.testmod.inventory.LifoTestBlockEntity::new, LIFO_TEST_BLOCK);
  public static final RegistryObject<Block> INTERACTION_TEST_BLOCK =
      REG.blockWithItem("interaction_test_block", () -> new com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlock(BlockBehaviour.Properties.of(), com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlockEntity::new), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlockEntity>> INTERACTION_TEST_BLOCK_ENTITY =
      REG.blockEntity("interaction_test_block", com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlockEntity::new, INTERACTION_TEST_BLOCK);
  public static final RegistryObject<Block> SLOT_TEST_BLOCK =
      REG.blockWithItem("slot_test_block", () -> new com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlock(BlockBehaviour.Properties.of(), com.kuroneko87.athenaeum.testmod.interaction.SlotTestBlockEntity::new), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.interaction.SlotTestBlockEntity>> SLOT_TEST_BLOCK_ENTITY =
      REG.blockEntity("slot_test_block", com.kuroneko87.athenaeum.testmod.interaction.SlotTestBlockEntity::new, SLOT_TEST_BLOCK);
  public static final RegistryObject<Block> TOOL_TEST_BLOCK =
      REG.blockWithItem("tool_test_block", () -> new com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlock(BlockBehaviour.Properties.of(), com.kuroneko87.athenaeum.testmod.interaction.ToolTestBlockEntity::new), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.interaction.ToolTestBlockEntity>> TOOL_TEST_BLOCK_ENTITY =
      REG.blockEntity("tool_test_block", com.kuroneko87.athenaeum.testmod.interaction.ToolTestBlockEntity::new, TOOL_TEST_BLOCK);
  public static final RegistryObject<Block> FLUID_TEST_BLOCK =
      REG.blockWithItem("fluid_test_block", () -> new com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlock(BlockBehaviour.Properties.of(), com.kuroneko87.athenaeum.testmod.inventory.FluidTestBlockEntity::new), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.inventory.FluidTestBlockEntity>> FLUID_TEST_BLOCK_ENTITY =
      REG.blockEntity("fluid_test_block", com.kuroneko87.athenaeum.testmod.inventory.FluidTestBlockEntity::new, FLUID_TEST_BLOCK);
  public static final RegistryObject<Block> DISPLAY_SHELF =
      REG.blockWithItem("display_shelf", () -> new com.kuroneko87.athenaeum.testmod.interaction.InteractionTestBlock(BlockBehaviour.Properties.of().noOcclusion(), com.kuroneko87.athenaeum.testmod.interaction.DisplayShelfBlockEntity::new), new Item.Properties());
  public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<com.kuroneko87.athenaeum.testmod.interaction.DisplayShelfBlockEntity>> DISPLAY_SHELF_BLOCK_ENTITY =
      REG.blockEntity("display_shelf", com.kuroneko87.athenaeum.testmod.interaction.DisplayShelfBlockEntity::new, DISPLAY_SHELF);
  public static final RegistryObject<Block> PARTIAL_BLOCK =
      REG.blockWithItem("partial_block", () -> new Block(PartialBlocks.properties(BlockBehaviour.Properties.of())), new Item.Properties());

  /**
   * Module graph under test: alpha (on), beta (on, needs alpha), gamma (off by default),
   * delta.sub (on, needs gamma: effectively off; also exercises a dotted id).
   */
  public static final ModuleManager MODULES = ModuleManager.create(MOD_ID)
      .add(ModuleSpec.of("alpha").describedAs("Always-on test module"))
      .add(ModuleSpec.of("beta").dependsOn("alpha"))
      .add(ModuleSpec.of("gamma").disabledByDefault())
      .add(ModuleSpec.of("delta.sub").dependsOn("gamma"));

  public static final String DERIVED_PREFIX = "derived/";

  /**
   * Set by {@link TestIntegrationPlugin} when the IntegrationLoader runs it.
   */
  public static volatile boolean integrationPluginRan;

  public static final Logger LOGGER = LoggerFactory.getLogger("AthenaeumTestMod");

  /**
   * Path of the recipe the rollback probe adds before throwing; it must never be visible.
   */
  public static final String ROLLBACK_PROBE_PATH = "rollback_probe";

  /**
   * Number of times the rollback probe processor ran (one per data load).
   */
  public static volatile int rollbackProbeRuns;

  public AthenaeumTestMod() {

    IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

    ForgeConfigSpec.Builder common = new ForgeConfigSpec.Builder();
    MODULES.defineConfig(common);
    ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, common.build());

    REG.register(modBus);

    // Recipe inheritance (A5.3): the A1 spike, now a rule of the Athenaeum engine. One echo recipe per campfire recipe,
    // derived from the final recipe set (after datapacks, KubeJS and CraftTweaker); ids unchanged from A1, so the
    // lifecycle suite verifies the engine against final state, explicit overrides and reload round trips.
    com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance.register(com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceRule
        .<net.minecraft.world.item.crafting.AbstractCookingRecipe, EchoRecipe>builder(new ResourceLocation(MOD_ID, "campfire_to_echo"),
            () -> RecipeType.CAMPFIRE_COOKING, ECHO_TYPE, net.minecraft.world.item.crafting.AbstractCookingRecipe.class, "campfire")
        .ids(source -> new ResourceLocation(MOD_ID, DERIVED_PREFIX + source.getNamespace() + "/" + source.getPath()))
        .enabledWhen(() -> MODULES.isEnabled("alpha"))
        .transform((campfire, id, access) -> new EchoRecipe(id, campfire.getIngredients().get(0), campfire.getResultItem(access).copy(), true))
        .build());
    com.kuroneko87.athenaeum.testmod.inherit.InheritanceFixtures.registerRules();
    com.kuroneko87.athenaeum.testmod.inherit.InheritanceFixtures.register(net.minecraftforge.common.MinecraftForge.EVENT_BUS);

    // Runs after the inheritance engine (ids are processed in ascending order): makes a change, then fails.
    // Athenaeum must roll the change back (LifecycleGameTests#lifecycleFailingProcessorIsRolledBack).
    // The ERROR it logs on every data load is expected.
    RecipePostProcessors.register(new ResourceLocation(MOD_ID, "zz_rollback_probe"), context -> {
      rollbackProbeRuns++;
      context.add(new EchoRecipe(new ResourceLocation(MOD_ID, ROLLBACK_PROBE_PATH), Ingredient.of(Items.BARRIER),
          new ItemStack(Items.BARRIER), true));
      throw new IllegalStateException("Intentional failure from the Athenaeum test mod: verifies that a failing "
          + "recipe post-processor is rolled back (expected, not a bug)");
    });

    LifecyclePacks.register(modBus);
    com.kuroneko87.athenaeum.testmod.data.DataRegistryFixtures.register(net.minecraftforge.common.MinecraftForge.EVENT_BUS);

    // "minecraft" is always loaded; "athenaeum_missing_mod" never is.
    IntegrationLoader.create(MOD_ID)
        .add("minecraft", TestIntegrationPlugin.class.getName())
        .add("athenaeum_missing_mod", "com.kuroneko87.athenaeum.testmod.DoesNotExist")
        .load(modBus);
  }
}
