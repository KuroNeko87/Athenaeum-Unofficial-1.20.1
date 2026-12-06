/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.network;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.internal.interaction.ScrollRequests;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Supplier;

/**
 * Athenaeum's own channel. Protocol versions must match exactly; Athenaeum is required on both sides.
 */
@ApiStatus.Internal
public final class AthenaeumNetwork {

  /** "3" since A5.2 (stage requirement sync); "2" since A3.3 (server-bound scroll requests). */
  public static final String PROTOCOL = "3";

  public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
      new ResourceLocation(Athenaeum.MOD_ID, "main"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

  private static boolean registered;

  public static synchronized void register() {

    if (registered) {
      return;
    }
    registered = true;
    CHANNEL.messageBuilder(BlockEntityDataPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(BlockEntityDataPacket::encode)
        .decoder(BlockEntityDataPacket::decode)
        .consumerMainThread(AthenaeumNetwork::handleBlockEntityData)
        .add();
    CHANNEL.messageBuilder(com.kuroneko87.athenaeum.internal.stage.StageRequirementsPacket.class, 2, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(com.kuroneko87.athenaeum.internal.stage.StageRequirementsPacket::encode)
        .decoder(com.kuroneko87.athenaeum.internal.stage.StageRequirementsPacket::decode)
        .consumerMainThread((packet, context) -> com.kuroneko87.athenaeum.internal.stage.ClientStageRequirements.replace(packet.states()))
        .add();
    CHANNEL.messageBuilder(ScrollInteractionPacket.class, 1, NetworkDirection.PLAY_TO_SERVER)
        .encoder(ScrollInteractionPacket::encode)
        .decoder(ScrollInteractionPacket::decode)
        .consumerMainThread(AthenaeumNetwork::handleScroll)
        .add();
  }

  private static void handleBlockEntityData(BlockEntityDataPacket packet, Supplier<NetworkEvent.Context> context) {

    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
        com.kuroneko87.athenaeum.internal.client.ClientSyncHandler.apply(packet));
  }

  private static void handleScroll(ScrollInteractionPacket packet, Supplier<NetworkEvent.Context> context) {

    ServerPlayer sender = context.get().getSender();

    if (sender != null) {
      ScrollRequests.handle(sender, packet);
    }
  }

  private AthenaeumNetwork() {
  }
}
