/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client;

import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.Interactions;
import com.kuroneko87.athenaeum.internal.network.AthenaeumNetwork;
import com.kuroneko87.athenaeum.internal.network.ScrollInteractionPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Client input for interactions: sneak + mouse wheel over a zone that reacts to scrolling sends one request and
 * cancels the wheel event (no hotbar change), as in 1.12. Nothing is simulated: the server decides and syncs.
 */
public final class ClientInteractionEvents {

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener(ClientInteractionEvents::onScroll);
  }

  private static void onScroll(InputEvent.MouseScrollingEvent event) {

    double delta = event.getScrollDelta();

    if (delta == 0) {
      return;
    }
    Minecraft minecraft = Minecraft.getInstance();
    LocalPlayer player = minecraft.player;

    if (player == null || minecraft.level == null || minecraft.screen != null || !player.isShiftKeyDown() || player.isSpectator()) {
      return;
    }
    if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
      return;
    }
    InteractionType type = delta > 0 ? InteractionType.SCROLL_UP : InteractionType.SCROLL_DOWN;

    if (Interactions.trace(minecraft.level, hit.getBlockPos(), player.getEyePosition(), hit.getLocation(),
        InteractionHand.MAIN_HAND, type).isEmpty()) {
      return;
    }
    AthenaeumNetwork.CHANNEL.sendToServer(new ScrollInteractionPacket(hit.getBlockPos(), type == InteractionType.SCROLL_UP, hit.getLocation()));
    event.setCanceled(true);
  }

  private ClientInteractionEvents() {
  }
}
