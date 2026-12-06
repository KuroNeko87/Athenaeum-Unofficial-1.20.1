/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.stage;

import com.kuroneko87.athenaeum.api.stage.Stages;
import com.kuroneko87.athenaeum.internal.network.AthenaeumNetwork;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.ApiStatus;

/**
 * Sends the stage requirements to clients (D-A42, refinement R4): on {@link OnDatapackSyncEvent}, which fires for a
 * joining player and, after {@code /reload}, for everyone, only once the reload is complete, so the packet always
 * carries the final published state (datapacks and scripts).
 */
@ApiStatus.Internal
public final class StageSync {

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener((OnDatapackSyncEvent event) -> {
      StageRequirementsPacket packet = StageRequirementsPacket.of(Stages.REQUIREMENTS.snapshot());

      if (event.getPlayer() != null) {
        AthenaeumNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), packet);
      } else {
        AthenaeumNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
      }
    });
  }

  private StageSync() {
  }
}
