/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Loader for optional mod integrations. <b>Stable.</b>
 * <p>
 * Side: common (plugins may register client listeners themselves, guarded by {@code Dist}). Lifecycle: call
 * {@code IntegrationLoader.load(modBus)} in the mod constructor. Extension point:
 * {@link com.kuroneko87.athenaeum.api.integration.IIntegrationPlugin}.
 */
package com.kuroneko87.athenaeum.api.integration;
