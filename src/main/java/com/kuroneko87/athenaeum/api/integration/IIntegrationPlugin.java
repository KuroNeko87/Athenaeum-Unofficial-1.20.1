/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.integration;

/**
 * Entry point of an optional integration with another mod.
 * <p>
 * Implementations live in an isolated package (e.g. {@code compat.jade}) and may reference the
 * other mod's classes freely, because {@link IntegrationLoader} only loads them (by class name,
 * reflectively) when that mod is present and the integration is enabled. They need a public
 * no-argument constructor.
 *
 * <p><b>Framework callback:</b> {@link IntegrationLoader} calls {@code onLoad} once; implement, do not call.
 */
public interface IIntegrationPlugin {

  /**
   * Called once from {@link IntegrationLoader#load}, on the thread that calls it (normally mod construction or common
   * setup). Register listeners on the context's buses here. An exception is logged and the
   * remaining integrations still load; listeners this plugin registered before throwing stay registered.
   *
   * @param context the owning and target mod ids and the event buses
   */
  void onLoad(IntegrationContext context);
}
