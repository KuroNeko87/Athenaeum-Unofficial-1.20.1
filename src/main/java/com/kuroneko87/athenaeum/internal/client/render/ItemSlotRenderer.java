/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client.render;

import com.kuroneko87.athenaeum.AthenaeumClientConfig;
import com.kuroneko87.athenaeum.api.client.render.ZoneRenderer;
import com.kuroneko87.athenaeum.api.interaction.ItemSlotInteraction;
import com.kuroneko87.athenaeum.api.render.Transform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Built-in renderer for {@link ItemSlotInteraction} (1.12 {@code InteractionRenderers.ITEM_STACK}): the stored item at
 * the slot's {@link Transform} (vanilla {@code ItemRenderer#renderStatic}, display context NONE, the block's light), the
 * ghost of the held or stored item, and the quantity text. Render thread only; reuses its scratch objects.
 */
public final class ItemSlotRenderer implements ZoneRenderer<ItemSlotInteraction<?>> {

  public static final ItemSlotRenderer INSTANCE = new ItemSlotRenderer();

  private static final float TEXT_SCALE = 0.0125f;
  private static final int TEXT_BACKGROUND = 0x80000000;

  private final Quaternionf scratchRotation = new Quaternionf();
  private final GhostBuffers ghostBuffers = new GhostBuffers();

  @Override
  public void renderSolid(ItemSlotInteraction<?> slot, BlockEntity be, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {

    ItemStack stack = slot.displayedStack();

    if (stack.isEmpty() || !slot.hasDisplay()) {
      return;
    }
    this.renderItem(stack, slot.displayTransform(stack), be, pose, buffers, light);
  }

  @Override
  public boolean renderGhost(ItemSlotInteraction<?> slot, BlockEntity be, PoseStack pose, MultiBufferSource buffers, int light,
                             int overlay, ItemStack held, boolean sneaking) {

    if (!slot.hasDisplay()) {
      return false;
    }
    ItemStack stored = slot.displayedStack();
    ItemStack shown = switch (SlotDisplayRules.ghost(stored.isEmpty(), held.isEmpty(), slot.isValidForDisplay(held), sneaking)) {
      case HELD_ITEM -> held;
      case STORED_ITEM -> stored;
      case NONE -> ItemStack.EMPTY;
    };

    if (shown.isEmpty()) {
      return false;
    }
    boolean additive = AthenaeumClientConfig.ghostStyle() == AthenaeumClientConfig.GhostStyle.ADDITIVE;
    MultiBufferSource ghost = this.ghostBuffers.wrap(buffers, additive ? GhostRenderTypes.ADDITIVE : GhostRenderTypes.TRANSLUCENT,
        additive ? GhostRenderTypes.ADDITIVE_ALPHA : GhostRenderTypes.TRANSLUCENT_ALPHA);
    this.renderItem(shown, slot.displayTransform(shown), be, pose, ghost, light);
    return true;
  }

  @Override
  public boolean ghostWhileSneaking() {

    return true;
  }

  @Override
  public void renderText(ItemSlotInteraction<?> slot, BlockEntity be, PoseStack pose, MultiBufferSource buffers, Camera camera, float facingYaw) {

    ItemStack stack = slot.displayedStack();

    if (stack.isEmpty() || !slot.hasDisplay() || stack.getCount() <= 1) {
      return;
    }
    Transform transform = slot.displayTransform(stack);
    Vec3 offset = slot.textOffset();
    pose.pushPose();
    pose.translate(transform.translationX() + offset.x, transform.translationY() + offset.y, transform.translationZ() + offset.z);
    pose.mulPose(Axis.YP.rotationDegrees(-facingYaw));
    pose.mulPose(camera.rotation());
    pose.scale(-TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);
    OverlayText.add(pose, String.valueOf(stack.getCount()), TEXT_BACKGROUND); // drawn after the level, on top (see OverlayText)
    pose.popPose();
  }

  private void renderItem(ItemStack stack, Transform transform, BlockEntity be, PoseStack pose, MultiBufferSource buffers, int light) {

    pose.pushPose();
    pose.translate(transform.translationX(), transform.translationY(), transform.translationZ());

    if (transform.hasRotation()) {
      pose.mulPose(transform.rotation(this.scratchRotation));
    }
    pose.scale(transform.scaleX(), transform.scaleY(), transform.scaleZ());
    Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers,
        be.getLevel(), (int) be.getBlockPos().asLong());
    pose.popPose();
  }

  private ItemSlotRenderer() {
  }
}
