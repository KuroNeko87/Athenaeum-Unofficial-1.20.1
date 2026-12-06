/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.interaction;

import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.interaction.ZoneHit;
import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Hit detection: which zones of a layout a ray crosses, ranked by {@link ZoneOrdering}. Pure geometry plus the
 * zones' eligibility filters (enabled, hand, type, side); no level access and no mutation. Shared by server execution,
 * client fall-through decisions and client outlines, so all three agree. Allocates only for zones actually hit.
 */
public final class ZoneTracer {

  /**
   * 1.12 extends the ray by two blocks at both ends so rays that start inside the block still find the zones.
   */
  private static final double EXTENSION = 2.0;

  private static final Direction.Axis[] AXES = {Direction.Axis.X, Direction.Axis.Y, Direction.Axis.Z};

  /**
   * @param layout  the zones
   * @param pos     block position
   * @param facing  horizontal interaction facing
   * @param from    ray origin, world coordinates (the eye)
   * @param through a point the ray passes through, world coordinates (the hit point)
   * @param hand    acting hand
   * @param type    interaction type
   * @return eligible zones crossed by the ray, best first; empty if none or the ray is degenerate
   */
  public static List<ZoneHit> trace(InteractionLayout<?> layout, BlockPos pos, Direction facing, Vec3 from, Vec3 through,
                                    InteractionHand hand, InteractionType type) {

    Vec3 start = ZoneSpace.toCanonical(from.subtract(pos.getX(), pos.getY(), pos.getZ()), facing);
    Vec3 end = ZoneSpace.toCanonical(through.subtract(pos.getX(), pos.getY(), pos.getZ()), facing);
    double dx = end.x - start.x;
    double dy = end.y - start.y;
    double dz = end.z - start.z;
    double length = Math.sqrt(dx * dx + dy * dy + dz * dz);

    if (!(length > 1.0E-7) || !Double.isFinite(length)) {
      return List.of();
    }
    double scale = EXTENSION / length;
    double sx = start.x - dx * scale;
    double sy = start.y - dy * scale;
    double sz = start.z - dz * scale;
    double total = length + 2 * EXTENSION;
    dx *= total / length;
    dy *= total / length;
    dz *= total / length;

    double[] origin = {sx, sy, sz};
    double[] dir = {dx, dy, dz};
    List<ZoneOrdering.Ranked> ranked = null;

    for (InteractionZone<?> zone : layout.zones()) {

      if (!zone.allowsHand(hand) || !zone.allowsType(type) || !zone.isEnabled()) {
        continue;
      }
      AABB b = zone.bounds();
      // slab method: entry parameter and the face crossed last on entry
      double tEnter = Double.NEGATIVE_INFINITY;
      double tExit = Double.POSITIVE_INFINITY;
      Direction side = null;

      boolean miss = false;

      for (int axis = 0; axis < 3 && !miss; axis++) {

        double lo = b.min(AXES[axis]);
        double hi = b.max(AXES[axis]);

        if (dir[axis] == 0) {
          miss = origin[axis] < lo || origin[axis] > hi;
          continue;
        }
        double t1 = (lo - origin[axis]) / dir[axis];
        double t2 = (hi - origin[axis]) / dir[axis];
        double near = Math.min(t1, t2);
        double far = Math.max(t1, t2);

        if (near > tEnter) {
          tEnter = near;
          side = entrySide(axis, dir[axis]);
        }
        tExit = Math.min(tExit, far);
      }
      // starting inside a zone is not an entry (vanilla AABB#clip behaves the same)
      if (miss || side == null || tEnter < 0 || tEnter > 1 || tEnter > tExit || !zone.allowsSide(side)) {
        continue;
      }
      Vec3 point = new Vec3(sx + dx * tEnter, sy + dy * tEnter, sz + dz * tEnter);

      if (ranked == null) {
        ranked = new ArrayList<>(4);
      }
      ranked.add(ZoneOrdering.Ranked.of(new ZoneHit(zone, point, side), tEnter * total));
    }
    return ranked == null ? List.of() : ZoneOrdering.sort(ranked);
  }

  private static Direction entrySide(int axis, double direction) {

    return switch (axis) {
      case 0 -> direction > 0 ? Direction.WEST : Direction.EAST;
      case 1 -> direction > 0 ? Direction.DOWN : Direction.UP;
      default -> direction > 0 ? Direction.NORTH : Direction.SOUTH;
    };
  }

  private ZoneTracer() {
  }
}
