/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.ApiStatus;

import java.util.Collection;
import java.util.List;

/**
 * Mutable view of the server's final recipe set, handed to {@link IRecipePostProcessor}s.
 *
 * <h2>Contract</h2>
 * <ul>
 *   <li><b>Side / thread:</b> logical server, server main thread, during a data (re)load.</li>
 *   <li><b>Lifetime:</b> valid only inside {@link IRecipePostProcessor#process}; never store it.</li>
 *   <li><b>Content:</b> the recipe set <em>after</em> datapacks, KubeJS and CraftTweaker, plus the changes
 *       of processors that ran earlier (lower id).</li>
 *   <li><b>Additions never overwrite</b> an existing id: explicit recipes (datapack or script) win over
 *       derived ones; the conflict is reported in {@link #skippedAdditions()}.</li>
 *   <li><b>Atomic per processor:</b> if a processor throws, the changes it made are rolled back and the
 *       next processor sees the state from before it ran.</li>
 * </ul>
 * Implemented by Athenaeum only; not meant to be implemented by consumers.
 */
@ApiStatus.NonExtendable
public interface RecipePostProcessContext {

  /**
   * @return the registry access of the server data being loaded (for result stacks, tags, ...)
   */
  RegistryAccess registryAccess();

  /**
   * @return an unmodifiable live view of the current recipe set, in load order
   */
  Collection<Recipe<?>> recipes();

  /**
   * @return all current recipes of the given type, in load order (a new list)
   */
  <C extends Container, T extends Recipe<C>> List<T> recipesOfType(RecipeType<T> type);

  /** @return whether a recipe with this id exists now (explicit, or added by an earlier processor) */
  boolean contains(ResourceLocation id);

  /**
   * Adds a derived recipe.
   *
   * @return {@code false} if a recipe with the same id already exists (the existing one is kept)
   */
  boolean add(Recipe<?> recipe);

  /**
   * Removes a recipe by id.
   *
   * @return {@code true} if it existed
   */
  boolean remove(ResourceLocation id);

  /**
   * @return ids added so far in this reload (all processors)
   */
  List<ResourceLocation> added();

  /**
   * @return ids removed so far in this reload (all processors)
   */
  List<ResourceLocation> removed();

  /**
   * @return ids whose addition was refused because the id already existed
   */
  List<ResourceLocation> skippedAdditions();

  /** @return whether any processor has added or removed a recipe in this reload */
  boolean isModified();
}
