/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inherit;

import com.google.gson.JsonParser;
import com.kuroneko87.athenaeum.api.recipe.RecipeLookup;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport.RuleResult;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport.State;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceRule;
import com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * A5.3 inheritance fixtures: rules over the test types, the switch files in
 * {@code data/athenaeum_testmod/athenaeum/recipe_inheritance/}, the source recipes in {@code recipes/tier/}, and the
 * exact expected final state. {@link #check} runs in every lifecycle check (after the first load and after each reload
 * of the round trip), so the same expectations also prove reload idempotence and the absence of stale derived recipes.
 *
 * <pre>
 * tier_a --tier_a_to_b (flag filter, time x2)--> tier_b --tier_b_to_c (transitive)--> tier_c
 *   |  \--tier_a_to_c (only a_one, ids collide with tier_b_to_c's, time x3)---------------^
 *   |                                          tier_b --tier_b_to_d (not transitive)--> tier_d
 *   \--switch_* rules (data off, {"disabled": true}, malformed switch, config off, script turns on)--> tier_d
 * cycle_x <--> cycle_y (rejected), tier_d --self_loop--> tier_d (rejected)
 * </pre>
 */
public final class InheritanceFixtures {

  private static final String NS = AthenaeumTestMod.MOD_ID;

  public static final RecipeLookup<Container, TierRecipe> TIER_B_LOOKUP = RecipeLookup.of(type("tier_b"), TierRecipe::input);

  public static void registerRules() {

    rule("tier_a_to_b", "tier_a", "tier_b", "tier_a", b -> b.filter(TierRecipe::inherit), 2);
    rule("tier_a_to_c", "tier_a", "tier_c", "tier_a_direct",
        b -> b.filter(r -> r.getId().getPath().equals("tier/a_one")).ids(src -> id("tier_b/tier_a/" + src.getPath())), 3);
    rule("tier_b_to_c", "tier_b", "tier_c", "tier_b", b -> b, 1);
    rule("tier_b_to_d", "tier_b", "tier_d", "tier_b_direct", b -> b.transitive(false), 1);
    rule("cycle_x_to_y", "cycle_x", "cycle_y", "cycle_x", b -> b, 1);
    rule("cycle_y_to_x", "cycle_y", "cycle_x", "cycle_y", b -> b, 1);
    rule("self_loop", "tier_d", "tier_d", "self", b -> b, 1);
    rule("switch_data_off", "tier_a", "tier_d", "off_data", b -> b, 1);
    rule("switch_disabled", "tier_a", "tier_d", "off_disabled", b -> b, 1);
    rule("switch_malformed", "tier_a", "tier_d", "off_malformed", b -> b, 1);
    rule("switch_config_off", "tier_a", "tier_d", "off_config", b -> b.enabledWhen(() -> false), 1);
    rule("switch_script_on", "tier_a", "tier_d", "script_on", b -> b, 1);
  }

  /** Stand-in script (LOW, like CraftTweaker): turns {@code switch_script_on} on over its data file, with one exclusion. */
  public static void register(IEventBus forgeBus) {

    forgeBus.addListener(EventPriority.LOW, (AddReloadListenerEvent event) -> event.addListener((ResourceManagerReloadListener) manager ->
        RecipeInheritance.SWITCHES.scripts().setJson(id("switch_script_on"),
            JsonParser.parseString("{\"enabled\": true, \"exclude\": [\"" + NS + ":tier/a_two\"]}"), "test script")));
  }

  private interface Options {

    InheritanceRule.Builder<TierRecipe, TierRecipe> apply(InheritanceRule.Builder<TierRecipe, TierRecipe> builder);
  }

  private static void rule(String name, String from, String to, String parent, Options options, int timeFactor) {

    InheritanceRule.Builder<TierRecipe, TierRecipe> builder = InheritanceRule.builder(id(name), type(from), type(to), TierRecipe.class, parent);
    RecipeInheritance.register(options.apply(builder)
        .transform((source, newId, access) -> source.withDerived(newId, to, source.time() * timeFactor))
        .build());
  }

  private static Supplier<RecipeType<TierRecipe>> type(String name) {

    return () -> AthenaeumTestMod.TIER_TYPES.get(name).get();
  }

  public static ResourceLocation id(String path) {

    return new ResourceLocation(NS, path);
  }

  // ------------------------------------------------------------------ expectations

  private static final Set<String> A_SOURCES = Set.of("tier/a_one", "tier/a_two", "tier/a_no_inherit", "tier/a_excluded_source",
      "tier/a_excluded_derived", "tier/a_overridden");

  /** @return problems (empty = the final state is exactly the expected one) */
  public static List<String> check(MinecraftServer server) {

    List<String> problems = new ArrayList<>();
    problems.addAll(checkOrderAndTransitive(server));
    problems.addAll(checkExplicitAndCollisions(server));
    problems.addAll(checkExclusionsAndFlags(server));
    problems.addAll(checkSwitchesAndCycles(server));
    problems.addAll(checkScriptBindings());
    return problems;
  }

  /** A5.4: Athenaeum's CraftTweaker bindings and KubeJS high-priority data, per installed scripting mod. */
  public static List<String> checkScriptBindings() {

    List<String> problems = new ArrayList<>();
    var ctGate = com.kuroneko87.athenaeum.api.stage.Stages.REQUIREMENTS.get(id("ct_gate"));
    var kjsGate = com.kuroneko87.athenaeum.api.stage.Stages.REQUIREMENTS.get(id("kjs_gate"));
    var expectedCt = com.kuroneko87.athenaeum.api.stage.StageRequirement.allOf(com.kuroneko87.athenaeum.api.stage.StageRequirement.stage("ct_a"),
        com.kuroneko87.athenaeum.api.stage.StageRequirement.not(com.kuroneko87.athenaeum.api.stage.StageRequirement.stage("ct_b")));
    var expectedKjs = com.kuroneko87.athenaeum.api.stage.StageRequirement.anyOf("kjs_a", "kjs_b");

    if (ct() ? !ctGate.equals(Optional.of(expectedCt)) : ctGate.isPresent()) {
      problems.add("stage requirement ct_gate: expected " + (ct() ? expectedCt : "none") + ", got " + ctGate);
    }
    if (kjs() ? !kjsGate.equals(Optional.of(expectedKjs)) : kjsGate.isPresent()) {
      problems.add("stage requirement kjs_gate: expected " + (kjs() ? expectedKjs : "none") + ", got " + kjsGate);
    }
    if (ct()) {
      expectDerived(problems, RecipeInheritance.lastReport(), "switch_data_off", A_SOURCES.stream().map(x -> "off_data/" + x).toArray(String[]::new));
    }
    if (kjs()) {
      expectDerived(problems, RecipeInheritance.lastReport(), "switch_disabled", A_SOURCES.stream().map(x -> "off_disabled/" + x).toArray(String[]::new));
    }
    return problems;
  }

  private static boolean ct() {

    return com.kuroneko87.athenaeum.testmod.lifecycle.LifecycleScenario.installed().craftTweaker;
  }

  private static boolean kjs() {

    return com.kuroneko87.athenaeum.testmod.lifecycle.LifecycleScenario.installed().kubeJs;
  }

  /** Topological order, transitive and non-transitive chains, duration modifier, lookup over derived recipes. */
  public static List<String> checkOrderAndTransitive(MinecraftServer server) {

    List<String> problems = new ArrayList<>();
    InheritanceReport report = RecipeInheritance.lastReport();
    List<ResourceLocation> order = report.rules().stream().filter(r -> r.state() == State.RAN).map(RuleResult::rule).toList();
    expectBefore(problems, order, "tier_a_to_b", "tier_b_to_c");
    expectBefore(problems, order, "tier_a_to_b", "tier_b_to_d");
    expectBefore(problems, order, "tier_a_to_c", "tier_b_to_c");
    expectDerived(problems, report, "tier_b_to_c", "tier_b/tier/b_own", "tier_b/tier_a/tier/a_overridden", "tier_b/tier_a/tier/a_two");
    if (ct()) { // CraftTweaker: RecipeInheritance.exclude("athenaeum_testmod:tier_b_to_d", "athenaeum_testmod:tier/b_own")
      expectDerived(problems, report, "tier_b_to_d", "tier_b_direct/tier_a/tier/a_overridden");
      expectExcluded(problems, report, "tier_b_to_d", "tier/b_own", "tier_a/tier/a_one", "tier_a/tier/a_two");
    } else {
      expectDerived(problems, report, "tier_b_to_d", "tier_b_direct/tier/b_own", "tier_b_direct/tier_a/tier/a_overridden");
      expectExcluded(problems, report, "tier_b_to_d", "tier_a/tier/a_one", "tier_a/tier/a_two");
    }
    expectRecipe(problems, server, "tier_a/tier/a_one", "tier_b", Items.PAPER, 200, true);       // 100 x 2
    expectRecipe(problems, server, "tier_b/tier_a/tier/a_two", "tier_c", Items.PAPER, 100, true); // 50 x 2 x 1, through two rules
    expectRecipe(problems, server, "tier_b/tier/b_own", "tier_c", Items.LEATHER, 70, true);
    Optional<TierRecipe> found = TIER_B_LOOKUP.find(server.overworld(), new ItemStack(Items.STICK));

    if (found.isEmpty() || !found.get().getId().equals(id("tier_a/tier/a_one"))) {
      problems.add("RecipeLookup over tier_b: stick should find the derived tier_a/tier/a_one, got " + found.map(Recipe::getId));
    }
    return problems;
  }

  /** Explicit recipes win over derived ids; same-id collisions between rules keep the earlier rule's recipe. */
  public static List<String> checkExplicitAndCollisions(MinecraftServer server) {

    List<String> problems = new ArrayList<>();
    InheritanceReport report = RecipeInheritance.lastReport();
    expectRecipe(problems, server, "tier_a/tier/a_overridden", "tier_b", Items.DIAMOND, 7, false);
    rule(report, "tier_a_to_b").ifPresent(r -> {
      if (!r.keptExplicit().equals(List.of(id("tier_a/tier/a_overridden")))) {
        problems.add("tier_a_to_b: kept explicit should be [tier_a/tier/a_overridden], got " + r.keptExplicit());
      }
    });
    expectDerived(problems, report, "tier_a_to_c", "tier_b/tier_a/tier/a_one");
    rule(report, "tier_b_to_c").ifPresent(r -> {
      if (!r.collisions().equals(List.of(new InheritanceReport.Collision(id("tier_b/tier_a/tier/a_one"), id("tier_a_to_c"))))) {
        problems.add("tier_b_to_c: expected one collision on tier_b/tier_a/tier/a_one kept from tier_a_to_c, got " + r.collisions());
      }
    });
    expectRecipe(problems, server, "tier_b/tier_a/tier/a_one", "tier_c", Items.PAPER, 300, true); // tier_a_to_c's (x3), not tier_b_to_c's
    return problems;
  }

  /** Switch exclusions by source and by derived id, and the per-recipe {@code "inherit": false} flag. */
  public static List<String> checkExclusionsAndFlags(MinecraftServer server) {

    List<String> problems = new ArrayList<>();
    InheritanceReport report = RecipeInheritance.lastReport();
    expectDerived(problems, report, "tier_a_to_b", "tier_a/tier/a_one", "tier_a/tier/a_two");
    expectExcluded(problems, report, "tier_a_to_b", "tier/a_excluded_derived", "tier/a_excluded_source", "tier/a_no_inherit");

    for (String absent : List.of("tier_a/tier/a_no_inherit", "tier_a/tier/a_excluded_source", "tier_a/tier/a_excluded_derived",
        "tier_b/tier_a/tier/a_no_inherit", "tier_b_direct/tier_a/tier/a_excluded_source")) {
      if (server.getRecipeManager().byKey(id(absent)).isPresent()) {
        problems.add("excluded recipe must not exist (nor anything derived from it): " + absent);
      }
    }
    return problems;
  }

  /** Config, data, disabled, malformed and script switches; cycles and self-loops rejected; nothing stale in the types. */
  public static List<String> checkSwitchesAndCycles(MinecraftServer server) {

    List<String> problems = new ArrayList<>();
    InheritanceReport report = RecipeInheritance.lastReport();
    // CraftTweaker turns switch_data_off on (setEnabled); KubeJS replaces switch_disabled's file ({"enabled": true})
    expectState(problems, report, "switch_data_off", ct() ? State.RAN : State.DISABLED_BY_DATA);
    expectState(problems, report, "switch_disabled", kjs() ? State.RAN : State.DISABLED_BY_DATA);
    expectState(problems, report, "switch_malformed", State.SWITCH_MALFORMED);
    expectState(problems, report, "switch_config_off", State.DISABLED_BY_CONFIG);
    expectState(problems, report, "switch_script_on", State.RAN);
    expectState(problems, report, "cycle_x_to_y", State.CYCLE);
    expectState(problems, report, "cycle_y_to_x", State.CYCLE);
    expectState(problems, report, "self_loop", State.CYCLE);
    expectState(problems, report, "campfire_to_echo", State.RAN);
    expectDerived(problems, report, "switch_script_on", "script_on/tier/a_excluded_derived", "script_on/tier/a_excluded_source",
        "script_on/tier/a_no_inherit", "script_on/tier/a_one", "script_on/tier/a_overridden");
    expectExcluded(problems, report, "switch_script_on", "tier/a_two");

    // the exact recipe set of every test type: nothing stale, nothing duplicated, nothing from a switched-off rule
    expectIds(problems, server, "tier_a", A_SOURCES.stream().toList());
    expectIds(problems, server, "tier_b", List.of("tier/b_own", "tier_a/tier/a_overridden", "tier_a/tier/a_one", "tier_a/tier/a_two"));
    expectIds(problems, server, "tier_c", List.of("tier_b/tier/b_own", "tier_b/tier_a/tier/a_overridden", "tier_b/tier_a/tier/a_two", "tier_b/tier_a/tier/a_one"));
    List<String> d = new ArrayList<>(List.of("tier_b_direct/tier_a/tier/a_overridden"));

    if (!ct()) {
      d.add("tier_b_direct/tier/b_own");
    }
    A_SOURCES.stream().filter(s -> !s.equals("tier/a_two")).forEach(s -> d.add("script_on/" + s));

    if (ct()) {
      A_SOURCES.forEach(s -> d.add("off_data/" + s));
    }
    if (kjs()) {
      A_SOURCES.forEach(s -> d.add("off_disabled/" + s));
    }
    expectIds(problems, server, "tier_d", d);
    expectIds(problems, server, "cycle_x", List.of("tier/x_one"));
    expectIds(problems, server, "cycle_y", List.of());

    // every derived id in the report exists, with the rule's target type
    for (RuleResult r : report.rules()) {
      for (ResourceLocation derived : r.derived()) {
        if (server.getRecipeManager().byKey(derived).isEmpty()) {
          problems.add(r.rule() + ": reported derived recipe missing from the RecipeManager: " + derived);
        }
      }
    }
    return problems;
  }

  // ------------------------------------------------------------------ helpers

  private static Optional<RuleResult> rule(InheritanceReport report, String name) {

    return report.rule(id(name));
  }

  private static void expectState(List<String> problems, InheritanceReport report, String name, State state) {

    Optional<RuleResult> r = rule(report, name);

    if (r.isEmpty() || r.get().state() != state) {
      problems.add(name + ": expected state " + state + ", got " + r.map(x -> x.state() + " (" + x.message() + ")").orElse("no result"));
    }
  }

  private static void expectDerived(List<String> problems, InheritanceReport report, String name, String... paths) {

    Optional<RuleResult> r = rule(report, name);
    Set<ResourceLocation> expected = ids(paths);

    if (r.isEmpty() || !new TreeSet<>(r.get().derived()).equals(expected)) {
      problems.add(name + ": derived should be " + expected + ", got " + r.map(RuleResult::derived).orElse(null));
    }
  }

  private static void expectExcluded(List<String> problems, InheritanceReport report, String name, String... paths) {

    Optional<RuleResult> r = rule(report, name);
    Set<ResourceLocation> expected = ids(paths);

    if (r.isEmpty() || !new TreeSet<>(r.get().excluded()).equals(expected)) {
      problems.add(name + ": excluded should be " + expected + ", got " + r.map(RuleResult::excluded).orElse(null));
    }
  }

  private static void expectBefore(List<String> problems, List<ResourceLocation> order, String first, String second) {

    int a = order.indexOf(id(first));
    int b = order.indexOf(id(second));

    if (a < 0 || b < 0 || a > b) {
      problems.add("order: " + first + " must run before " + second + "; order was " + order);
    }
  }

  private static void expectRecipe(List<String> problems, MinecraftServer server, String path, String tier, net.minecraft.world.item.Item result,
                                   int time, boolean derived) {

    Optional<? extends Recipe<?>> recipe = server.getRecipeManager().byKey(id(path));

    if (recipe.isEmpty() || !(recipe.get() instanceof TierRecipe t)) {
      problems.add("missing recipe " + path);
      return;
    }
    if (!t.tier().equals(tier) || !t.result().is(result) || t.time() != time || t.derived() != derived) {
      problems.add(path + ": expected " + tier + " -> " + result + " time " + time + " derived " + derived + ", got " + t.tier()
          + " -> " + t.result() + " time " + t.time() + " derived " + t.derived());
    }
  }

  private static void expectIds(List<String> problems, MinecraftServer server, String tier, List<String> paths) {

    Set<ResourceLocation> actual = new TreeSet<>();
    server.getRecipeManager().getAllRecipesFor(AthenaeumTestMod.TIER_TYPES.get(tier).get()).forEach(r -> actual.add(r.getId()));
    Set<ResourceLocation> expected = ids(paths.toArray(String[]::new));

    if (!actual.equals(expected)) {
      problems.add(tier + ": recipe set should be " + expected + ", got " + actual);
    }
  }

  private static Set<ResourceLocation> ids(String... paths) {

    Set<ResourceLocation> result = new TreeSet<>();

    for (String path : paths) {
      result.add(id(path));
    }
    return result;
  }

  private InheritanceFixtures() {
  }
}
