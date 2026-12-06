/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.capability;

import net.minecraft.core.Direction;

/**
 * A block face relative to the block's horizontal facing, so capability rules follow the block when it is placed or
 * rotated.
 *
 * <ul>
 *   <li>{@link #FRONT} is the facing direction, {@link #BACK} its opposite.</li>
 *   <li>{@link #RIGHT} is the facing rotated 90° clockwise seen from above ({@link Direction#getClockWise()}),
 *       {@link #LEFT} counter-clockwise.</li>
 *   <li>{@link #TOP} and {@link #BOTTOM} are always up and down.</li>
 * </ul>
 * Only horizontal facings are supported; a vertical facing is treated as {@link Direction#NORTH}.
 */
public enum RelativeSide {

  /** The face the block looks towards (its facing). */
  FRONT,
  /** The face opposite the front. */
  BACK,
  /** The face counter-clockwise of the front, seen from above. */
  LEFT,
  /** The face clockwise of the front, seen from above. */
  RIGHT,
  /** Always {@link Direction#UP}. */
  TOP,
  /** Always {@link Direction#DOWN}. */
  BOTTOM;

  /**
   * @param facing the block's facing (vertical facings count as north)
   * @param side   an absolute face
   * @return that face relative to the facing
   */
  public static RelativeSide of(Direction facing, Direction side) {

    Direction front = horizontal(facing);

    if (side == Direction.UP) {
      return TOP;
    }
    if (side == Direction.DOWN) {
      return BOTTOM;
    }
    if (side == front) {
      return FRONT;
    }
    if (side == front.getOpposite()) {
      return BACK;
    }
    return side == front.getClockWise() ? RIGHT : LEFT;
  }

  /**
   * @param facing the block's facing (vertical facings count as north)
   * @return the absolute face this relative side is on
   */
  public Direction toAbsolute(Direction facing) {

    Direction front = horizontal(facing);

    return switch (this) {
      case FRONT -> front;
      case BACK -> front.getOpposite();
      case RIGHT -> front.getClockWise();
      case LEFT -> front.getCounterClockWise();
      case TOP -> Direction.UP;
      case BOTTOM -> Direction.DOWN;
    };
  }

  private static Direction horizontal(Direction facing) {

    return facing == null || facing.getAxis() == Direction.Axis.Y ? Direction.NORTH : facing;
  }
}
