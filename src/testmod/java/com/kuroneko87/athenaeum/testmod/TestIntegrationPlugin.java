package com.kuroneko87.athenaeum.testmod;

import com.kuroneko87.athenaeum.api.integration.IIntegrationPlugin;
import com.kuroneko87.athenaeum.api.integration.IntegrationContext;

public final class TestIntegrationPlugin implements IIntegrationPlugin {

  @Override
  public void onLoad(IntegrationContext context) {

    AthenaeumTestMod.integrationPluginRan = context.ownerModId().equals(AthenaeumTestMod.MOD_ID)
        && context.targetModId().equals("minecraft");
  }
}
