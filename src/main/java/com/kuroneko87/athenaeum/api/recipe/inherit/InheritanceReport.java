/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe.inherit;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;

/**
 * What the inheritance engine did in one data load, rule by rule, in execution order. Read-only; for logs, tests,
 * tooltips and recipe viewers. {@link RecipeInheritance#lastReport()} returns the most recent one (server side).
 */
public record InheritanceReport(long generation, List<RuleResult> rules) {

  /** The report before the first data load: generation 0, no rules. */
  public static final InheritanceReport EMPTY = new InheritanceReport(0, List.of());

  /** Copies {@code rules} into an immutable list. */
  public InheritanceReport {

    rules = List.copyOf(rules);
  }

  /** Outcome of one rule in one load. */
  public enum State {
    /** The rule ran (it may still have derived nothing). */
    RAN,
    /** Its config switch is off. */
    DISABLED_BY_CONFIG,
    /** Its data or script switch is off ({@code enabled: false} or {@code {"disabled": true}}). */
    DISABLED_BY_DATA,
    /** Its switch file is malformed: the rule does not run (fails closed). */
    SWITCH_MALFORMED,
    /** Its types form a cycle with other rules (or from == to): rejected. */
    CYCLE,
    /** A recipe type is not registered, or the transformer broke the contract or threw: nothing of the rule was added. */
    FAILED
  }

  /** A derived id that another rule earlier in the order had already produced; the earlier one is kept. */
  public record Collision(ResourceLocation id, ResourceLocation keptFromRule) {
  }

  /**
   * @param derived      ids added by this rule, sorted
   * @param keptExplicit derived ids already taken by an explicit recipe (datapack or script), which wins
   * @param collisions   derived ids already produced by an earlier rule
   * @param excluded     source ids skipped by the switch's {@code exclude}, the filter, or non-transitivity, sorted
   * @param message      human-readable summary or failure reason, as logged
   */
  public record RuleResult(ResourceLocation rule, State state, List<ResourceLocation> derived, List<ResourceLocation> keptExplicit,
                           List<Collision> collisions, List<ResourceLocation> excluded, String message) {

    /** Copies every list into an immutable one. */
    public RuleResult {

      derived = List.copyOf(derived);
      keptExplicit = List.copyOf(keptExplicit);
      collisions = List.copyOf(collisions);
      excluded = List.copyOf(excluded);
    }
  }

  /** @return the result of the rule with that id in this load, if it is registered */
  public Optional<RuleResult> rule(ResourceLocation id) {

    return this.rules.stream().filter(result -> result.rule().equals(id)).findFirst();
  }
}
