/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
import com.kuroneko87.athenaeum.api.interaction.ZoneSpace;
import com.kuroneko87.athenaeum.api.render.ProgressParticles;
import com.kuroneko87.athenaeum.api.render.Transform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.Random;

/**
 * A4.1 checks without a Minecraft bootstrap: Transform order and immutability, the renderer's facing rotation against
 * A3's ZoneSpace (render, zones and outline agree), and the progress-particle points against the 1.12 values.
 * Run: java -cp <classes>:<mc classpath> RenderHarness
 */
public class RenderHarness {
  static class ParentInteraction implements com.kuroneko87.athenaeum.api.interaction.Interaction<net.minecraft.world.level.block.entity.BlockEntity> {
    public net.minecraft.world.InteractionResult interact(com.kuroneko87.athenaeum.api.interaction.InteractionContext<net.minecraft.world.level.block.entity.BlockEntity> c) { return null; } }
  static class ChildInteraction extends ParentInteraction { }
  static int pass, fail;
  static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL " + name); } }
  static void expectThrow(String name, Runnable r) { try { r.run(); check(name + " (no exception)", false); } catch (RuntimeException e) { pass++; } }
  static boolean near(Vec3 a, Vec3 b) { return a.distanceToSqr(b) < 1e-10; }
  static boolean near(Vector3f a, Vector3f b) { return a.distanceSquared(b) < 1e-10f; }

