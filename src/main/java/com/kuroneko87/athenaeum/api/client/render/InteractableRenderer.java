/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.client.render;

import com.kuroneko87.athenaeum.AthenaeumClientConfig;
import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.Interaction;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.interaction.Interactions;
import com.kuroneko87.athenaeum.api.interaction.ZoneHit;
import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.EntityRenderersEvent;
import org.joml.Quaternionf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The generic renderer for every {@link Interactable} block entity (1.12 {@code TESRInteractable}; D-A33). Devices do not
 * subclass it: register it for a block entity type ({@link #register}) and give the zones' interactions renderers
 * ({@link ZoneRenderers}).
 *
 * <ul>
 *   <li>The pose is rotated about the block centre by {@link ZoneSpace#renderYawDegrees} (the A3 orientation
 *       convention), so zone renderers draw in canonical NORTH space.</li>
 *   <li><b>Solid pass</b>, every frame: every zone's renderer.</li>
 *   <li><b>Targeted block only</b> (the crosshair's block): if {@link Interactable#canInteractClientHint} allows it, the
 *       ghost pass over {@link Interactions#trace} (A3 order, first renderer that draws wins; while sneaking only
 *       renderers that opt in), and the quantity text of every zone while sneaking or with
 *       {@code always_show_quantities}.</li>
 * </ul>
 * Reads only synced client state; sends nothing. No allocation on the per-frame path except the targeted block's trace.
 *
 * <p><b>Drawing more than the zones</b> (a fluid surface, a lid): compose, do not subclass. Write your own
 * {@code BlockEntityRenderer}, hold an {@code InteractableRenderer} created with the same context and call its
 * {@code render} from yours. A subclass that overrides {@code render} and calls {@code super.render} compiles in a
 * development workspace but fails in another mod's build against the published (reobfuscated) jar, because the Minecraft
 * method's name differs there.
 *
 * @param <T> the block entity type
 */
public class InteractableRenderer<T extends BlockEntity & Interactable> implements BlockEntityRenderer<T> {

  private static final Logger LOGGER = LoggerFactory.getLogger("Athenaeum/render");
  private static final Map<Direction, Quaternionf> FACING_ROTATION = new EnumMap<>(Direction.class);
  private static boolean hintFailureLogged;

  static {
    for (Direction facing : Direction.Plane.HORIZONTAL) {
      FACING_ROTATION.put(facing, Axis.YP.rotationDegrees(ZoneSpace.renderYawDegrees(facing)));
    }
  }

  /** Created by Forge's renderer registration ({@link #register}); the context is not needed. */
  public InteractableRenderer(BlockEntityRendererProvider.Context context) {
  }

  /** Registers this renderer for {@code type}; call from a client-only {@code RegisterRenderers} listener. */
  public static <T extends BlockEntity & Interactable> void register(EntityRenderersEvent.RegisterRenderers event, BlockEntityType<T> type) {

    event.registerBlockEntityRenderer(type, InteractableRenderer::new);
  }

  @Override
  public void render(T be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {

    InteractionLayout<?> layout = be.interactionLayout();
    List<? extends InteractionZone<?>> zones = layout.zones();

    if (zones.isEmpty()) {
      return;
    }
    Direction facing = be.interactionFacing(be.getBlockState());
    pose.pushPose();
    pose.translate(0.5, 0, 0.5);
    pose.mulPose(FACING_ROTATION.get(facing));
    pose.translate(-0.5, 0, -0.5);

    for (InteractionZone<?> zone : zones) {
      renderer(zone).renderSolid(zone.interaction(), be, pose, buffers, light, overlay);
    }
    Minecraft minecraft = Minecraft.getInstance();
    LocalPlayer player = minecraft.player;

    if (player != null && minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
        && hit.getBlockPos().equals(be.getBlockPos()) && hint(be, player)) {
      this.renderTargeted(be, pose, buffers, light, overlay, zones, facing, player, hit, partialTick);
    }
    pose.popPose();
  }

  private void renderTargeted(T be, PoseStack pose, MultiBufferSource buffers, int light, int overlay, List<? extends InteractionZone<?>> zones,
                              Direction facing, LocalPlayer player, BlockHitResult hit, float partialTick) {

    boolean sneaking = player.isShiftKeyDown();
    ItemStack held = player.getMainHandItem();

    for (ZoneHit zoneHit : Interactions.trace(be.getLevel(), be.getBlockPos(), player.getEyePosition(partialTick), hit.getLocation(),
        InteractionHand.MAIN_HAND, InteractionType.USE)) {
      ZoneRenderer<Interaction<?>> renderer = renderer(zoneHit.zone());

      if ((!sneaking || renderer.ghostWhileSneaking())
          && renderer.renderGhost(zoneHit.zone().interaction(), be, pose, buffers, light, overlay, held, sneaking)) {
        break;
      }
    }
    if (sneaking || AthenaeumClientConfig.alwaysShowQuantities()) {
      float yaw = ZoneSpace.renderYawDegrees(facing);

      for (InteractionZone<?> zone : zones) {
        renderer(zone).renderText(zone.interaction(), be, pose, buffers, Minecraft.getInstance().gameRenderer.getMainCamera(), yaw);
      }
    }
  }

  private static ZoneRenderer<Interaction<?>> renderer(InteractionZone<?> zone) {

    return ZoneRenderers.resolve(zone.interaction().getClass());
  }

  /** Advisory, display-only permission (D-A38): any failure hides the hints instead of breaking rendering. */
  private static boolean hint(Interactable be, LocalPlayer player) {

    try {
      return be.canInteractClientHint(player);

    } catch (RuntimeException e) {
      if (!hintFailureLogged) {
        hintFailureLogged = true;
        LOGGER.warn("canInteractClientHint failed for {}; interaction hints hidden", be.getClass().getName(), e);
      }
      return false;
    }
  }
}
