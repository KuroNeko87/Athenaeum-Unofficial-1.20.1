/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.api.interaction.InteractionEvent;
import net.minecraft.core.BlockPos;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Records {@link InteractionEvent}s at a watched position and cancels the one for a chosen zone. GameTests run on the
 * server thread and every interaction call completes synchronously, so a test sets the watch, makes its call and
 * clears it in the same step: no other test can observe it.
 */
@Mod.EventBusSubscriber(modid = com.kuroneko87.athenaeum.testmod.AthenaeumTestMod.MOD_ID)
public final class InteractionTestEvents {

  private static BlockPos watched;
  private static String cancelZone;
  public static final List<InteractionEvent> SEEN = new ArrayList<>();

  public static void watch(BlockPos pos, String zoneToCancel) {

    watched = pos;
    cancelZone = zoneToCancel;
    SEEN.clear();
  }

  public static void clear() {

    watched = null;
    cancelZone = null;
  }

  @SubscribeEvent
  public static void on(InteractionEvent event) {

    if (watched == null || !watched.equals(event.getPos())) {
      return;
    }
    SEEN.add(event);

    if (event.getZone().id().equals(cancelZone)) {
      event.setCanceled(true);
    }
  }

  private InteractionTestEvents() {
  }
}
