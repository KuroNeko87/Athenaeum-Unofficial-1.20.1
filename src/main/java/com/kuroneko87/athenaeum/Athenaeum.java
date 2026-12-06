/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum;

import org.jetbrains.annotations.ApiStatus;

import com.kuroneko87.athenaeum.internal.AthenaeumRegistries;
import com.kuroneko87.athenaeum.internal.blockentity.SyncTracker;
import com.kuroneko87.athenaeum.internal.network.AthenaeumNetwork;
import com.kuroneko87.athenaeum.api.integration.IntegrationLoader;
import com.kuroneko87.athenaeum.api.stage.Stages;
import com.kuroneko87.athenaeum.internal.data.DataRegistries;
import com.kuroneko87.athenaeum.internal.recipe.RecipePostProcessingListener;
import com.kuroneko87.athenaeum.internal.command.AthenaeumCommands;
import com.kuroneko87.athenaeum.internal.reload.ReloadCounter;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Athenaeum Unofficial: a Minecraft 1.20.1 Forge library modernized from codetaylor's Athenaeum.
 * <p>
 * Public API lives in {@code com.kuroneko87.athenaeum.api}; everything under {@code internal} may change
 * without notice.
 */
@ApiStatus.Internal
@Mod(Athenaeum.MOD_ID)
public final class Athenaeum {

  public static final String MOD_ID = "athenaeum";
  public static final Logger LOGGER = LoggerFactory.getLogger("Athenaeum");

  public Athenaeum() {

    IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

    ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, AthenaeumConfig.SPEC);
    ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, AthenaeumClientConfig.SPEC);
    AthenaeumRegistries.register(modBus);
    DataRegistries.register(MinecraftForge.EVENT_BUS); // before the recipe post-processor: publication precedes recipe processing
    RecipePostProcessingListener.register(MinecraftForge.EVENT_BUS);
    AthenaeumNetwork.register();
    com.kuroneko87.athenaeum.internal.stage.StageSync.register(MinecraftForge.EVENT_BUS);
    IntegrationLoader integrations = IntegrationLoader.create(MOD_ID)
        .add("gamestages", "com.kuroneko87.athenaeum.internal.integration.gamestages.GameStagesIntegration");
    // A6.5 (D-A52): scroll protection adapters for FTB Chunks and Open Parties and Claims, each only when installed
    com.kuroneko87.athenaeum.internal.integration.protection.ProtectionIntegrations.register(integrations, modBus);
    integrations.load(modBus);
    Stages.REQUIREMENTS.id(); // creates the registry during construction (DataRegistry rule)
    com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance.SWITCHES.id(); // same rule (A5.3)
    com.kuroneko87.athenaeum.api.recipe.RecipePostProcessors.register(com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance.PROCESSOR_ID,
        new com.kuroneko87.athenaeum.internal.recipe.InheritanceEngine());
    SyncTracker.register(MinecraftForge.EVENT_BUS);
    ReloadCounter.register(MinecraftForge.EVENT_BUS);
    AthenaeumCommands.register(MinecraftForge.EVENT_BUS);
    com.kuroneko87.athenaeum.internal.interaction.ScrollRequests.register(MinecraftForge.EVENT_BUS);

    LOGGER.info("Athenaeum Unofficial initialized (unofficial 1.20.1 port by KuroNeko87; original by codetaylor)");
  }
}
