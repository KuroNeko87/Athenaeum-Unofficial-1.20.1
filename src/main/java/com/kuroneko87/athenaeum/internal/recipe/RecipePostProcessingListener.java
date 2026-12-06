/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.recipe;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.AthenaeumConfig;
import com.kuroneko87.athenaeum.api.recipe.IRecipePostProcessor;
import com.kuroneko87.athenaeum.api.recipe.RecipePostProcessors;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.ApiStatus;

import java.util.Map;

/**
 * Reload listener that runs every {@link IRecipePostProcessor} after the RecipeManager (and scripting
 * mods) have finished. Added with {@link EventPriority#LOWEST} so it is appended after CraftTweaker's
 * script listener ({@code EventPriority.LOW}); reload listeners apply sequentially in list order.
 * Each processor runs atomically: on an exception its changes are rolled back.
 */
@ApiStatus.Internal
public final class RecipePostProcessingListener implements ResourceManagerReloadListener {

  /** A6.4 measurement (D-A51): duration and additions of the most recent post-processing run (server thread writes). */
  private static volatile long lastDurationNanos;
  private static volatile int lastAdded;

  /** @return how long the last post-processing run took, in nanoseconds (0 before the first load) */
  public static long lastDurationNanos() {

    return lastDurationNanos;
  }

  /** @return how many recipes the last post-processing run added */
  public static int lastAdded() {

    return lastAdded;
  }

  private final ReloadableServerResources resources;
  private final RegistryAccess registryAccess;

  private RecipePostProcessingListener(ReloadableServerResources resources, RegistryAccess registryAccess) {

    this.resources = resources;
    this.registryAccess = registryAccess;
  }

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener(EventPriority.LOWEST, (AddReloadListenerEvent event) ->
        event.addListener(new RecipePostProcessingListener(event.getServerResources(), event.getRegistryAccess())));
  }

  @Override
  public void onResourceManagerReload(ResourceManager resourceManager) {

    Map<ResourceLocation, IRecipePostProcessor> processors = RecipePostProcessors.snapshot();

    if (processors.isEmpty()) {
      return;
    }

    RecipeManager recipeManager = this.resources.getRecipeManager();
    RecipePostProcessContextImpl context = new RecipePostProcessContextImpl(recipeManager.getRecipes(), this.registryAccess);
    int failed = 0;
    long start = System.nanoTime();

    for (Map.Entry<ResourceLocation, IRecipePostProcessor> entry : processors.entrySet()) {
      int addedBefore = context.added().size();
      int removedBefore = context.removed().size();

      context.checkpoint();

      try {
        entry.getValue().process(context);

      } catch (RuntimeException | LinkageError e) {
        // A broken processor must never break recipe loading, and must not leave a half-applied state.
        context.rollback();
        failed++;
        Athenaeum.LOGGER.error("Recipe post-processor '{}' failed; its changes were rolled back", entry.getKey(), e);
      }

      if (AthenaeumConfig.verboseRecipePostProcessing()) {
        Athenaeum.LOGGER.info("Recipe post-processor '{}': +{} / -{} recipes",
            entry.getKey(), context.added().size() - addedBefore, context.removed().size() - removedBefore);
      }
    }

    if (context.isModified()) {
      recipeManager.replaceRecipes(context.recipes());
    }

    if (!context.skippedAdditions().isEmpty()) {
      Athenaeum.LOGGER.debug("{} derived recipe(s) skipped because a recipe with the same id already exists: {}",
          context.skippedAdditions().size(), context.skippedAdditions());
    }
    lastDurationNanos = System.nanoTime() - start;
    lastAdded = context.added().size();
    Athenaeum.LOGGER.info("Recipe post-processing: {} processor(s) ({} failed), {} added, {} removed, {} skipped in {} ms",
        processors.size(), failed, context.added().size(), context.removed().size(), context.skippedAdditions().size(),
        (System.nanoTime() - start) / 1_000_000);
  }

  @Override
  public String getName() {

    return "athenaeum:recipe_post_processing";
  }
}
