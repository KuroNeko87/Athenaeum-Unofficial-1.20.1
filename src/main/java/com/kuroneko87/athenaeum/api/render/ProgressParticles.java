/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.render;

import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Recipe-progress particles (1.12 {@code ParticleHelper.spawnProgressParticlesClient}): {@code HAPPY_VILLAGER}, each at
 * the point plus a uniform offset in ±range per axis, with a Gaussian velocity of σ 0.02 per axis. Points and ranges are
 * canonical (NORTH facing) and rotated with {@link ZoneSpace}, the convention zones and renderers share.
 *
 * <p>Client-side only by construction: on a server level this does nothing, and no packet is ever sent. Call it from a
 * client ticker driven by synced state.
 */
public final class ProgressParticles {

  /**
   * Spawns {@code count} particles around the canonical point; does nothing on a server level.
   *
   * @param facing         the device's horizontal facing (rotates the point and the ranges)
   * @param canonicalPoint centre in canonical block space (0..1, NORTH facing)
   * @param canonicalRange half-extent of the uniform offset per canonical axis
   */
  public static void spawn(Level level, BlockPos pos, Direction facing, Vec3 canonicalPoint, Vec3 canonicalRange, int count) {

    if (!level.isClientSide()) {
      return;
    }
    Vec3 point = worldPoint(pos, facing, canonicalPoint);
    Vec3 range = worldRange(facing, canonicalRange);
    RandomSource random = level.getRandom();

    for (int i = 0; i < count; i++) {
      double vx = random.nextGaussian() * 0.02;
      double vy = random.nextGaussian() * 0.02;
      double vz = random.nextGaussian() * 0.02;
      level.addParticle(ParticleTypes.HAPPY_VILLAGER,
          point.x + (random.nextFloat() * 2 - 1) * range.x,
          point.y + (random.nextFloat() * 2 - 1) * range.y,
          point.z + (random.nextFloat() * 2 - 1) * range.z,
          vx, vy, vz);
    }
  }

  /** The canonical point in world coordinates for a block at {@code pos} with the given facing. */
  public static Vec3 worldPoint(BlockPos pos, Direction facing, Vec3 canonicalPoint) {

    return ZoneSpace.toLocal(canonicalPoint, facing).add(pos.getX(), pos.getY(), pos.getZ());
  }

  /** Canonical per-axis ranges in world axes (a quarter turn swaps X and Z). */
  public static Vec3 worldRange(Direction facing, Vec3 canonicalRange) {

    return facing.getAxis() == Direction.Axis.X ? new Vec3(canonicalRange.z, canonicalRange.y, canonicalRange.x) : canonicalRange;
  }

  private ProgressParticles() {
  }
}
