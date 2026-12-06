/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.kuroneko87.athenaeum.api.integration.IIntegrationPlugin;
import com.kuroneko87.athenaeum.api.integration.IntegrationContext;

// region:integration-plugin
/**
 * Loaded by name only when JEI is present, so this class may refer to JEI types without making JEI a dependency.
 * (A real JEI plugin uses JEI's own {@code @JeiPlugin} discovery; this shows the loader contract.)
 */
public final class JeiIntegration implements IIntegrationPlugin {

  @Override
  public void onLoad(IntegrationContext context) {

    // register listeners on context.modBus() / context.forgeBus() here
  }
}
// endregion:integration-plugin
