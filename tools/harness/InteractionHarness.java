/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.interaction.ZoneHit;
import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import com.kuroneko87.athenaeum.internal.interaction.ZoneTracer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

/**
 * A3.1 geometry checks without a Minecraft bootstrap: ZoneSpace against the 1.12 trigonometric rotation (golden
 * values), inverses, side mapping, the Pyrotech rack shapes, hit detection, deterministic ordering, eligibility
 * filters, degenerate rays and builder validation. Run: java -cp <classes>:<mc classpath> InteractionHarness
 */
public class InteractionHarness {
  static int pass, fail;
  static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL " + name); } }
  static void expectThrow(String name, Runnable r) { try { r.run(); check(name + " (no exception)", false); } catch (RuntimeException e) { pass++; } }
  static boolean near(Vec3 a, Vec3 b) { return a.distanceToSqr(b) < 1e-20; }
  static boolean near(AABB a, AABB b) { return Math.abs(a.minX - b.minX) + Math.abs(a.minY - b.minY) + Math.abs(a.minZ - b.minZ) + Math.abs(a.maxX - b.maxX) + Math.abs(a.maxY - b.maxY) + Math.abs(a.maxZ - b.maxZ) < 1e-12; }

  /** athenaeum-1.12 InteractionRayTracer#rotate, verbatim arithmetic. */
  static Vec3 legacyRotate(Vec3 vec, Direction f) {
    double ang = switch (f) { case NORTH -> 0; case EAST -> Math.PI + Math.PI / 2.0; case SOUTH -> Math.PI; case WEST -> Math.PI / 2.0; default -> throw new IllegalArgumentException(); };
    double sin = Math.sin(ang), cos = Math.cos(ang);
    return new Vec3(0.5 + (vec.x - 0.5) * cos - (vec.z - 0.5) * sin, vec.y, 0.5 + (vec.x - 0.5) * sin + (vec.z - 0.5) * cos);
  }

  static InteractionZone<BlockEntity> z(String id, InteractionZone.Builder<BlockEntity> b) { return b.build(c -> InteractionResult.SUCCESS); }
  static InteractionZone.Builder<BlockEntity> zb(String id) { return InteractionZone.builder(id); }
  @SafeVarargs static InteractionLayout<BlockEntity> layout(InteractionZone<BlockEntity>... zones) { var b = InteractionLayout.builder(BlockEntity.class); for (var zz : zones) b.add(zz); return b.build(); }
  static String first(List<ZoneHit> hits) { return hits.isEmpty() ? "none" : hits.get(0).zone().id(); }
  static String ids(List<ZoneHit> hits) { StringBuilder s = new StringBuilder(); for (ZoneHit h : hits) s.append(h.zone().id()).append(','); return s.toString(); }
  /** Trace in canonical NORTH terms at the origin: eye at (x,y,-2) looking +z at (x,y,0). */
  static List<ZoneHit> front(InteractionLayout<?> l, double x, double y, InteractionHand hand, InteractionType type) {
    return ZoneTracer.trace(l, BlockPos.ZERO, Direction.NORTH, new Vec3(x, y, -2), new Vec3(x, y, 0), hand, type);
  }

