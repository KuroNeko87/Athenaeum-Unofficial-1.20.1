/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * Render types for the ghost pass (D-A34). Both use the block atlas (item and block models), the entity-translucent
 * shader, no culling, no depth writes (the ghost never hides what is behind it) and the normal depth test.
 * <ul>
 *   <li><b>Additive</b> (default, 1.12 fidelity): blend src alpha, one; vertex alpha 0.2.</li>
 *   <li><b>Translucent</b> (fallback for shader packs): ordinary translucency; vertex alpha 0.45.</li>
 * </ul>
 * State isolation: blending is enabled in the render type's setup and restored to the default blend function and
 * "disabled" in its clear, exactly like vanilla's own transparency states; nothing else global is touched. Extends
 * {@link RenderType} only to reach the protected state shards; never instantiated.
 */
public final class GhostRenderTypes extends RenderType {

  /**
   * 1.12 set {@code GlStateManager.color(1, 1, 1, 0.2f)}, but its item renderer wrote per-vertex colours with alpha 1,
   * which replace the GL colour, so the ghost was added at full strength (athenaeum-1.12 {@code RenderHelper#renderQuads},
   * alpha argument 1 from {@code InteractionRenderers#renderItemModelCustom}). 0.2 was too faint to see (A4 manual
   * session, check 2).
   */
  public static final float ADDITIVE_ALPHA = 1.0f;
  public static final float TRANSLUCENT_ALPHA = 0.45f;

  private static final TransparencyStateShard GHOST_ADDITIVE = new TransparencyStateShard("athenaeum_ghost_additive", () -> {
    RenderSystem.enableBlend();
    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
  }, () -> {
    RenderSystem.disableBlend();
    RenderSystem.defaultBlendFunc();
  });

  public static final RenderType ADDITIVE = create("athenaeum_ghost_additive", GHOST_ADDITIVE);
  public static final RenderType TRANSLUCENT = create("athenaeum_ghost_translucent", TRANSLUCENT_TRANSPARENCY);

  private static RenderType create(String name, TransparencyStateShard transparency) {

    return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
        CompositeState.builder()
            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
            .setTextureState(new TextureStateShard(InventoryMenu.BLOCK_ATLAS, false, false))
            .setTransparencyState(transparency)
            .setCullState(NO_CULL)
            .setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY)
            .setWriteMaskState(COLOR_WRITE)
            .createCompositeState(false));
  }

  private GhostRenderTypes() {

    super("unused", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 0, false, false, () -> { }, () -> { });
  }
}
