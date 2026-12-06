/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Module toggles ({@link com.kuroneko87.athenaeum.api.module.ModuleManager}) and their data conditions
 * ({@link com.kuroneko87.athenaeum.api.module.ModuleConditions}). <b>Stable.</b>
 * <p>
 * Side: common. Lifecycle: create the manager and call {@code defineConfig} in the mod constructor; query
 * {@code isEnabled} at any time (defaults apply until the config is loaded).
 */
package com.kuroneko87.athenaeum.api.module;
