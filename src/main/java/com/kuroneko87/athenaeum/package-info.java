/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Mod entry point and Athenaeum's own configuration. <b>Internal</b>: consumers use {@code api} only.
 * <p>
 * API tiers (docs/API_CONTRACTS.md):
 * <ul>
 *   <li>{@code ...athenaeum.api.*}: public API, <b>stable</b> unless a type or package is marked
 *       {@link org.jetbrains.annotations.ApiStatus.Experimental}.</li>
 *   <li>{@code ...athenaeum.api.client.*}: client-only public API (logical and physical client).</li>
 *   <li>{@code ...athenaeum.integration.<modid>.*}: optional-integration API, loadable only when that mod is present.</li>
 *   <li>{@code ...athenaeum.internal.*} and this package: implementation, may change in any release.</li>
 * </ul>
 */
@ApiStatus.Internal
package com.kuroneko87.athenaeum;

import org.jetbrains.annotations.ApiStatus;
