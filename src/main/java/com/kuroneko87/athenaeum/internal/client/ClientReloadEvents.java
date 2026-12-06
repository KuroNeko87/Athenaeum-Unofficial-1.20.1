/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client;

import com.kuroneko87.athenaeum.internal.client.render.OverlayText;
import com.kuroneko87.athenaeum.internal.reload.ReloadCounter;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Client-only hooks (loaded through {@code DistExecutor}): reload counter, debug inspect command, interaction input, zone outlines.
 */
public final class ClientReloadEvents {

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener((RecipesUpdatedEvent event) -> ReloadCounter.bump());
    ClientInspectCommand.register(forgeBus);
    ClientInteractionEvents.register(forgeBus);
    ZoneOutlineRenderer.register(forgeBus);
    OverlayText.register(forgeBus);
    // leaving a world or server drops the previous server's stage requirements (A5.2 refinement R4)
    forgeBus.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) -> com.kuroneko87.athenaeum.internal.stage.ClientStageRequirements.clear());
  }

  private ClientReloadEvents() {
  }
}
