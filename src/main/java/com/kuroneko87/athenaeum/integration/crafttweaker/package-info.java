/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * CraftTweaker bindings (A5.4, D-A43, D-A48): generic script glue that every consumer would otherwise duplicate.
 * <ul>
 *   <li>{@code mods.athenaeum.StageRequirement}: stage requirement builder ({@code stage}, {@code all}, {@code any},
 *       {@code not}; each takes an array of stage names or an array of requirements).</li>
 *   <li>{@code mods.athenaeum.StageRequirements}: {@code setRequirement} ({@code set} is a ZenCode keyword), {@code disable}, {@code revert} on the
 *       {@code athenaeum:stage_requirements} registry.</li>
 *   <li>{@code mods.athenaeum.RecipeInheritance}: {@code exclude}, {@code setEnabled}, {@code revert} on the
 *       {@code athenaeum:recipe_inheritance} switches.</li>
 * </ul>
 * Loaded only by CraftTweaker (its {@code @ZenRegister} scan); nothing here runs without it. Every call becomes a
 * CraftTweaker action applied while data loads (CraftTweaker's reload listener), writes a script override with the
 * same validation as data files, and is rebuilt on every {@code /reload}. <b>Stable</b> (script names are API).
 * Side: logical server.
 */
package com.kuroneko87.athenaeum.integration.crafttweaker;
