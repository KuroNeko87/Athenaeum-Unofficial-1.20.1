/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Recipe inheritance (A5.3, D-A45): the successor of the 1.12 {@code RecipeHelper.inherit(...)}.
 * {@link com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceRule} (code),
 * {@link com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceSwitch} (data and scripts),
 * {@link com.kuroneko87.athenaeum.api.recipe.inherit.RecipeInheritance} (registration, switches, last report).
 * <b>Stable.</b> Side: common; rules only run on the logical server, on the final recipe set of every data load.
 */
package com.kuroneko87.athenaeum.api.recipe.inherit;
