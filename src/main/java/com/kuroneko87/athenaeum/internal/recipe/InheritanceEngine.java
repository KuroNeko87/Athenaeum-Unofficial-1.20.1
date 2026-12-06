/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.recipe;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.recipe.IRecipePostProcessor;
import com.kuroneko87.athenaeum.api.recipe.RecipeIds;
import com.kuroneko87.athenaeum.api.recipe.RecipePostProcessContext;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport.Collision;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport.RuleResult;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport.State;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceRule;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceSwitch;
import com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Function;

/**
 * The inheritance engine (D-A45), registered as the recipe post-processor {@link RecipeInheritance#PROCESSOR_ID}.
 * Pure function of (recipe set, rules, switches): deterministic, and idempotent because every load starts from a freshly
 * built RecipeManager. See {@link RecipeInheritance} for the contract.
 */
@ApiStatus.Internal
public final class InheritanceEngine implements IRecipePostProcessor {

  private static long generation;

  @Override
  public void process(RecipePostProcessContext context) {

    InheritanceReport report = run(context, RecipeInheritance.rules(), id -> RecipeInheritance.SWITCHES.entry(id));
    RecipeInheritance.publishReport(report);
    log(report);
  }

  /**
   * @param switches the switch entry of a rule id (empty = absent: defaults apply)
   */
  public static InheritanceReport run(RecipePostProcessContext context, List<InheritanceRule<?, ?>> rules,
                                      Function<ResourceLocation, Optional<DataEntry<InheritanceSwitch>>> switches) {

    List<RuleResult> results = new ArrayList<>();
    List<Active> active = new ArrayList<>();

    // 1. switches and type resolution (sorted by rule id)
    List<InheritanceRule<?, ?>> sorted = new ArrayList<>(rules);
    sorted.sort(Comparator.comparing(InheritanceRule::id, RecipeIds.ORDER));

    for (InheritanceRule<?, ?> rule : sorted) {
      RecipeType<?> from;
      RecipeType<?> to;

      try {
        from = rule.from();
        to = rule.to();
      } catch (RuntimeException e) {
        results.add(result(rule, State.FAILED, "recipe type not available: " + e.getMessage()));
        continue;
      }
      if (from == null || to == null) {
        results.add(result(rule, State.FAILED, "recipe type not registered"));
        continue;
      }
      boolean enabled;

      try {
        enabled = rule.enabledByConfig();
      } catch (RuntimeException e) { // e.g. a config that is not loaded yet: fail this rule only
        Athenaeum.LOGGER.error("Inheritance rule '{}': its config switch could not be read", rule.id(), e);
        results.add(result(rule, State.FAILED, "config switch unreadable: " + e.getMessage()));
        continue;
      }
      if (!enabled) {
        results.add(result(rule, State.DISABLED_BY_CONFIG, "switched off by its config option"));
        continue;
      }
      Optional<DataEntry<InheritanceSwitch>> entry = switches.apply(rule.id());
      InheritanceSwitch config = InheritanceSwitch.DEFAULT;

      if (entry.isPresent()) {
        DataEntry<InheritanceSwitch> e = entry.get();

        if (e.status() == DataEntry.Status.MALFORMED) {
          results.add(result(rule, State.SWITCH_MALFORMED, "switch is malformed (" + e.error().orElse("?") + "); the rule does not run"));
          continue;
        }
        if (e.status() == DataEntry.Status.DISABLED) {
          results.add(result(rule, State.DISABLED_BY_DATA, "switch disabled by " + e.source()));
          continue;
        }
        config = e.value().orElse(InheritanceSwitch.DEFAULT);

        if (!config.enabled()) {
          results.add(result(rule, State.DISABLED_BY_DATA, "\"enabled\": false in " + e.source()));
          continue;
        }
      }
      active.add(new Active(rule, from, to, config));
    }

    // 2. cycles: rules whose types are in one strongly connected component (or from == to) are rejected
    Set<Active> cyclic = cyclic(active);

    for (Active a : active) {
      if (cyclic.contains(a)) {
        results.add(result(a.rule, State.CYCLE, "types form a cycle (" + a.from + " -> " + a.to + "); rejected"));
      }
    }
    active.removeAll(cyclic);

    // 3. topological order over rules: a rule out of X waits for every rule into X; ties by rule id
    Map<ResourceLocation, ResourceLocation> derivedBy = new HashMap<>(); // derived id -> rule, this load

    for (Active a : order(active)) {
      results.add(apply(context, a, derivedBy));
    }
    synchronized (InheritanceEngine.class) {
      return new InheritanceReport(++generation, results);
    }
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private static RuleResult apply(RecipePostProcessContext context, Active a, Map<ResourceLocation, ResourceLocation> derivedBy) {

    InheritanceRule rule = a.rule;
    List<Recipe<?>> sources = new ArrayList<>(context.recipesOfType((RecipeType) a.from)); // fixed before adding
    sources.sort(Comparator.comparing(Recipe::getId, RecipeIds.ORDER));
    List<Recipe<?>> pending = new ArrayList<>();
    List<ResourceLocation> keptExplicit = new ArrayList<>();
    List<Collision> collisions = new ArrayList<>();
    List<ResourceLocation> excluded = new ArrayList<>();
    Set<ResourceLocation> pendingIds = new HashSet<>();

    try {
      for (Recipe<?> source : sources) {
        ResourceLocation sourceId = source.getId();

        if (!rule.sourceClass().isInstance(source)
            || a.config.exclude().contains(sourceId)
            || (!rule.transitive() && derivedBy.containsKey(sourceId))
            || !rule.accepts(source)) {
          excluded.add(sourceId);
          continue;
        }
        ResourceLocation id = rule.derivedId(sourceId);

        if (a.config.exclude().contains(id)) {
          excluded.add(sourceId);
          continue;
        }
        if (context.contains(id) || pendingIds.contains(id)) {
          ResourceLocation owner = derivedBy.get(id);

          if (owner != null) {
            collisions.add(new Collision(id, owner));
          } else if (pendingIds.contains(id)) {
            collisions.add(new Collision(id, rule.id())); // the rule's own id function maps two sources to one id
          } else {
            keptExplicit.add(id);
          }
          continue;
        }
        Recipe<?> derived = (Recipe<?>) rule.transform(source, id, context.registryAccess());

        if (derived == null) {
          excluded.add(sourceId);
          continue;
        }
        if (!id.equals(derived.getId()) || derived.getType() != a.to) {
          throw new IllegalStateException("transformer returned " + derived.getId() + " of type " + derived.getType()
              + "; expected id " + id + " of type " + a.to);
        }
        pending.add(derived);
        pendingIds.add(id);
      }
    } catch (RuntimeException | LinkageError e) {
      // nothing of this rule is added; later rules see the state without it
      Athenaeum.LOGGER.error("Inheritance rule '{}' failed; none of its recipes were added", rule.id(), e);
      return result(rule, State.FAILED, String.valueOf(e.getMessage()));
    }
    List<ResourceLocation> derived = new ArrayList<>();

    for (Recipe<?> recipe : pending) {
      if (context.add(recipe)) {
        derived.add(recipe.getId());
        derivedBy.put(recipe.getId(), rule.id());
      }
    }
    derived.sort(RecipeIds.ORDER);
    excluded.sort(RecipeIds.ORDER);
    keptExplicit.sort(RecipeIds.ORDER);
    return new RuleResult(rule.id(), State.RAN, derived, keptExplicit, collisions, excluded,
        a.from + " -> " + a.to + ": " + derived.size() + " derived");
  }

  private static RuleResult result(InheritanceRule<?, ?> rule, State state, String message) {

    return new RuleResult(rule.id(), state, List.of(), List.of(), List.of(), List.of(), message);
  }

  /** Tarjan SCC over the type graph; returns the rules inside a non-trivial component or with from == to. */
  private static Set<Active> cyclic(List<Active> rules) {

    Map<RecipeType<?>, List<RecipeType<?>>> edges = new IdentityHashMap<>();

    for (Active a : rules) {
      edges.computeIfAbsent(a.from, k -> new ArrayList<>()).add(a.to);
      edges.computeIfAbsent(a.to, k -> new ArrayList<>());
    }
    Map<RecipeType<?>, Integer> component = new Tarjan(edges).run();
    Map<Integer, Integer> sizes = new HashMap<>();
    component.values().forEach(c -> sizes.merge(c, 1, Integer::sum));
    Set<Active> result = new HashSet<>();

    for (Active a : rules) {
      if (a.from == a.to || (component.get(a.from).equals(component.get(a.to)) && sizes.get(component.get(a.from)) > 1)) {
        result.add(a);
      }
    }
    return result;
  }

  /** Kahn's algorithm over rules (acyclic by now); the ready rule with the lowest id goes first. */
  private static List<Active> order(List<Active> rules) {

    Map<Active, Integer> waiting = new LinkedHashMap<>();

    for (Active a : rules) {
      int count = 0;

      for (Active b : rules) {
        if (b != a && b.to == a.from) {
          count++;
        }
      }
      waiting.put(a, count);
    }
    PriorityQueue<Active> ready = new PriorityQueue<>(Comparator.comparing((Active a) -> a.rule.id(), RecipeIds.ORDER));
    waiting.forEach((a, count) -> {
      if (count == 0) {
        ready.add(a);
      }
    });
    List<Active> result = new ArrayList<>();

    while (!ready.isEmpty()) {
      Active next = ready.poll();
      result.add(next);

      for (Active b : rules) {
        if (b != next && next.to == b.from && waiting.merge(b, -1, Integer::sum) == 0) {
          ready.add(b);
        }
      }
    }
    return result;
  }

  private static void log(InheritanceReport report) {

    for (RuleResult r : report.rules()) {
      switch (r.state()) {
        case RAN -> {
          Athenaeum.LOGGER.info("Recipe inheritance '{}': {}, {} kept explicit, {} excluded", r.rule(), r.message(), r.keptExplicit().size(), r.excluded().size());

          if (!r.collisions().isEmpty()) {
            Athenaeum.LOGGER.warn("Recipe inheritance '{}': {} id collision(s) with earlier rules, the earlier recipe was kept: {}", r.rule(), r.collisions().size(), r.collisions());
          }
        }
        case SWITCH_MALFORMED, CYCLE, FAILED -> Athenaeum.LOGGER.error("Recipe inheritance '{}': {}", r.rule(), r.message());
        default -> Athenaeum.LOGGER.info("Recipe inheritance '{}': {}", r.rule(), r.message());
      }
    }
  }

  private record Active(InheritanceRule<?, ?> rule, RecipeType<?> from, RecipeType<?> to, InheritanceSwitch config) {

    // identity semantics: two rules are never "equal"
    @Override
    public boolean equals(Object o) {

      return this == o;
    }

    @Override
    public int hashCode() {

      return System.identityHashCode(this);
    }
  }

  private static final class Tarjan {

    private final Map<RecipeType<?>, List<RecipeType<?>>> edges;
    private final Map<RecipeType<?>, Integer> index = new IdentityHashMap<>();
    private final Map<RecipeType<?>, Integer> low = new IdentityHashMap<>();
    private final Map<RecipeType<?>, Integer> component = new IdentityHashMap<>();
    private final Deque<RecipeType<?>> stack = new ArrayDeque<>();
    private final Set<RecipeType<?>> onStack = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private int counter;
    private int components;

    Tarjan(Map<RecipeType<?>, List<RecipeType<?>>> edges) {

      this.edges = edges;
    }

    Map<RecipeType<?>, Integer> run() {

      // deterministic start order: by type name
      List<RecipeType<?>> nodes = new ArrayList<>(this.edges.keySet());
      nodes.sort(Comparator.comparing(Object::toString));

      for (RecipeType<?> node : nodes) {
        if (!this.index.containsKey(node)) {
          this.visit(node);
        }
      }
      return this.component;
    }

    private void visit(RecipeType<?> node) { // depth is bounded by the number of recipe types

      this.index.put(node, this.counter);
      this.low.put(node, this.counter);
      this.counter++;
      this.stack.push(node);
      this.onStack.add(node);

      for (RecipeType<?> next : this.edges.get(node)) {
        if (!this.index.containsKey(next)) {
          this.visit(next);
          this.low.put(node, Math.min(this.low.get(node), this.low.get(next)));
        } else if (this.onStack.contains(next)) {
          this.low.put(node, Math.min(this.low.get(node), this.index.get(next)));
        }
      }
      if (this.low.get(node).equals(this.index.get(node))) {
        RecipeType<?> member;

        do {
          member = this.stack.pop();
          this.onStack.remove(member);
          this.component.put(member, this.components);
        } while (member != node);
        this.components++;
      }
    }
  }

}
