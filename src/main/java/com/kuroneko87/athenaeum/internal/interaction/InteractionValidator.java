/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.interaction;

import com.kuroneko87.athenaeum.api.interaction.Interactable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side checks of an interaction request, independent of what the client claims. Used for right clicks (after
 * vanilla's own packet checks, as defence in depth) and for scroll requests (A3.3), so both paths share one rule set.
 */
public final class InteractionValidator {

  /** Vanilla's tolerance for a use-packet hit point around the block centre. */
  private static final double CUBE_TOLERANCE = 1.0000001;

  /** Forge's reach padding for block interactions. */
  private static final double REACH_PADDING = 1.5;

  /** Distance the obstruction ray continues past the claimed hit point so it reaches the block's surface. */
  private static final double SURFACE_EPSILON = 0.01;

  public enum Rejection {
    NO_TARGET,
    WRONG_BLOCK,
    PLAYER_STATE,
    PERMISSION,
    REACH,
    HIT_OUTSIDE_BLOCK,
    OBSTRUCTED
  }

  /**
   * The live interactable block entity at {@code pos} whose block is {@code state}'s block, or {@code null}.
   */
  @Nullable
  public static BlockEntity target(ServerLevel level, BlockPos pos, BlockState state) {

    if (!level.isLoaded(pos)) {
      return null;
    }
    BlockEntity be = level.getBlockEntity(pos);

    if (!(be instanceof Interactable) || be.isRemoved()) {
      return null;
    }
    BlockState live = level.getBlockState(pos);
    return live.getBlock() == state.getBlock() && be.getBlockState().getBlock() == state.getBlock() ? be : null;
  }

  /**
   * Checks the player and the claimed hit point against the server's view: alive, not a spectator, allowed to interact
   * at {@code pos} ({@code Level#mayInteract}: spawn protection, world border), within reach, hit point finite and
   * inside the block's cube, and nothing between the player's eyes and the hit point.
   *
   * @return {@code null} when the request is acceptable
   */
  @Nullable
  public static Rejection check(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 hit) {

    if (!player.isAlive() || player.isSpectator() || player.level() != level) {
      return Rejection.PLAYER_STATE;
    }
    if (!level.mayInteract(player, pos)) {
      return Rejection.PERMISSION;
    }
    if (!player.canReach(pos, REACH_PADDING)) {
      return Rejection.REACH;
    }
    if (!Double.isFinite(hit.x) || !Double.isFinite(hit.y) || !Double.isFinite(hit.z)) {
      return Rejection.HIT_OUTSIDE_BLOCK;
    }
    Vec3 centre = Vec3.atCenterOf(pos);

    if (Math.abs(hit.x - centre.x) >= CUBE_TOLERANCE || Math.abs(hit.y - centre.y) >= CUBE_TOLERANCE
        || Math.abs(hit.z - centre.z) >= CUBE_TOLERANCE) {
      return Rejection.HIT_OUTSIDE_BLOCK;
    }
    Vec3 eye = player.getEyePosition();
    Vec3 delta = hit.subtract(eye);
    double length = delta.length();

    if (length > 1.0E-7) {
      Vec3 target = hit.add(delta.scale(SURFACE_EPSILON / length));
      BlockHitResult clip = level.clip(new ClipContext(eye, target, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

      if (clip.getType() != HitResult.Type.BLOCK || !clip.getBlockPos().equals(pos)) {
        return Rejection.OBSTRUCTED;
      }
    }
    return null;
  }

  private InteractionValidator() {
  }
}
