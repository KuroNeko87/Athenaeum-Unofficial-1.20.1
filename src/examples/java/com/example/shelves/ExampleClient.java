/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.kuroneko87.athenaeum.api.client.render.InteractableRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// region:renderer
/** Client only: Athenaeum's renderer draws the stored items, the held-item preview, the outline and the quantity. */
@Mod.EventBusSubscriber(modid = ExampleShelves.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ExampleClient {

  @SubscribeEvent
  public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {

    InteractableRenderer.register(event, ExampleShelves.SHELF_BLOCK_ENTITY.get());
  }

  private ExampleClient() {
  }
}
// endregion:renderer
