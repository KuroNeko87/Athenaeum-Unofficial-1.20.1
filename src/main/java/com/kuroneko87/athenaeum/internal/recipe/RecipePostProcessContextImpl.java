/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.recipe;

import com.kuroneko87.athenaeum.api.recipe.RecipePostProcessContext;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.ApiStatus;

import java.util.*;

/**
 * Default {@link RecipePostProcessContext}, with per-processor checkpoints so a failing processor can be
 * rolled back without leaving the recipe set in an intermediate state.
 */
@ApiStatus.Internal
public final class RecipePostProcessContextImpl implements RecipePostProcessContext {

  private final RegistryAccess registryAccess;
  private LinkedHashMap<ResourceLocation, Recipe<?>> recipes;
  private ArrayList<ResourceLocation> added = new ArrayList<>();
  private ArrayList<ResourceLocation> removed = new ArrayList<>();
  private ArrayList<ResourceLocation> skippedAdditions = new ArrayList<>();
  private Checkpoint checkpoint;

  public RecipePostProcessContextImpl(Collection<Recipe<?>> recipes, RegistryAccess registryAccess) {

    this.recipes = new LinkedHashMap<>();

    for (Recipe<?> recipe : recipes) {
      this.recipes.put(recipe.getId(), recipe);
    }
    this.registryAccess = registryAccess;
  }

  @Override
  public RegistryAccess registryAccess() {

    return this.registryAccess;
  }

  @Override
  public Collection<Recipe<?>> recipes() {

    return Collections.unmodifiableCollection(this.recipes.values());
  }

  @Override
  @SuppressWarnings("unchecked")
  public <C extends Container, T extends Recipe<C>> List<T> recipesOfType(RecipeType<T> type) {

    List<T> result = new ArrayList<>();

    for (Recipe<?> recipe : this.recipes.values()) {

      if (recipe.getType() == type) {
        result.add((T) recipe);
      }
    }
    return result;
  }

  @Override
  public boolean contains(ResourceLocation id) {

    return this.recipes.containsKey(id);
  }

  @Override
  public boolean add(Recipe<?> recipe) {

    Objects.requireNonNull(recipe, "recipe");
    Objects.requireNonNull(recipe.getId(), "recipe id");

    if (this.recipes.containsKey(recipe.getId())) {
      this.skippedAdditions.add(recipe.getId());
      return false;
    }
    this.recipes.put(recipe.getId(), recipe);
    this.added.add(recipe.getId());
    return true;
  }

  @Override
  public boolean remove(ResourceLocation id) {

    if (this.recipes.remove(id) != null) {

      // Removing something added earlier in this reload is a net no-op, not a removal of a source recipe.
      if (!this.added.remove(id)) {
        this.removed.add(id);
      }
      return true;
    }
    return false;
  }

  @Override
  public List<ResourceLocation> added() {

    return Collections.unmodifiableList(this.added);
  }

  @Override
  public List<ResourceLocation> removed() {

    return Collections.unmodifiableList(this.removed);
  }

  @Override
  public List<ResourceLocation> skippedAdditions() {

    return Collections.unmodifiableList(this.skippedAdditions);
  }

  @Override
  public boolean isModified() {

    return !this.added.isEmpty() || !this.removed.isEmpty();
  }

  /**
   * Remembers the current state; {@link #rollback()} restores it.
   */
  public void checkpoint() {

    this.checkpoint = new Checkpoint(new LinkedHashMap<>(this.recipes), new ArrayList<>(this.added),
        new ArrayList<>(this.removed), new ArrayList<>(this.skippedAdditions));
  }

  public void rollback() {

    if (this.checkpoint == null) {
      throw new IllegalStateException("No checkpoint");
    }
    this.recipes = this.checkpoint.recipes;
    this.added = this.checkpoint.added;
    this.removed = this.checkpoint.removed;
    this.skippedAdditions = this.checkpoint.skippedAdditions;
    this.checkpoint = null;
  }

  private record Checkpoint(LinkedHashMap<ResourceLocation, Recipe<?>> recipes, ArrayList<ResourceLocation> added,
                            ArrayList<ResourceLocation> removed, ArrayList<ResourceLocation> skippedAdditions) {
  }
}
