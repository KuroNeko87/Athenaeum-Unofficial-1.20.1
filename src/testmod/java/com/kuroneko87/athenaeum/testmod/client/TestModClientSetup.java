/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.client;

import com.kuroneko87.athenaeum.api.client.render.InteractableRenderer;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-only registrations of the test mod: the generic interactable renderer for the A4 display shelf (one line per
 * block entity type, no renderer class).
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TestModClientSetup {

  @SubscribeEvent
  public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {

    InteractableRenderer.register(event, AthenaeumTestMod.DISPLAY_SHELF_BLOCK_ENTITY.get());
  }

  private TestModClientSetup() {
  }
}
