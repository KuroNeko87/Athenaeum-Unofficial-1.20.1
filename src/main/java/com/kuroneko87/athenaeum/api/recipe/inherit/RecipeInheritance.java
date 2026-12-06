/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe.inherit;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Recipe inheritance (D-A45): rules in code, switches in data, run on the <b>final</b> recipe set of every data load.
 *
 * <h2>When it runs</h2>
 * As the recipe post-processor {@link #PROCESSOR_ID} (Athenaeum D-A14 hook): after datapacks, KubeJS
 * ({@code ServerEvents.recipes}), CraftTweaker, and after {@link #SWITCHES} has been published for this load. So every
 * derived recipe mirrors the sources as they finally are, and a reload rebuilds everything from scratch: nothing from
 * an earlier load survives (the RecipeManager itself is rebuilt), so there are no stale derived recipes.
 *
 * <h2>Order and precedence</h2>
 * <ul>
 *   <li>Rules run in topological order of their types (a rule into type X runs before every rule out of X), ties by
 *       rule id. Rules whose types form a cycle are rejected (logged, {@link InheritanceReport.State#CYCLE}); the rest
 *       still run.</li>
 *   <li>Sources are visited in ascending id order and the source list is fixed before the rule adds anything, so a rule
 *       never feeds on its own output.</li>
 *   <li>An id that already exists always wins: an explicit recipe (datapack, KubeJS, CraftTweaker) with a derived id
 *       replaces the derived one; if two rules derive the same id, the first in the order wins and the second is
 *       reported as a collision.</li>
 *   <li>Switch precedence: the consumer's config switch is a master switch (off = off); otherwise the data switch
 *       decides, where a script override beats the datapack file ({@link DataRegistry} precedence).</li>
 *   <li><b>Determinism</b> (D-A46): nothing depends on collection iteration, registration order or mod loading order.
 *       Rules are sorted by id before anything else; the topological queue releases the ready rule with the lowest id;
 *       sources are visited by ascending recipe id. Same recipes, rules and switches always give the same result.</li>
 * </ul>
 *
 * <h2>Two different things: replacement and selection</h2>
 * <ul>
 *   <li><b>Replacement by identical id:</b> a recipe (datapack, KubeJS, CraftTweaker) whose id <em>equals</em> a
 *       derived id takes its place; the derived recipe is not created.</li>
 *   <li><b>Selection among different ids:</b> when several recipes with <em>different</em> ids match the same input,
 *       the device uses the one with the lowest recipe id ({@code RecipeLookup}, D-A47). To let an explicit recipe beat
 *       an inherited one with a lower id, exclude the inherited one. There is no priority field (deferred).</li>
 * </ul>
 *
 * <h2>Removing inherited recipes</h2>
 * Scripts and datapacks run <em>before</em> derivation, so they cannot remove a derived recipe by id directly. Instead:
 * <ol>
 *   <li>remove or change the <b>source</b> recipe: the derived one follows (and everything chained from it);</li>
 *   <li>list the source id or the derived id in the rule's switch {@code exclude} (datapack file, KubeJS
 *       {@code ServerEvents.highPriorityData}, or a script override of {@link #SWITCHES});</li>
 *   <li>switch the whole rule off ({@code "enabled": false}) or with the consumer's config option;</li>
 *   <li>give a recipe the derived id explicitly: it replaces the derived one.</li>
 * </ol>
 * CraftTweaker: {@code mods.athenaeum.RecipeInheritance.exclude / setEnabled / revert}; KubeJS: the switch file through
 * {@code ServerEvents.highPriorityData}. Both are rebuilt on every {@code /reload}.
 * Consumers can offer further per-recipe opt-outs through their rule's filter (for example a recipe field such as {@code "inherit": false}).
 */
public final class RecipeInheritance {

  /** Recipe post-processor id; runs before post-processors with higher ids. */
  public static final ResourceLocation PROCESSOR_ID = new ResourceLocation(Athenaeum.MOD_ID, "recipe_inheritance");

  /** {@code data/<rule ns>/athenaeum/recipe_inheritance/<rule path>.json}, keyed by rule id. */
  public static final DataRegistry<InheritanceSwitch> SWITCHES = DataRegistry.create(Athenaeum.MOD_ID, "recipe_inheritance", InheritanceSwitch.CODEC);

  private static final Map<ResourceLocation, InheritanceRule<?, ?>> RULES = new TreeMap<>();
  private static volatile InheritanceReport lastReport = InheritanceReport.EMPTY;

  /**
   * Registers a rule (mod construction or common setup; thread-safe). Rules registered later apply from the next load.
   *
   * @throws IllegalArgumentException if a rule with the same id exists
   */
  public static synchronized <S extends net.minecraft.world.item.crafting.Recipe<?>, T extends net.minecraft.world.item.crafting.Recipe<?>>
  InheritanceRule<S, T> register(InheritanceRule<S, T> rule) {

    if (RULES.putIfAbsent(rule.id(), rule) != null) {
      throw new IllegalArgumentException("Inheritance rule '" + rule.id() + "' is already registered");
    }
    return rule;
  }

  /** @return the registered rules, sorted by id */
  public static synchronized List<InheritanceRule<?, ?>> rules() {

    return List.copyOf(RULES.values());
  }

  /** @return what the engine did in the most recent server data load ({@link InheritanceReport#EMPTY} before the first) */
  public static InheritanceReport lastReport() {

    return lastReport;
  }

  /** Stores the engine's report for {@link #lastReport()}. Athenaeum only. */
  @ApiStatus.Internal
  public static void publishReport(InheritanceReport report) {

    lastReport = report;
  }

  private RecipeInheritance() {
  }
}
