/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client;

import com.kuroneko87.athenaeum.AthenaeumClientConfig;
import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.Interactions;
import com.kuroneko87.athenaeum.api.interaction.ZoneHit;
import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.List;

/**
 * Client outline of the zone under the crosshair (1.12's per-slot boxes). The zone is {@link Interactions#pick}: the
 * highest-ranked eligible zone for a main-hand right click (with {@code show_all_zone_bounds}, every crossed zone in green), computed by the same code the server uses, so the outline
 * marks where a click starts. A server-side PASS fall-through is not predicted (no client simulation). Pure geometry:
 * no network traffic; allocations only while an interactable block is targeted. Switched off by the client option
 * {@code interaction.show_zone_outlines}, in which case the vanilla block outline is drawn.
 */
public final class ZoneOutlineRenderer {

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener(ZoneOutlineRenderer::onHighlight);
  }

  private static void onHighlight(RenderHighlightEvent.Block event) {

    if (!AthenaeumClientConfig.showZoneOutlines()) {
      return;
    }
    Minecraft minecraft = Minecraft.getInstance();

    if (minecraft.level == null || minecraft.player == null) {
      return;
    }
    BlockPos pos = event.getTarget().getBlockPos();
    BlockEntity be = minecraft.level.getBlockEntity(pos);

    if (!(be instanceof Interactable interactable)) {
      return;
    }
    Vec3 eye = minecraft.player.getEyePosition(event.getPartialTick());
    List<ZoneHit> hits = Interactions.trace(minecraft.level, pos, eye, event.getTarget().getLocation(),
        InteractionHand.MAIN_HAND, InteractionType.USE);

    if (hits.isEmpty()) {
      return;
    }
    Vec3 camera = event.getCamera().getPosition();
    Direction facing = interactable.interactionFacing(be.getBlockState());
    VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
    LevelRenderer.renderLineBox(event.getPoseStack(), lines, box(hits.get(0), facing, pos, camera), 0, 0, 0, 0.4f);

    if (AthenaeumClientConfig.showAllZoneBounds()) { // 1.12 SHOW_INTERACTION_BOUNDS: every zone the ray crosses, green
      for (ZoneHit zoneHit : hits) {
        LevelRenderer.renderLineBox(event.getPoseStack(), lines, box(zoneHit, facing, pos, camera), 0, 1, 0, 1);
      }
    }
    event.setCanceled(true);
  }

  private static AABB box(ZoneHit hit, Direction facing, BlockPos pos, Vec3 camera) {

    return ZoneSpace.toLocal(hit.zone().bounds(), facing)
        .move(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z)
        .inflate(0.002);
  }

  private ZoneOutlineRenderer() {
  }
}
