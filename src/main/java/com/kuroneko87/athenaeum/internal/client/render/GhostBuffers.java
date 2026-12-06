/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.ForgeRenderTypes;

import java.util.Set;

/**
 * A buffer source that redirects an item's draw calls into a ghost render type and scales vertex alpha. Only render
 * types known to sample the block atlas (vanilla item/block sheets and Forge's layered item types) are redirected;
 * anything else (custom item renderers with their own textures, enchantment glint) is skipped, so a ghost never shows a
 * wrong texture. Reused per frame by the renderer (render thread only); no allocation per draw.
 */
public final class GhostBuffers implements MultiBufferSource {

  private static Set<RenderType> atlasTypes;

  private MultiBufferSource target;
  private RenderType ghost;
  private final AlphaVertexConsumer consumer = new AlphaVertexConsumer();

  public GhostBuffers wrap(MultiBufferSource target, RenderType ghost, float alpha) {

    this.target = target;
    this.ghost = ghost;
    this.consumer.alpha = alpha;
    return this;
  }

  @Override
  public VertexConsumer getBuffer(RenderType type) {

    if (!atlasTypes().contains(type)) {
      return NoopVertexConsumer.INSTANCE;
    }
    this.consumer.delegate = this.target.getBuffer(this.ghost);
    return this.consumer;
  }

  private static Set<RenderType> atlasTypes() {

    if (atlasTypes == null) {
      atlasTypes = Set.of(Sheets.solidBlockSheet(), Sheets.cutoutBlockSheet(), Sheets.translucentItemSheet(), Sheets.translucentCullBlockSheet(),
          RenderType.solid(), RenderType.cutout(), RenderType.cutoutMipped(), RenderType.translucent(),
          ForgeRenderTypes.getItemLayeredSolid(InventoryMenu.BLOCK_ATLAS), ForgeRenderTypes.getItemLayeredCutout(InventoryMenu.BLOCK_ATLAS),
          ForgeRenderTypes.getItemLayeredCutoutMipped(InventoryMenu.BLOCK_ATLAS), ForgeRenderTypes.getItemLayeredTranslucent(InventoryMenu.BLOCK_ATLAS),
          ForgeRenderTypes.getUnsortedTranslucent(InventoryMenu.BLOCK_ATLAS), ForgeRenderTypes.getUnlitTranslucent(InventoryMenu.BLOCK_ATLAS));
    }
    return atlasTypes;
  }

  /** Delegates everything, multiplying alpha. */
  static final class AlphaVertexConsumer implements VertexConsumer {

    VertexConsumer delegate;
    float alpha = 1;

    @Override
    public VertexConsumer vertex(double x, double y, double z) {

      this.delegate.vertex(x, y, z);
      return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {

      this.delegate.color(r, g, b, (int) (a * this.alpha));
      return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {

      this.delegate.uv(u, v);
      return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {

      this.delegate.overlayCoords(u, v);
      return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {

      this.delegate.uv2(u, v);
      return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {

      this.delegate.normal(x, y, z);
      return this;
    }

    @Override
    public void endVertex() {

      this.delegate.endVertex();
    }

    @Override
    public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                       float nx, float ny, float nz) {

      this.delegate.vertex(x, y, z, r, g, b, a * this.alpha, u, v, overlay, light, nx, ny, nz);
    }

    @Override
    public void defaultColor(int r, int g, int b, int a) {

      this.delegate.defaultColor(r, g, b, (int) (a * this.alpha));
    }

    @Override
    public void unsetDefaultColor() {

      this.delegate.unsetDefaultColor();
    }
  }

  /** Swallows vertices for render types the ghost does not support. */
  static final class NoopVertexConsumer implements VertexConsumer {

    static final NoopVertexConsumer INSTANCE = new NoopVertexConsumer();

    @Override
    public VertexConsumer vertex(double x, double y, double z) {

      return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {

      return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {

      return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {

      return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {

      return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {

      return this;
    }

    @Override
    public void endVertex() {
    }

    @Override
    public void defaultColor(int r, int g, int b, int a) {
    }

    @Override
    public void unsetDefaultColor() {
    }
  }
}
