/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Recipe post-processing hook (the base of recipe inheritance). <b>Stable</b> since D-A14 was verified
 * (2026-12-04: datapacks, CraftTweaker, KubeJS and both, server and client/JEI; docs/RECIPE_LIFECYCLE_TESTS.md).
 * <p>
 * Side: processors run on the logical server, main thread, during every data (re)load. Extension point:
 * {@link com.kuroneko87.athenaeum.api.recipe.IRecipePostProcessor}.
 */
package com.kuroneko87.athenaeum.api.recipe;

