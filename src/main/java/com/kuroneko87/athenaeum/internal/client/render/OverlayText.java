/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.joml.Matrix4f;

/**
 * Quantity text drawn on top of everything, as 1.12 did (white digit seen through blocks, on a translucent black box;
 * since A6.5 the box is depth-tested in front of the item, AKI-19).
 *
 * <p>Drawn from a block-entity renderer, see-through text does not write depth, so items flushed later in the same
 * frame overwrote it (run 20261205-015953: only the row above the apple survived). Renderers therefore queue the text
 * with its pose, and it is drawn after the level ({@code AFTER_WEATHER}) through its own batch. The pose is relative to
 * the camera of the same frame, so it stays valid. Pooled matrices; no allocation per frame once warm.
 */
public final class OverlayText {

  private static final int MAX = 64;
  private static final Matrix4f[] POSES = new Matrix4f[MAX];
  private static final String[] TEXTS = new String[MAX];
  private static final int[] BACKGROUNDS = new int[MAX];
  private static int size;
  private static final Matrix4f SCRATCH = new Matrix4f();
  /** In text units (the queued poses are scaled by 0.0125): 16 units = 0.2 block towards the camera. */
  private static final float TOWARDS_VIEWER = -16f;

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener(OverlayText::onStage);
  }

  /** Queues {@code text}, centred on the pose's origin (already billboarded and scaled). Render thread only. */
  public static void add(PoseStack pose, String text, int background) {

    if (size == MAX) {
      return;
    }
    if (POSES[size] == null) {
      POSES[size] = new Matrix4f();
    }
    POSES[size].set(pose.last().pose());
    TEXTS[size] = text;
    BACKGROUNDS[size] = background;
    size++;
  }

  private static void onStage(RenderLevelStageEvent event) {

    if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || size == 0) {
      return;
    }
    Minecraft minecraft = Minecraft.getInstance();
    Font font = minecraft.font;
    MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
    // The queued poses already contain the camera rotation (they come from the block-entity pass, where the model-view
    // matrix is identity). At AFTER_WEATHER vanilla has the view rotation on the model-view stack, which applied it a
    // second time (run 20261205-022025: the text floated above the block). Draw with an identity model-view.
    buffers.endBatch(); // nothing of the level stays pending behind the text
    PoseStack modelView = RenderSystem.getModelViewStack();
    modelView.pushPose();
    modelView.setIdentity();
    RenderSystem.applyModelViewMatrix();

    for (int i = 0; i < size; i++) {
      String text = TEXTS[i];
      float x = -font.width(text) / 2f;
      // 1.12: white digit, visible through blocks
      font.drawInBatch(text, x, 0, 0xFFFFFFFF, false, POSES[i], buffers, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
      // and a depth-written copy a little towards the viewer (vanilla name-tag technique) that also carries the translucent
      // box: see-through text writes no depth, and part of the stored item still ended up over the box (AKI-19, run
      // 20261205-023845). Drawn here, nearer than the item and depth-tested, the box stays whole; it is no longer seen
      // through other blocks (the digit still is).
      SCRATCH.set(POSES[i]).translate(0, 0, TOWARDS_VIEWER);
      font.drawInBatch(text, x, 0, 0xFFFFFFFF, false, SCRATCH, buffers, Font.DisplayMode.NORMAL, BACKGROUNDS[i], LightTexture.FULL_BRIGHT);
      TEXTS[i] = null;
    }
    size = 0;
    buffers.endBatch();
    modelView.popPose();
    RenderSystem.applyModelViewMatrix();
  }

  private OverlayText() {
  }
}
