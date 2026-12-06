/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe;


/**
 * Runs once per server data (re)load, <b>after</b> the vanilla {@code RecipeManager} has applied all
 * datapacks <b>and</b> after scripting mods have modified it, and before recipes are synced to clients.
 * <p>
 * This is the hook the recipe-inheritance engine (A5) is built on, and the successor of the 1.12
 * {@code RecipeHelper.inherit(...)} calls that Pyrotech ran at the end of registry events.
 *
 * <h2>Ordering guarantees (Forge 47, verified against the pinned sources)</h2>
 * <ol>
 *   <li>Datapacks (and KubeJS {@code ServerEvents.recipes}, which runs inside {@code RecipeManager#apply})</li>
 *   <li>CraftTweaker script actions (its reload listener is added at {@code EventPriority.LOW})</li>
 *   <li>Athenaeum post-processors (listener added at {@code EventPriority.LOWEST}), in ascending order of
 *       their registration id, so the outcome is deterministic</li>
 * </ol>
 * Recipes added here are visible to the server, to clients (recipe sync happens afterwards) and to JEI.
 *
 * <h2>Implementation rules</h2>
 * <ul>
 *   <li>Derive only from {@link RecipePostProcessContext#recipes()}: never cache recipes across reloads.</li>
 *   <li>Be deterministic and idempotent: the same input must yield the same output on every reload.</li>
 *   <li>No side effects outside the context (no world access, no client classes, no blocking I/O).</li>
 *   <li>Give derived recipes ids in your own namespace; explicit recipes with the same id win.</li>
 * </ul>
 * Status: stable (D-A14 verified 2026-12-04).
 *
 * <p><b>Framework callback:</b> Athenaeum calls {@code process} once per data load; implement, do not call.
 */
@FunctionalInterface
public interface IRecipePostProcessor {

  /**
   * Called by Athenaeum on the server thread during each data load; implement, do not call. A {@code RuntimeException}
   * or {@code LinkageError} is logged and rolls back every change this processor made; later processors still run.
   *
   * @param context the mutable recipe set of this load; valid only during the call
   */
  void process(RecipePostProcessContext context);
}
