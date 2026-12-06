package com.kuroneko87.athenaeum.testmod.lifecycle;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.EchoRecipe;
import net.minecraft.core.RegistryAccess;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Recipe-lifecycle assertions shared by the server GameTests and the client/JEI check (common code: no client
 * classes). Input is a full recipe set: the server's RecipeManager, or the client's copy after sync.
 *
 * <h2>What "derived recipes reflect the final effective sources" means here</h2>
 * The test post-processor derives one {@code athenaeum_testmod:echo} recipe per campfire recipe, under
 * {@code athenaeum_testmod:derived/<source namespace>/<source path>}. Given the <em>final</em> recipe set:
 * <ol>
 *   <li><b>Mirror</b> - every campfire recipe has exactly one derived recipe whose input and result equal the
 *       source's <em>current</em> input and result, unless an explicit recipe occupies that id.</li>
 *   <li><b>No stale or duplicate</b> - every derived recipe points at a campfire recipe that still exists, and
 *       there is exactly one per source.</li>
 *   <li><b>Scenario table</b> - each datapack / CraftTweaker / KubeJS fixture change is visible in the derived
 *       set (additions, removals, replacements, explicit overrides), including the cross-mod case where KubeJS
 *       rewrites a recipe and CraftTweaker then removes it.</li>
 * </ol>
 * If derivation had run on an intermediate state (e.g. before CraftTweaker), rules 1-3 fail.
 */
public final class LifecycleChecks {

  public static final String DERIVED_PREFIX = AthenaeumTestMod.DERIVED_PREFIX;

  /**
   * @param ct         CraftTweaker scripts are expected to have run (CraftTweaker loaded)
   * @param kjs        KubeJS scripts are expected to have run (KubeJS loaded)
   * @param extraPack  the opt-in {@link LifecyclePacks#EXTRA_PACK_ID} data pack is enabled
   * @return human-readable problems; empty when everything holds
   */
  public static List<String> check(Collection<Recipe<?>> all, RegistryAccess registryAccess, boolean ct, boolean kjs, boolean extraPack) {

    List<String> problems = new ArrayList<>();
    Map<ResourceLocation, Recipe<?>> sources = new TreeMap<>();
    Map<ResourceLocation, EchoRecipe> echoes = new TreeMap<>();

    for (Recipe<?> recipe : all) {

      if (recipe.getType() == RecipeType.CAMPFIRE_COOKING) {
        sources.put(recipe.getId(), recipe);

      } else if (recipe instanceof EchoRecipe echo && echo.getId().getNamespace().equals(AthenaeumTestMod.MOD_ID)
          && echo.getId().getPath().startsWith(DERIVED_PREFIX)) {
        echoes.put(echo.getId(), echo);
      }
    }

    // 1. mirror
    int expectedDerived = 0;

    for (Recipe<?> source : sources.values()) {
      ResourceLocation id = derivedId(source.getId());
      EchoRecipe echo = echoes.get(id);

      if (echo == null) {
        problems.add("missing derived recipe " + id + " for " + source.getId());
        continue;
      }
      if (!echo.derived()) {
        continue; // explicit recipe wins; checked by the scenario table where it matters
      }
      expectedDerived++;
      Item sourceResult = source.getResultItem(registryAccess).getItem();

      if (echo.result().getItem() != sourceResult || echo.result().getCount() != source.getResultItem(registryAccess).getCount()) {
        problems.add(id + " result " + key(echo.result()) + " does not match current source result " + key(source.getResultItem(registryAccess)));
      }
      if (!sameItems(echo.input(), source.getIngredients().get(0))) {
        problems.add(id + " input does not match the current source input");
      }
    }

    // 2. no stale / duplicates
    long derivedCount = echoes.values().stream().filter(EchoRecipe::derived).count();

    for (EchoRecipe echo : echoes.values()) {

      if (echo.derived() && !sources.containsKey(sourceId(echo.getId()))) {
        problems.add("stale derived recipe " + echo.getId() + ": its source " + sourceId(echo.getId()) + " no longer exists");
      }
    }
    if (derivedCount != expectedDerived) {
      problems.add("expected " + expectedDerived + " derived recipes (one per source without explicit override), found " + derivedCount);
    }

    // 3. scenario table
    expect(problems, echoes, sources, registryAccess, "minecraft:cooked_cod_from_campfire_cooking", null, false);            // datapack removal
    expect(problems, echoes, sources, registryAccess, "minecraft:baked_potato_from_campfire_cooking", "minecraft:poisonous_potato", false); // datapack replacement
    expect(problems, echoes, sources, registryAccess, "athenaeum_testmod:lifecycle/dp_added", "minecraft:charcoal", false);    // datapack addition
    expect(problems, echoes, sources, registryAccess, "minecraft:cooked_beef_from_campfire_cooking", "minecraft:diamond", true); // explicit datapack override
    expect(problems, echoes, sources, registryAccess, "minecraft:cooked_chicken_from_campfire_cooking", ct ? null : "minecraft:cooked_chicken", false);
    expect(problems, echoes, sources, registryAccess, "minecraft:cooked_rabbit_from_campfire_cooking", ct ? null : "minecraft:cooked_rabbit", false);
    expect(problems, echoes, sources, registryAccess, "crafttweaker:ct_replaced_rabbit", ct ? "minecraft:gold_ingot" : null, false);
    expect(problems, echoes, sources, registryAccess, "crafttweaker:ct_added", ct ? "minecraft:diamond" : null, false);
    expect(problems, echoes, sources, registryAccess, "minecraft:cooked_porkchop_from_campfire_cooking", kjs ? null : "minecraft:cooked_porkchop", false);
    // KubeJS rewrites the mutton output; CraftTweaker (which runs later) removes the recipe. Final state wins.
    expect(problems, echoes, sources, registryAccess, "minecraft:cooked_mutton_from_campfire_cooking",
        ct ? null : (kjs ? "minecraft:golden_carrot" : "minecraft:cooked_mutton"), false);
    expect(problems, echoes, sources, registryAccess, "athenaeum_lifecycle:kjs_added", kjs ? "minecraft:emerald" : null, false);
    expect(problems, echoes, sources, registryAccess, "minecraft:dried_kelp_from_campfire_cooking",
        kjs ? "minecraft:feather" : "minecraft:dried_kelp", kjs);                                                          // KubeJS explicit override
    expect(problems, echoes, sources, registryAccess, "minecraft:cooked_salmon_from_campfire_cooking", extraPack ? null : "minecraft:cooked_salmon", false);
    expect(problems, echoes, sources, registryAccess, "athenaeum_testmod:lifecycle/extra_added", extraPack ? "minecraft:bone_meal" : null, false);

    return problems;
  }