  public static void main(String[] args) {
    Random r = new Random(5);

    // 1. Transform = translate · rotate · scale (1.12 setupItemTransforms order)
    Transform t = Transform.translate(0.5, 0.5, 0.15).rotate(0, 1, 0, 30).rotate(1, 0, 0, 45).scale(0.75, 0.5, 2);
    Matrix4f m = t.matrix(new Matrix4f());
    Quaternionf q = new Quaternionf().rotateAxis((float) Math.toRadians(30), 0, 1, 0).rotateAxis((float) Math.toRadians(45), 1, 0, 0);
    boolean order = true;
    for (int i = 0; i < 100; i++) {
      Vector3f p = new Vector3f(r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1);
      Vector4f viaMatrix = m.transform(new Vector4f(p, 1));
      Vector3f stepwise = new Vector3f(p).mul(0.75f, 0.5f, 2f).rotate(q).add(0.5f, 0.5f, 0.15f);   // scale, then rotate, then translate (applied to the point)
      if (!near(new Vector3f(viaMatrix.x, viaMatrix.y, viaMatrix.z), stepwise)) order = false;
    }
    check("matrix = translate·rotate·scale, rotations composed in call order (1.12 multLocal)", order);
    check("IDENTITY is the identity", Transform.IDENTITY.matrix(new Matrix4f()).equals(new Matrix4f(), 1e-7f) && !Transform.IDENTITY.hasRotation());

    // 2. Immutability: builders return new instances; getters copy into the caller's objects
    Transform base = Transform.translate(1, 2, 3);
    Transform scaled = base.scale(4);
    check("builder returns a new instance, original unchanged", base != scaled && base.scaleX() == 1 && scaled.scaleX() == 4 && scaled.translationY() == 2);
    Quaternionf out = t.rotation(new Quaternionf());
    out.set(0, 0, 0, 1);
    check("modifying a returned quaternion does not change the transform", t.rotation(new Quaternionf()).equals(q, 1e-6f));
    Matrix4f mm = t.matrix(new Matrix4f());
    mm.identity();
    check("modifying a returned matrix does not change the transform", t.matrix(new Matrix4f()).equals(m, 1e-7f));
    Vector3f tr = t.translation();
    tr.set(9, 9, 9);
    check("modifying the translation copy does not change the transform", t.translationX() == 0.5f);
    // A6.2 (D-A50): scale replaces the factors, it does not multiply them; DisplayTransform.constant ignores the item
    Transform rescaled = Transform.translate(0.25, 0.5, 0.75).scale(2).scale(0.5, 0.25, 3);
    check("scale replaces earlier scale factors", rescaled.scaleX() == 0.5f && rescaled.scaleY() == 0.25f && rescaled.scaleZ() == 3f
        && rescaled.translationX() == 0.25f && rescaled.translationY() == 0.5f && rescaled.translationZ() == 0.75f);
    check("withTranslation keeps rotation and scale", base.rotate(0, 1, 0, 90).scale(2).withTranslation(0, 0, 0).hasRotation()
        && base.scale(2).withTranslation(0, 0, 0).scaleY() == 2f);
    com.kuroneko87.athenaeum.api.render.DisplayTransform constant = com.kuroneko87.athenaeum.api.render.DisplayTransform.constant(base);
    check("DisplayTransform.constant returns the same transform for any stack", constant.transform(null) == base);
    expectThrow("non-finite values refused", () -> Transform.translate(Double.NaN, 0, 0));
    expectThrow("non-finite scale refused", () -> Transform.IDENTITY.scale(Double.POSITIVE_INFINITY));

    // 3. Renderer facing rotation == ZoneSpace (A3): rotating about the block centre by renderYawDegrees equals toLocal
    for (Direction f : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
      Matrix4f rot = new Matrix4f().translation(0.5f, 0, 0.5f).rotateY((float) Math.toRadians(ZoneSpace.renderYawDegrees(f))).translate(-0.5f, 0, -0.5f);
      boolean same = true;
      for (int i = 0; i < 200; i++) {
        Vec3 p = new Vec3(r.nextDouble(), r.nextDouble(), r.nextDouble());
        Vector4f v = rot.transform(new Vector4f((float) p.x, (float) p.y, (float) p.z, 1));
        if (!near(new Vec3(v.x, v.y, v.z), ZoneSpace.toLocal(p, f))) same = false;
      }
      check("render rotation " + f + " (" + ZoneSpace.renderYawDegrees(f) + "°) equals ZoneSpace.toLocal", same);
    }
    check("render yaw values are 1.12's", ZoneSpace.renderYawDegrees(Direction.NORTH) == 0 && ZoneSpace.renderYawDegrees(Direction.EAST) == -90
        && ZoneSpace.renderYawDegrees(Direction.SOUTH) == -180 && ZoneSpace.renderYawDegrees(Direction.WEST) == -270);
    expectThrow("vertical facing refused", () -> ZoneSpace.renderYawDegrees(Direction.UP));

    // 4. Progress particles (crude drying rack values, TileDryingRackCrude#displayProgressParticles)
    BlockPos pos = new BlockPos(10, 64, -3);
    Vec3 point = new Vec3(0.5, 0.4, 0.25), range = new Vec3(0.125, 0.125, 0.0625);
    Vec3 base0 = new Vec3(10, 64, -3);
    check("NORTH point = 1.12 (0.5, 0.4, 0.125 + 0.125)", near(ProgressParticles.worldPoint(pos, Direction.NORTH, point), base0.add(0.5, 0.4, 0.25)));
    check("SOUTH point = 1.12 (0.5, 0.4, 0.875 - 0.125)", near(ProgressParticles.worldPoint(pos, Direction.SOUTH, point), base0.add(0.5, 0.4, 0.75)));
    check("WEST point = 1.12 (0.125 + 0.125, 0.4, 0.5)", near(ProgressParticles.worldPoint(pos, Direction.WEST, point), base0.add(0.25, 0.4, 0.5)));
    check("EAST point = rotation-consistent 0.75 (1.12 typo 0.70, Pyrotech D-31)", near(ProgressParticles.worldPoint(pos, Direction.EAST, point), base0.add(0.75, 0.4, 0.5)));
    check("NORTH/SOUTH ranges unchanged", near(ProgressParticles.worldRange(Direction.NORTH, range), range) && near(ProgressParticles.worldRange(Direction.SOUTH, range), range));
    check("EAST/WEST ranges swap X and Z (1.12: 0.0625, 0.125, 0.125)", near(ProgressParticles.worldRange(Direction.EAST, range), new Vec3(0.0625, 0.125, 0.125))
        && near(ProgressParticles.worldRange(Direction.WEST, range), new Vec3(0.0625, 0.125, 0.125)));

    // 5. Item-slot display rules (1.12 InteractionRenderer_ItemStack#renderAdditivePass, renderItemCount)
    for (boolean slotEmpty : new boolean[]{true, false}) for (boolean heldEmpty : new boolean[]{true, false})
      for (boolean valid : new boolean[]{true, false}) for (boolean sneak : new boolean[]{true, false}) {
        var g = com.kuroneko87.athenaeum.internal.client.render.SlotDisplayRules.ghost(slotEmpty, heldEmpty, valid, sneak);
        var expected = slotEmpty ? (!heldEmpty && valid ? "HELD_ITEM" : "NONE") : (heldEmpty || sneak ? "STORED_ITEM" : "NONE");
        check("ghost slotEmpty=" + slotEmpty + " heldEmpty=" + heldEmpty + " valid=" + valid + " sneak=" + sneak, g.name().equals(expected));
      }
    var rules = new Object() { boolean q(boolean s, boolean a, int c) { return com.kuroneko87.athenaeum.internal.client.render.SlotDisplayRules.showQuantity(s, a, c); } };
    check("quantity: hidden for 1 even when sneaking", !rules.q(true, true, 1));
    check("quantity: shown when sneaking", rules.q(true, false, 3));
    check("quantity: shown with the option", rules.q(false, true, 3));
    check("quantity: hidden otherwise", !rules.q(false, false, 64));

    // 6. Renderer lookup: exact class, nearest superclass, explicit override, none; cache cleared on register
    var parentRenderer = new com.kuroneko87.athenaeum.api.client.render.ZoneRenderer<ParentInteraction>() {
      public void renderSolid(ParentInteraction i, net.minecraft.world.level.block.entity.BlockEntity be, com.mojang.blaze3d.vertex.PoseStack p,
                              net.minecraft.client.renderer.MultiBufferSource b, int l, int o) { } };
    var childRenderer = new com.kuroneko87.athenaeum.api.client.render.ZoneRenderer<ChildInteraction>() {
      public void renderSolid(ChildInteraction i, net.minecraft.world.level.block.entity.BlockEntity be, com.mojang.blaze3d.vertex.PoseStack p,
                              net.minecraft.client.renderer.MultiBufferSource b, int l, int o) { } };
    check("unregistered class -> NONE", (Object) com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.resolve(ChildInteraction.class) == com.kuroneko87.athenaeum.api.client.render.ZoneRenderer.NONE);
    com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.register(ParentInteraction.class, parentRenderer);
    check("subclass reuses the nearest registered superclass (cache cleared on register)", (Object) com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.resolve(ChildInteraction.class) == parentRenderer);
    com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.register(ChildInteraction.class, childRenderer);
    check("an explicit registration wins over the parent's", (Object) com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.resolve(ChildInteraction.class) == childRenderer
        && (Object) com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.resolve(ParentInteraction.class) == parentRenderer);
    check("built in: ItemSlotInteraction has the item renderer", (Object) com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.resolve(com.kuroneko87.athenaeum.api.interaction.ItemSlotInteraction.class)
        == com.kuroneko87.athenaeum.internal.client.render.ItemSlotRenderer.INSTANCE);
    check("lambda interactions draw nothing unless registered", com.kuroneko87.athenaeum.api.client.render.ZoneRenderers.resolve(
        ((com.kuroneko87.athenaeum.api.interaction.Interaction<net.minecraft.world.level.block.entity.BlockEntity>) c -> null).getClass()) == com.kuroneko87.athenaeum.api.client.render.ZoneRenderer.NONE);

    System.out.println("RenderHarness PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
