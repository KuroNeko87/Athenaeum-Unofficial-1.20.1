/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.client.render;

import com.kuroneko87.athenaeum.api.interaction.Interaction;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.ApiStatus;

/**
 * Client rendering for one kind of {@link Interaction} (1.12 {@code IInteractionRenderer}). Called by
 * {@link InteractableRenderer} with the pose already rotated into canonical NORTH space for the block's facing (A3
 * convention). Implementations must leave the pose stack balanced and must not change global render state outside
 * a render type's setup/clear; draw through the given buffer source.
 *
 * @param <I> the interaction type
 *
 * <p><b>Framework callback:</b> the client renderer calls it every frame; implement, do not call.
 * <p><b>Experimental</b> (D-A56): no downstream consumer uses this yet; it may change in a minor release once its first
 * consumer shapes it.
 */
@ApiStatus.Experimental
public interface ZoneRenderer<I extends Interaction<?>> {

  /** Draws the zone's contents (1.12 solid pass). Every frame, for every zone with this renderer. */
  void renderSolid(I interaction, BlockEntity blockEntity, PoseStack pose, MultiBufferSource buffers, int light, int overlay);

  /**
   * Draws the ghost for the targeted block only (1.12 additive pass). Zones are tried in A3 order; the first that returns
   * true ends the pass.
   */
  default boolean renderGhost(I interaction, BlockEntity blockEntity, PoseStack pose, MultiBufferSource buffers, int light,
                              int overlay, ItemStack held, boolean sneaking) {

    return false;
  }

  /** Whether {@link #renderGhost} is also tried while the player sneaks (1.12 {@code forceRenderAdditivePassWhileSneaking}). */
  default boolean ghostWhileSneaking() {

    return false;
  }

  /**
   * Draws quantity text for the targeted block when quantities are shown (sneaking or the client option).
   *
   * @param facingYaw the yaw (degrees) the pose is rotated by for the block's facing; undo it to billboard towards the camera
   */
  default void renderText(I interaction, BlockEntity blockEntity, PoseStack pose, MultiBufferSource buffers, Camera camera, float facingYaw) {
  }

  /** Draws nothing; used for interactions without a renderer. */
  ZoneRenderer<Interaction<?>> NONE = (interaction, blockEntity, pose, buffers, light, overlay) -> { };
}
