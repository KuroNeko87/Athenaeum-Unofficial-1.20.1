/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * Registry of {@link IRecipePostProcessor}s.
 *
 * <h2>Contract</h2>
 * <ul>
 *   <li><b>When:</b> register during mod construction or {@code FMLCommonSetupEvent} (thread-safe). Processors
 *       registered later only take effect from the next data reload.</li>
 *   <li><b>Side:</b> common code; processors only ever run on the logical server.</li>
 *   <li><b>Order:</b> ascending {@link ResourceLocation} order of the id, independent of mod load order.</li>
 * </ul>
 */
public final class RecipePostProcessors {

  private static final Map<ResourceLocation, IRecipePostProcessor> PROCESSORS = new TreeMap<>();

  /**
   * @param id unique id; also defines the execution order (ascending)
   */
  public static synchronized void register(ResourceLocation id, IRecipePostProcessor processor) {

    if (PROCESSORS.putIfAbsent(id, processor) != null) {
      throw new IllegalArgumentException("Recipe post-processor '" + id + "' is already registered");
    }
  }

  /**
   * @return an ordered snapshot of the registered processors (used by Athenaeum's reload listener)
   */
  @ApiStatus.Internal
  public static synchronized Map<ResourceLocation, IRecipePostProcessor> snapshot() {

    return Collections.unmodifiableMap(new TreeMap<>(PROCESSORS));
  }

  private RecipePostProcessors() {
  }
}
