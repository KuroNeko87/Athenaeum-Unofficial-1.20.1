/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.integration.crafttweaker;

import com.blamejared.crafttweaker.api.CraftTweakerAPI;
import com.blamejared.crafttweaker.api.annotation.ZenRegister;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceSwitch;
import com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance;
import net.minecraft.resources.ResourceLocation;
import org.openzen.zencode.java.ZenCodeType;

import java.util.Set;
import java.util.TreeSet;

/**
 * {@code mods.athenaeum.RecipeInheritance}: script overrides of an inheritance rule's switch
 * ({@code data/<ns>/athenaeum/recipe_inheritance/<rule>.json}). Scripts run before recipes are derived, so a script
 * cannot remove a derived recipe by its id with a recipe manager; these calls are the supported route.
 *
 * <pre>
 * import mods.athenaeum.RecipeInheritance;
 * // keep the crude rack's paper recipe, but not its drying rack copy
 * RecipeInheritance.exclude("examplemod:crude_drying_rack_to_drying_rack", "examplemod:crude_drying_rack/crude_drying/paper");
 * RecipeInheritance.setEnabled("examplemod:crude_drying_rack_to_drying_rack", false);
 * </pre>
 * {@code exclude} <em>adds</em> to the switch as it stands (datapack file and earlier script calls); {@code setEnabled}
 * keeps the exclusions. Over a {@code {"disabled": true}} or malformed switch, {@code exclude} keeps the rule off (a
 * malformed file never becomes "on" by accident, D-A46); {@code setEnabled(rule, true)} turns it on explicitly.
 */
@ZenRegister
@ZenCodeType.Name("mods.athenaeum.RecipeInheritance")
public final class ZenRecipeInheritance {

  /** @param ids source recipe ids or derived recipe ids */
  @ZenCodeType.Method
  public static void exclude(String rule, String[] ids) {

    ResourceLocation key = new ResourceLocation(rule);
    Set<ResourceLocation> added = new TreeSet<>();

    for (String id : ids) {
      added.add(new ResourceLocation(id));
    }
    CraftTweakerAPI.apply(new ScriptAction("Excluding " + added + " from inheritance rule " + key, () -> {
      InheritanceSwitch current = current(key);
      Set<ResourceLocation> exclude = new TreeSet<>(current.exclude());
      exclude.addAll(added);
      RecipeInheritance.SWITCHES.scripts().set(key, new InheritanceSwitch(current.enabled(), exclude), "CraftTweaker");
    }));
  }

  /** Single-id form of {@link #exclude(String, String[])}. */
  @ZenCodeType.Method
  public static void exclude(String rule, String id) {

    exclude(rule, new String[]{id});
  }

  /**
   * Switches the rule on or off for this load, keeping the current exclusions.
   *
   * @param rule the inheritance rule id
   */
  @ZenCodeType.Method
  public static void setEnabled(String rule, boolean enabled) {

    ResourceLocation key = new ResourceLocation(rule);
    CraftTweakerAPI.apply(new ScriptAction((enabled ? "Enabling" : "Disabling") + " inheritance rule " + key, () ->
        RecipeInheritance.SWITCHES.scripts().set(key, new InheritanceSwitch(enabled, current(key).exclude()), "CraftTweaker")));
  }

  /** Drops this script's earlier overrides of the rule's switch, so the datapack state applies again. */
  @ZenCodeType.Method
  public static void revert(String rule) {

    ResourceLocation key = new ResourceLocation(rule);
    CraftTweakerAPI.apply(new ScriptAction("Reverting inheritance rule switch " + key,
        () -> RecipeInheritance.SWITCHES.scripts().revert(key, "CraftTweaker")));
  }

  /** The switch as it stands in this load: absent = defaults; disabled or malformed = off, nothing excluded. */
  private static InheritanceSwitch current(ResourceLocation rule) {

    java.util.Optional<DataEntry<InheritanceSwitch>> entry = RecipeInheritance.SWITCHES.scripts().pending(rule);

    if (entry.isEmpty()) {
      return InheritanceSwitch.DEFAULT;
    }
    return entry.get().value().orElse(new InheritanceSwitch(false, Set.of()));
  }

  private ZenRecipeInheritance() {
  }
}