  public static void main(String[] a) {
    Random r = new Random(1234);
    Direction[] H = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    // 1. ZoneSpace == 1.12 rotation, and inverses
    for (Direction f : H) {
      boolean golden = true, inverse = true;
      for (int i = 0; i < 500; i++) {
        Vec3 p = new Vec3(r.nextDouble() * 4 - 1.5, r.nextDouble() * 3 - 1, r.nextDouble() * 4 - 1.5);
        Vec3 c = ZoneSpace.toCanonical(p, f);
        if (c.distanceToSqr(legacyRotate(p, f)) > 1e-24) golden = false;
        if (!near(ZoneSpace.toLocal(c, f), p)) inverse = false;
      }
      check("1.12 rotation equivalence " + f, golden);
      check("toLocal inverts toCanonical " + f, inverse);
      for (Direction s : Direction.values()) {
        Direction cs = ZoneSpace.toCanonical(s, f);
        check("side inverse " + f + "/" + s, ZoneSpace.toLocal(cs, f) == s);
        Vec3 worldFaceCentre = new Vec3(0.5 + 0.5 * s.getStepX(), 0.5 + 0.5 * s.getStepY(), 0.5 + 0.5 * s.getStepZ());
        Vec3 canonFaceCentre = new Vec3(0.5 + 0.5 * cs.getStepX(), 0.5 + 0.5 * cs.getStepY(), 0.5 + 0.5 * cs.getStepZ());
        check("side mapping agrees with point mapping " + f + "/" + s, near(ZoneSpace.toCanonical(worldFaceCentre, f), canonFaceCentre));
      }
    }
    expectThrow("vertical facing refused (point)", () -> ZoneSpace.toCanonical(Vec3.ZERO, Direction.UP));
    expectThrow("vertical facing refused (side)", () -> ZoneSpace.toLocal(Direction.NORTH, Direction.DOWN));

    // 2. Canonical rack box rotates onto Pyrotech's four hand-written shapes (CrudeDryingRackBlock)
    AABB rack = new AABB(0, 11 / 16.0, 0, 1, 1, 5 / 16.0);
    check("rack NORTH", near(ZoneSpace.toLocal(rack, Direction.NORTH), new AABB(0, 11 / 16.0, 0, 1, 1, 5 / 16.0)));
    check("rack EAST", near(ZoneSpace.toLocal(rack, Direction.EAST), new AABB(11 / 16.0, 11 / 16.0, 0, 1, 1, 1)));
    check("rack SOUTH", near(ZoneSpace.toLocal(rack, Direction.SOUTH), new AABB(0, 11 / 16.0, 11 / 16.0, 1, 1, 1)));
    check("rack WEST", near(ZoneSpace.toLocal(rack, Direction.WEST), new AABB(0, 11 / 16.0, 0, 5 / 16.0, 1, 1)));

    // 3. Builder: pixels, defaults, validation
    InteractionZone<BlockEntity> px = z("px", zb("px").pixels(0, 11, 0, 16, 16, 5));
    check("pixels == box/16", near(px.bounds(), rack));
    check("default: main hand only", px.allowsHand(InteractionHand.MAIN_HAND) && !px.allowsHand(InteractionHand.OFF_HAND));
    check("default: all sides, all types, priority 0, enabled", px.allowsSide(Direction.UP) && px.allowsType(InteractionType.SCROLL_DOWN) && px.priority() == 0 && px.isEnabled());
    expectThrow("blank id", () -> InteractionZone.builder(" "));
    expectThrow("NaN bound", () -> zb("n").box(0, 0, 0, Double.NaN, 1, 1));
    expectThrow("min >= max", () -> zb("m").box(0, 0, 0.5, 1, 1, 0.5));
    expectThrow("no bounds", () -> zb("nb").build(c -> InteractionResult.PASS));
    expectThrow("duplicate id", () -> layout(z("d", zb("d").box(0, 0, 0, 1, 1, 1)), z("d", zb("d").box(0, 0, 0, 1, 1, 1))));
    InteractionZone<BlockEntity> shared = z("s", zb("s").box(0, 0, 0, 1, 1, 1));
    layout(shared);
    expectThrow("zone reused in a second layout", () -> layout(shared));

    // 4. Hit detection and ordering
    var quad = layout(z("x0y0", zb("x0y0").pixels(0, 0, 0, 8, 8, 4)), z("x1y0", zb("x1y0").pixels(8, 0, 0, 16, 8, 4)),
        z("x0y1", zb("x0y1").pixels(0, 8, 0, 8, 16, 4)), z("x1y1", zb("x1y1").pixels(8, 8, 0, 16, 16, 4)));
    check("quadrant x0y0", first(front(quad, 0.25, 0.25, InteractionHand.MAIN_HAND, InteractionType.USE)).equals("x0y0"));
    check("quadrant x1y1", first(front(quad, 0.75, 0.75, InteractionHand.MAIN_HAND, InteractionType.USE)).equals("x1y1"));
    check("hit point is the zone entry", near(front(quad, 0.25, 0.25, InteractionHand.MAIN_HAND, InteractionType.USE).get(0).canonicalPoint(), new Vec3(0.25, 0.25, 0)));
    check("entry side is canonical NORTH", front(quad, 0.25, 0.25, InteractionHand.MAIN_HAND, InteractionType.USE).get(0).canonicalSide() == Direction.NORTH);
    for (Direction f : H) {
      BlockPos pos = new BlockPos(10, 64, -7);
      Vec3 hitLocal = ZoneSpace.toLocal(new Vec3(0.75, 0.25, 0), f);
      Vec3 out = Vec3.atLowerCornerOf(ZoneSpace.toLocal(Direction.NORTH, f).getNormal()).scale(2);
      Vec3 hit = hitLocal.add(pos.getX(), pos.getY(), pos.getZ());
      List<ZoneHit> hits = ZoneTracer.trace(quad, pos, f, hit.add(out), hit, InteractionHand.MAIN_HAND, InteractionType.USE);
      check("world-space trace " + f + " -> x1y0", first(hits).equals("x1y0"));
    }
    var overlap = layout(z("near", zb("near").box(0, 0, 0, 1, 1, 0.5)), z("far_high", zb("far_high").box(0, 0, 0.5, 1, 1, 1).priority(5)));
    check("priority beats distance", ids(front(overlap, 0.5, 0.5, InteractionHand.MAIN_HAND, InteractionType.USE)).equals("far_high,near,"));
    var nearest = layout(z("far", zb("far").box(0, 0, 0.5, 1, 1, 1)), z("near", zb("near").box(0, 0, 0, 1, 1, 0.5)));
    check("equal priority: nearer first", ids(front(nearest, 0.5, 0.5, InteractionHand.MAIN_HAND, InteractionType.USE)).equals("near,far,"));
    var twins = layout(z("b", zb("b").box(0, 0, 0, 1, 1, 1)), z("a", zb("a").box(0, 0, 0, 1, 1, 1)), z("c", zb("c").box(0, 0, 0, 1, 1, 1)));
    check("equal priority and distance: declaration order", ids(front(twins, 0.5, 0.5, InteractionHand.MAIN_HAND, InteractionType.USE)).equals("b,a,c,"));
    var noise = layout(z("p", zb("p").box(0, 0, 1e-13, 1, 1, 1)), z("q", zb("q").box(0, 0, 0, 1, 1, 1)));
    check("floating-point noise below 1e-9 does not reorder", ids(front(noise, 0.3, 0.7, InteractionHand.MAIN_HAND, InteractionType.USE)).equals("p,q,"));
    boolean stable = true;
    for (int i = 0; i < 200; i++) {
      double x = 0.05 + 0.9 * r.nextDouble(), y = 0.05 + 0.9 * r.nextDouble();
      if (!ids(front(twins, x, y, InteractionHand.MAIN_HAND, InteractionType.USE)).equals("b,a,c,")) stable = false;
    }
    check("ordering stable over 200 rays", stable);

    // 5. Eligibility
    var filtered = layout(z("off", zb("off").box(0, 0, 0, 1, 1, 1).hands(InteractionHand.OFF_HAND)),
        z("scroll", zb("scroll").box(0, 0, 0, 1, 1, 1).types(InteractionType.SCROLL_UP, InteractionType.SCROLL_DOWN)),
        z("top", zb("top").box(0, 0, 0, 1, 1, 1).sides(Direction.UP)),
        z("off_state", zb("off_state").box(0, 0, 0, 1, 1, 1).enabledWhen(() -> false)));
    check("hand filter", ids(front(filtered, 0.5, 0.5, InteractionHand.OFF_HAND, InteractionType.USE)).equals("off,"));
    check("type filter", ids(front(filtered, 0.5, 0.5, InteractionHand.MAIN_HAND, InteractionType.SCROLL_UP)).equals("scroll,"));
    check("side filter + disabled zone skipped", front(filtered, 0.5, 0.5, InteractionHand.MAIN_HAND, InteractionType.USE).isEmpty());
    check("side filter accepts the top", ids(ZoneTracer.trace(filtered, BlockPos.ZERO, Direction.NORTH, new Vec3(0.5, 3, 0.5), new Vec3(0.5, 1, 0.5), InteractionHand.MAIN_HAND, InteractionType.USE)).equals("top,"));

    // 6. Degenerate and unusual rays
    check("zero-length ray", ZoneTracer.trace(quad, BlockPos.ZERO, Direction.NORTH, new Vec3(0.2, 0.2, 0), new Vec3(0.2, 0.2, 0), InteractionHand.MAIN_HAND, InteractionType.USE).isEmpty());
    check("NaN ray", ZoneTracer.trace(quad, BlockPos.ZERO, Direction.NORTH, new Vec3(Double.NaN, 0, 0), new Vec3(0.2, 0.2, 0), InteractionHand.MAIN_HAND, InteractionType.USE).isEmpty());
    check("ray starting inside the zone still hits (1.12 extension)", first(ZoneTracer.trace(quad, BlockPos.ZERO, Direction.NORTH, new Vec3(0.25, 0.25, 0.1), new Vec3(0.25, 0.25, 0.2), InteractionHand.MAIN_HAND, InteractionType.USE)).equals("x0y0"));
    check("miss: ray beside the block", front(quad, 1.5, 0.5, InteractionHand.MAIN_HAND, InteractionType.USE).isEmpty());

    // 7. The tracer's slab clip agrees with vanilla AABB#clip (point and entry side) on random boxes and rays
    int agree = 0, compared = 0, hitsSeen = 0;
    for (int i = 0; i < 5000; i++) {
      double x0 = r.nextDouble() * 0.9, y0 = r.nextDouble() * 0.9, z0 = r.nextDouble() * 0.9;
      AABB box = new AABB(x0, y0, z0, x0 + 0.05 + r.nextDouble() * (1 - x0 - 0.05), y0 + 0.05 + r.nextDouble() * (1 - y0 - 0.05), z0 + 0.05 + r.nextDouble() * (1 - z0 - 0.05));
      var one = layout(z("z", zb("z").box(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)));
      Vec3 from = new Vec3(r.nextDouble() * 8 - 3.5, r.nextDouble() * 8 - 3.5, r.nextDouble() * 8 - 3.5);
      Vec3 through = new Vec3(r.nextDouble(), r.nextDouble(), r.nextDouble());
      List<ZoneHit> mine = ZoneTracer.trace(one, BlockPos.ZERO, Direction.NORTH, from, through, InteractionHand.MAIN_HAND, InteractionType.USE);
      Vec3 d = through.subtract(from); double len = d.length(); Vec3 g = d.scale(2 / len);
      var vanilla = AABB.clip(List.of(box), from.subtract(g), through.add(g), BlockPos.ZERO);
      compared++;
      boolean vHit = vanilla != null && vanilla.getType() != net.minecraft.world.phys.HitResult.Type.MISS;
      if (vHit) hitsSeen++;
      if (mine.isEmpty() != !vHit) { if (fail < 20) System.out.println("clip mismatch (hit/miss) " + box + " " + from + " -> " + through); continue; }
      if (!vHit || (mine.get(0).canonicalPoint().distanceToSqr(vanilla.getLocation()) < 1e-12 && mine.get(0).canonicalSide() == vanilla.getDirection())) agree++;
      else if (fail < 20) System.out.println("clip mismatch (point/side) " + mine.get(0).canonicalPoint() + "/" + mine.get(0).canonicalSide() + " vs " + vanilla.getLocation() + "/" + vanilla.getDirection());
    }
    check("slab clip == vanilla AABB#clip on " + compared + " random rays (" + hitsSeen + " hits)", agree == compared && hitsSeen > 500);

    // 8. Scroll request wire format (A3.3): round trip, including values the server must reject later
    Vec3[] points = {new Vec3(10.5, 64.25, -7.75), new Vec3(Double.NaN, 1, 2), new Vec3(1, Double.POSITIVE_INFINITY, -0.0), new Vec3(-3.0E7, 320, 3.0E7)};
    for (Vec3 p : points) {
      for (boolean up : new boolean[]{true, false}) {
        var packet = new com.kuroneko87.athenaeum.internal.network.ScrollInteractionPacket(new BlockPos(-29_999_999, -64, 29_999_999), up, p);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        packet.encode(buf);
        var back = com.kuroneko87.athenaeum.internal.network.ScrollInteractionPacket.decode(buf);
        boolean same = back.pos().equals(packet.pos()) && back.up() == up && Double.compare(back.hit().x, p.x) == 0
            && Double.compare(back.hit().y, p.y) == 0 && Double.compare(back.hit().z, p.z) == 0 && buf.readableBytes() == 0;
        check("scroll packet round trip " + p + " up=" + up, same);
      }
    }
    expectThrow("truncated scroll packet is refused by the decoder", () -> com.kuroneko87.athenaeum.internal.network.ScrollInteractionPacket.decode(
        new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(new byte[]{1, 2, 3}))));

    System.out.println("InteractionHarness PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
