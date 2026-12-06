/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.inventory;

import com.kuroneko87.athenaeum.api.reload.DataReloads;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Item test used by {@link FilteredItemHandler} and by capability access rules (successor of the predicates in 1.12
 * {@code PredicateSlotItemHandler} and the Pyrotech handlers that overrode {@code isItemValid}).
 *
 * <h2>Reload safety</h2>
 * Filters must not keep tag or recipe data past a datapack reload:
 * <ul>
 *   <li>{@link #tag} reads the item's live tag membership on every test.</li>
 *   <li>{@link #ingredient(Ingredient)} refreshes the ingredient's cached item list after a tag change: an ingredient
 *       caches its items on first use and Forge 47 only invalidates that cache on registry ID remapping, not on tag
 *       reloads, so Athenaeum calls
 *       {@code Ingredient.invalidateAll()} on every tag update and the filter calls {@code getStackingIds()} (Forge's
 *       check-and-revalidate path) before testing. Do not hold an ingredient taken from a recipe object: recipes are replaced on reload. Use
 *       {@link #ingredient(Supplier)} or {@link #dynamic} to look it up at test time.</li>
 *   <li>{@link #perItemCached} caches per item and empties the cache whenever {@link DataReloads#generation()}
 *       changes.</li>
 * </ul>
 * An empty stack never matches, except for {@link #any()}.
 */
@FunctionalInterface
public interface ItemFilter extends Predicate<ItemStack> {

  @Override
  boolean test(ItemStack stack);

  /** @return a filter that accepts every stack, the empty one included */
  static ItemFilter any() {

    return stack -> true;
  }

  /** @return a filter that accepts nothing */
  static ItemFilter none() {

    return stack -> false;
  }

  /**
   * Item identity, ignoring NBT.
   */
  static ItemFilter item(ItemLike... items) {

    Set<Item> set = Stream.of(items).map(ItemLike::asItem).collect(Collectors.toUnmodifiableSet());
    return stack -> !stack.isEmpty() && set.contains(stack.getItem());
  }

  /**
   * Live tag membership.
   */
  static ItemFilter tag(TagKey<Item> tag) {

    Objects.requireNonNull(tag);
    return stack -> !stack.isEmpty() && stack.is(tag);
  }

  /**
   * A fixed ingredient, refreshed after tag changes (see the class notes). Includes the ingredient's own NBT rules,
   * e.g. Forge's {@code forge:nbt} ingredient.
   */
  static ItemFilter ingredient(Ingredient ingredient) {

    Objects.requireNonNull(ingredient);
    return stack -> {
      if (stack.isEmpty()) {
        return false;
      }
      ingredient.getStackingIds(); // Forge: re-resolves the items once after a tag change, then marks them valid
      return ingredient.test(stack);
    };
  }

  /**
   * An ingredient looked up at test time, e.g. from the current recipe.
   */
  static ItemFilter ingredient(Supplier<Ingredient> ingredient) {

    return stack -> {
      Ingredient current = ingredient.get();

      if (current == null || stack.isEmpty()) {
        return false;
      }
      current.getStackingIds();
      return current.test(stack);
    };
  }

  /**
   * Same item and exactly the same NBT as the template.
   */
  static ItemFilter sameItemSameTags(ItemStack template) {

    ItemStack copy = template.copyWithCount(1);
    return stack -> !stack.isEmpty() && ItemStack.isSameItemSameTags(copy, stack);
  }

  /**
   * The item, with at least the given NBT (extra keys allowed; list elements matched as a subset, as in vanilla
   * {@code NbtUtils.compareNbt}).
   */
  static ItemFilter nbtSubset(ItemLike item, CompoundTag required) {

    Item expected = item.asItem();
    CompoundTag copy = required.copy();
    return stack -> !stack.isEmpty() && stack.is(expected) && NbtUtils.compareNbt(copy, stack.getTag(), true);
  }

  /** @return a filter from any predicate; empty stacks never match */
  static ItemFilter of(Predicate<ItemStack> predicate) {

    Objects.requireNonNull(predicate);
    return stack -> !stack.isEmpty() && predicate.test(stack);
  }

  /**
   * A filter chosen at test time (e.g. from a config value or a recipe lookup). A {@code null} supplier result matches
   * nothing.
   */
  static ItemFilter dynamic(Supplier<? extends Predicate<ItemStack>> filter) {

    return stack -> {
      Predicate<ItemStack> current = filter.get();
      return current != null && !stack.isEmpty() && current.test(stack);
    };
  }

  /**
   * Caches an item-level answer (NBT is not considered) until the next datapack, tag or recipe reload. Use for
   * expensive checks such as "has a recipe" when the answer depends only on the item.
   */
  static ItemFilter perItemCached(Predicate<Item> computation) {

    Map<Item, Boolean> cache = new ConcurrentHashMap<>();
    long[] generation = {DataReloads.generation()};

    return stack -> {
      if (stack.isEmpty()) {
        return false;
      }
      long current = DataReloads.generation();

      if (generation[0] != current) {
        cache.clear();
        generation[0] = current;
      }
      return cache.computeIfAbsent(stack.getItem(), computation::test);
    };
  }

  /** @return a filter that accepts only what both accept */
  default ItemFilter and(ItemFilter other) {

    return stack -> this.test(stack) && other.test(stack);
  }

  /** @return a filter that accepts what either accepts */
  default ItemFilter or(ItemFilter other) {

    return stack -> this.test(stack) || other.test(stack);
  }

  @Override
  default ItemFilter negate() {

    return stack -> !stack.isEmpty() && !this.test(stack);
  }
}
