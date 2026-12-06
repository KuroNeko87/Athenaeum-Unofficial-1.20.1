/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.recipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Immutable item → candidate index behind {@code RecipeLookup} (A5.1 refinement 2). It only narrows the candidates:
 * matching is always the recipe's own test.
 * <ul>
 *   <li>Indexed: plain vanilla ingredients (items and tags; {@link Ingredient#isVanilla}), by every item they list.
 *       Vanilla item and tag values ignore NBT, so the item is a safe key.</li>
 *   <li>Fallback, checked for every lookup: any other ingredient (Forge compound, NBT-sensitive, custom types), and
 *       any vanilla ingredient whose items cannot be listed.</li>
 *   <li>Order: candidates come out sorted by recipe id ({@code RecipeIds.ORDER}: full id text), so the first match is deterministic.</li>
 * </ul>
 */
@ApiStatus.Internal
public final class RecipeIndex<R extends Recipe<?>> {

  private static final Comparator<Recipe<?>> BY_ID = Comparator.comparing(Recipe::getId, com.kuroneko87.athenaeum.api.recipe.RecipeIds.ORDER);

  private final Map<Item, List<R>> byItem;
  private final List<R> fallback;
  private final int size;

  private RecipeIndex(Map<Item, List<R>> byItem, List<R> fallback, int size) {

    this.byItem = byItem;
    this.fallback = fallback;
    this.size = size;
  }

  public static <R extends Recipe<?>> RecipeIndex<R> build(Collection<R> recipes, Function<? super R, Ingredient> key) {

    List<R> sorted = new ArrayList<>(recipes);
    sorted.sort(BY_ID);
    Map<Item, List<R>> byItem = new HashMap<>();
    List<R> fallback = new ArrayList<>();

    for (R recipe : sorted) {
      Ingredient ingredient = key.apply(recipe);
      ItemStack[] items = null;

      if (ingredient != null && ingredient.isVanilla()) {
        try {
          items = ingredient.getItems();

        } catch (RuntimeException e) {
          items = null; // e.g. an unbound tag: fall back to a full check
        }
      }
      if (items == null) {
        fallback.add(recipe);
        continue;
      }
      Map<Item, Boolean> seen = new IdentityHashMap<>();

      for (ItemStack stack : items) {
        if (!stack.isEmpty() && seen.put(stack.getItem(), Boolean.TRUE) == null) {
          byItem.computeIfAbsent(stack.getItem(), item -> new ArrayList<>()).add(recipe); // ids ascending
        }
      }
    }
    byItem.replaceAll((item, list) -> List.copyOf(list));
    return new RecipeIndex<>(Map.copyOf(byItem), List.copyOf(fallback), sorted.size());
  }

  /** @return the recipes that may match {@code stack}, sorted by id (indexed and fallback merged) */
  public List<R> candidates(ItemStack stack) {

    List<R> indexed = stack.isEmpty() ? List.of() : this.byItem.getOrDefault(stack.getItem(), List.of());

    if (this.fallback.isEmpty()) {
      return indexed;
    }
    if (indexed.isEmpty()) {
      return this.fallback;
    }
    List<R> merged = new ArrayList<>(indexed.size() + this.fallback.size());
    int i = 0;
    int f = 0;

    while (i < indexed.size() || f < this.fallback.size()) {
      if (f == this.fallback.size() || (i < indexed.size() && compare(indexed.get(i).getId(), this.fallback.get(f).getId()) < 0)) {
        merged.add(indexed.get(i++));
      } else {
        merged.add(this.fallback.get(f++));
      }
    }
    return merged;
  }

  public int size() {

    return this.size;
  }

  public int fallbackSize() {

    return this.fallback.size();
  }

  private static int compare(ResourceLocation a, ResourceLocation b) {

    return com.kuroneko87.athenaeum.api.recipe.RecipeIds.ORDER.compare(a, b);
  }
}
