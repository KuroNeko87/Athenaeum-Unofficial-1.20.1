/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Coordinate transformations between block-local space (0..1 inside the block cell, world axes) and canonical zone
 * space (the same cell, drawn for a NORTH-facing block). Rotation is about the vertical axis through the cell centre;
 * Y is unchanged. Equivalent to 1.12 {@code InteractionRayTracer#rotate} (the trigonometric form, verified against
 * golden values in {@code InteractionHarness}), written with exact quarter turns so no floating-point noise is added.
 *
 * <p>Used by hit detection on the server, by client outlines and (A4) by renderers, so all three agree.
 */
public final class ZoneSpace {

  /** Block-local position or point to canonical space for a block with the given horizontal facing. */
  public static Vec3 toCanonical(Vec3 local, Direction facing) {

    double x = local.x;
    double z = local.z;
    return switch (requireHorizontal(facing)) {
      case NORTH -> local;
      case SOUTH -> new Vec3(1 - x, local.y, 1 - z);
      case EAST -> new Vec3(z, local.y, 1 - x);
      case WEST -> new Vec3(1 - z, local.y, x);
      default -> throw new AssertionError();
    };
  }

  /** Inverse of {@link #toCanonical(Vec3, Direction)}. */
  public static Vec3 toLocal(Vec3 canonical, Direction facing) {

    double x = canonical.x;
    double z = canonical.z;
    return switch (requireHorizontal(facing)) {
      case NORTH -> canonical;
      case SOUTH -> new Vec3(1 - x, canonical.y, 1 - z);
      case EAST -> new Vec3(1 - z, canonical.y, x);
      case WEST -> new Vec3(z, canonical.y, 1 - x);
      default -> throw new AssertionError();
    };
  }

  /** Canonical bounds to block-local bounds (for outlines and rendering). */
  public static AABB toLocal(AABB canonical, Direction facing) {

    Vec3 a = toLocal(new Vec3(canonical.minX, canonical.minY, canonical.minZ), facing);
    Vec3 b = toLocal(new Vec3(canonical.maxX, canonical.maxY, canonical.maxZ), facing);
    return new AABB(a, b); // the AABB constructor orders min and max
  }

  /** A world (block-local) side to the canonical side. Vertical sides are unchanged. */
  public static Direction toCanonical(Direction side, Direction facing) {

    if (side.getAxis() == Direction.Axis.Y) {
      return side;
    }
    return switch (requireHorizontal(facing)) {
      case NORTH -> side;
      case SOUTH -> side.getOpposite();
      case EAST -> side.getCounterClockWise();
      case WEST -> side.getClockWise();
      default -> throw new AssertionError();
    };
  }

  /** Inverse of {@link #toCanonical(Direction, Direction)}. */
  public static Direction toLocal(Direction canonicalSide, Direction facing) {

    if (canonicalSide.getAxis() == Direction.Axis.Y) {
      return canonicalSide;
    }
    return switch (requireHorizontal(facing)) {
      case NORTH -> canonicalSide;
      case SOUTH -> canonicalSide.getOpposite();
      case EAST -> canonicalSide.getClockWise();
      case WEST -> canonicalSide.getCounterClockWise();
      default -> throw new AssertionError();
    };
  }

  /**
   * The rotation about the vertical axis through the block centre, in degrees, that renders canonical content for a
   * block with this facing (1.12 {@code TESRInteractable}: NORTH 0, EAST −90, SOUTH −180, WEST −270). Rotating a point
   * by it equals {@link #toLocal(Vec3, Direction)} (checked in {@code InteractionHarness}).
   */
  public static float renderYawDegrees(Direction facing) {

    return switch (requireHorizontal(facing)) {
      case NORTH -> 0;
      case EAST -> -90;
      case SOUTH -> -180;
      case WEST -> -270;
      default -> throw new AssertionError();
    };
  }

  private static Direction requireHorizontal(Direction facing) {

    if (facing.getAxis() == Direction.Axis.Y) {
      throw new IllegalArgumentException("interaction facing must be horizontal (D-A28), got " + facing);
    }
    return facing;
  }

  private ZoneSpace() {
  }
}
