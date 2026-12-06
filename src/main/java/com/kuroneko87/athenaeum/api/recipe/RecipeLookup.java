/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe;

import com.kuroneko87.athenaeum.api.reload.DataReloads;
import com.kuroneko87.athenaeum.internal.recipe.RecipeIndex;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Fast recipe search for one recipe type keyed by one input item (D-A39), e.g. "which drying recipe takes this stack".
 * <ul>
 *   <li>An item index only <b>narrows</b> the candidates; each candidate is then checked with the real match
 *       (by default the key ingredient's own {@code test}), so tags, compound, NBT-sensitive and custom Forge
 *       ingredients behave exactly as without the index. Ingredients that cannot be indexed are always checked.</li>
 *   <li>When several recipes match, the one with the lowest recipe id wins ({@link #find}); {@link #findAll} lists
 *       them in that order. "Lowest" is {@link RecipeIds#ORDER}: the full id text {@code namespace:path}. Deterministic across loads, sides and mod sets (1.12 used registry insertion order). There
 *       are no recipe priorities (D-A47): to make an explicit recipe beat an inherited one with the same input, exclude
 *       the inherited one ({@code RecipeInheritance}) or give the explicit recipe the inherited id.</li>
 *   <li>The index is rebuilt lazily after any data reload on either side (startup, {@code /reload}, recipe sync to a
 *       client): it always reflects the final recipe set, after scripts and Athenaeum's post-processing
 *       (inheritance).</li>
 * </ul>
 * Thread-safe; one instance per recipe type, typically a static field.
 */
public final class RecipeLookup<C extends Container, R extends Recipe<C>> {

  private final Supplier<? extends RecipeType<R>> type;
  private final Function<? super R, Ingredient> key;
  private final BiPredicate<? super R, ItemStack> matcher;
  private volatile Cached<R> server;
  private volatile Cached<R> client;

  private RecipeLookup(Supplier<? extends RecipeType<R>> type, Function<? super R, Ingredient> key, BiPredicate<? super R, ItemStack> matcher) {

    this.type = type;
    this.key = key;
    this.matcher = matcher;
  }

  /** Indexes by {@code key} and matches with {@code key.apply(recipe).test(stack)}. */
  public static <C extends Container, R extends Recipe<C>> RecipeLookup<C, R> of(Supplier<? extends RecipeType<R>> type,
                                                                              Function<? super R, Ingredient> key) {

    return new RecipeLookup<>(type, key, (recipe, stack) -> key.apply(recipe).test(stack));
  }

  /** Indexes by {@code key}; {@code matcher} is the full match (e.g. also checking a count or NBT). */
  public static <C extends Container, R extends Recipe<C>> RecipeLookup<C, R> of(Supplier<? extends RecipeType<R>> type,
                                                                              Function<? super R, Ingredient> key,
                                                                              BiPredicate<? super R, ItemStack> matcher) {

    return new RecipeLookup<>(type, key, matcher);
  }

  /** @return the matching recipe with the lowest id */
  public Optional<R> find(Level level, ItemStack stack) {

    for (R recipe : this.index(level).candidates(stack)) {
      if (this.matcher.test(recipe, stack)) {
        return Optional.of(recipe);
      }
    }
    return Optional.empty();
  }

  /** @return every matching recipe, lowest id first */
  public List<R> findAll(Level level, ItemStack stack) {

    List<R> result = new ArrayList<>();

    for (R recipe : this.index(level).candidates(stack)) {
      if (this.matcher.test(recipe, stack)) {
        result.add(recipe);
      }
    }
    return result;
  }

  private RecipeIndex<R> index(Level level) {

    RecipeManager manager = level.getRecipeManager();
    long reloads = DataReloads.generation();
    boolean clientSide = level.isClientSide();
    Cached<R> cached = clientSide ? this.client : this.server;

    if (cached == null || cached.reloads != reloads || cached.manager != manager) {
      cached = new Cached<>(reloads, manager, RecipeIndex.build(manager.getAllRecipesFor(this.type.get()), this.key));

      if (clientSide) {
        this.client = cached;
      } else {
        this.server = cached;
      }
    }
    return cached.index;
  }

  private record Cached<R extends Recipe<?>>(long reloads, RecipeManager manager, RecipeIndex<R> index) {
  }
}