  /**
   * @param source          campfire recipe id
   * @param result          expected result of the recipe at the derived id, or {@code null} if neither the source
   *                        nor a derived recipe may exist
   * @param explicitOverride {@code true} if the recipe at the derived id must be an explicit (non-derived) one
   */
  private static void expect(List<String> problems, Map<ResourceLocation, EchoRecipe> echoes, Map<ResourceLocation, Recipe<?>> sources,
                             RegistryAccess registryAccess, String source, @Nullable String result, boolean explicitOverride) {

    ResourceLocation sourceId = new ResourceLocation(source);
    ResourceLocation id = derivedId(sourceId);
    EchoRecipe echo = echoes.get(id);

    if (result == null) {
      if (sources.containsKey(sourceId)) {
        problems.add("source " + sourceId + " should have been removed but exists");
      }
      if (echo != null) {
        problems.add(id + " should not exist (source removed) but does: " + key(echo.result()) + (echo.derived() ? " (derived)" : " (explicit)"));
      }
      return;
    }
    if (!explicitOverride && !sources.containsKey(sourceId)) {
      problems.add("source " + sourceId + " is missing");
    }
    if (echo == null) {
      problems.add(id + " is missing (expected " + result + ")");
      return;
    }
    if (echo.derived() == explicitOverride) {
      problems.add(id + (explicitOverride ? " should be the explicit override but is derived" : " should be derived but is an explicit recipe"));
    }
    if (!key(echo.result()).equals(result)) {
      problems.add(id + " result is " + key(echo.result()) + ", expected " + result);
    }
  }

  /**
   * Stable fingerprint of all derived-namespace echo recipes: id -> result (+ derived/explicit). Equal
   * fingerprints before and after a reload round-trip prove nothing was duplicated or left behind.
   */
  public static SortedMap<String, String> fingerprint(Collection<Recipe<?>> all) {

    SortedMap<String, String> result = new TreeMap<>();

    for (Recipe<?> recipe : all) {

      if (recipe instanceof EchoRecipe echo && echo.getId().getPath().startsWith(DERIVED_PREFIX)) {
        result.put(echo.getId().toString(), key(echo.result()) + "x" + echo.result().getCount() + (echo.derived() ? "" : " explicit"));
      } else if (recipe.getType() == RecipeType.CAMPFIRE_COOKING) {
        result.put("source " + recipe.getId(), "");
      }
    }
    return result;
  }

  public static ResourceLocation derivedId(ResourceLocation source) {

    return new ResourceLocation(AthenaeumTestMod.MOD_ID, DERIVED_PREFIX + source.getNamespace() + "/" + source.getPath());
  }

  public static ResourceLocation sourceId(ResourceLocation derivedId) {

    String rest = derivedId.getPath().substring(DERIVED_PREFIX.length());
    int slash = rest.indexOf('/');
    return new ResourceLocation(rest.substring(0, slash), rest.substring(slash + 1));
  }

  private static boolean sameItems(Ingredient a, Ingredient b) {

    return Arrays.stream(a.getItems()).map(LifecycleChecks::key).sorted().toList()
        .equals(Arrays.stream(b.getItems()).map(LifecycleChecks::key).sorted().toList());
  }

  private static String key(ItemStack stack) {

    return ForgeRegistries.ITEMS.getKey(stack.getItem()).toString();
  }

  private LifecycleChecks() {
  }
}
