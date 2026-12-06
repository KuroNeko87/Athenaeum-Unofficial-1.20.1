/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.module;

import java.util.List;

/**
 * A toggleable feature group of a consuming mod (e.g. a "machines" module that adds a set of devices).
 * <p>
 * Successor of the 1.12 {@code ModuleBase}. The 1.12 lifecycle event routing (27 FML events) and the
 * per-module registry were intentionally dropped (decision D-A05): Forge event buses and
 * {@code DeferredRegister} handle those natively. What remains is the part that is still valuable:
 * an id, a default, dependencies and a config toggle that recipes, loot and code can query.
 * <p>
 * Modules never unregister content. A disabled module gates availability (recipes, loot, world
 * generation, behaviour); registry objects stay registered so worlds remain loadable.
 */
public interface IModule {

  /**
   * @return the module id, unique within its mod. Lower-case, may contain dots, e.g. {@code tech.basic}.
   */
  String id();

  /**
   * @return whether the module is enabled when the config file is first generated.
   */
  default boolean enabledByDefault() {

    return true;
  }

  /**
   * @return ids of modules (same mod) that must be enabled for this module to be effectively enabled.
   */
  default List<String> dependencies() {

    return List.of();
  }

  /**
   * @return a one-line description written as the config comment.
   */
  default String description() {

    return "";
  }
}
