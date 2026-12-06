/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.render;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/**
 * An immutable placement for rendering: translate, then rotate, then scale (1.12 {@code Transform}, applied in the
 * same order as {@code InteractionRenderers.setupItemTransforms}). Coordinates are canonical block space (0..1, NORTH
 * facing), the convention of A3's {@code InteractionZone} and {@code ZoneSpace}; renderers rotate by the device's
 * facing first.
 *
 * <p>Builders return new instances: {@code Transform.translate(0.5, 0.5, 0.15).scale(0.75)}. Rotations compose in
 * call order (1.12 {@code Transform.rotate(Quaternion[])}). No mutable JOML object is ever exposed: the getters copy into
 * a caller-supplied destination, so a renderer can reuse its own scratch objects and nothing can modify a transform.
 */
public final class Transform {

  /** No translation, no rotation, scale 1; the start of every builder chain. */
  public static final Transform IDENTITY = new Transform(0, 0, 0, new Quaternionf(), 1, 1, 1);

  private final float tx;
  private final float ty;
  private final float tz;
  private final Quaternionf rotation; // never handed out
  private final float sx;
  private final float sy;
  private final float sz;

  private Transform(float tx, float ty, float tz, Quaternionfc rotation, float sx, float sy, float sz) {

    for (float f : new float[]{tx, ty, tz, rotation.x(), rotation.y(), rotation.z(), rotation.w(), sx, sy, sz}) {
      if (!Float.isFinite(f)) {
        throw new IllegalArgumentException("transform values must be finite");
      }
    }
    this.tx = tx;
    this.ty = ty;
    this.tz = tz;
    this.rotation = new Quaternionf(rotation);
    this.sx = sx;
    this.sy = sy;
    this.sz = sz;
  }

  /**
   * @return an unrotated, unscaled transform at the canonical point (x, y, z)
   * @throws IllegalArgumentException if a value is not finite
   */
  public static Transform translate(double x, double y, double z) {

    return IDENTITY.withTranslation(x, y, z);
  }

  /** @return a copy with the translation replaced (rotation and scale kept) */
  public Transform withTranslation(double x, double y, double z) {

    return new Transform((float) x, (float) y, (float) z, this.rotation, this.sx, this.sy, this.sz);
  }

  /** Adds a rotation of {@code degrees} about the axis (x, y, z), after the existing rotations. */
  public Transform rotate(double x, double y, double z, double degrees) {

    Quaternionf added = new Quaternionf().fromAxisAngleRad((float) x, (float) y, (float) z, (float) Math.toRadians(degrees));
    return new Transform(this.tx, this.ty, this.tz, new Quaternionf(this.rotation).mul(added), this.sx, this.sy, this.sz);
  }

  /** @return a copy with all three scale factors <b>replaced</b> by {@code uniform} (not multiplied) */
  public Transform scale(double uniform) {

    return this.scale(uniform, uniform, uniform);
  }

  /** @return a copy with the scale factors <b>replaced</b> (not multiplied) */
  public Transform scale(double x, double y, double z) {

    return new Transform(this.tx, this.ty, this.tz, this.rotation, (float) x, (float) y, (float) z);
  }

  /** @return the canonical X translation */
  public float translationX() {

    return this.tx;
  }

  /** @return the canonical Y translation */
  public float translationY() {

    return this.ty;
  }

  /** @return the canonical Z translation */
  public float translationZ() {

    return this.tz;
  }

  /** @return the X scale factor */
  public float scaleX() {

    return this.sx;
  }

  /** @return the Y scale factor */
  public float scaleY() {

    return this.sy;
  }

  /** @return the Z scale factor */
  public float scaleZ() {

    return this.sz;
  }

  /** Copies the rotation into {@code dest} and returns it. */
  public Quaternionf rotation(Quaternionf dest) {

    return dest.set(this.rotation);
  }

  /** @return whether the rotation differs from identity (renderers may skip the rotation step otherwise) */
  public boolean hasRotation() {

    return this.rotation.x() != 0 || this.rotation.y() != 0 || this.rotation.z() != 0;
  }

  /** Writes translate·rotate·scale into {@code dest} (replacing its contents) and returns it. */
  public Matrix4f matrix(Matrix4f dest) {

    return dest.translationRotateScale(this.tx, this.ty, this.tz, this.rotation.x(), this.rotation.y(), this.rotation.z(),
        this.rotation.w(), this.sx, this.sy, this.sz);
  }

  /** The translation as a new vector (convenience; not for per-frame use). */
  public Vector3f translation() {

    return new Vector3f(this.tx, this.ty, this.tz);
  }

  @Override
  public String toString() {

    return "Transform[t=(" + this.tx + ", " + this.ty + ", " + this.tz + ") r=" + this.rotation + " s=(" + this.sx + ", " + this.sy + ", " + this.sz + ")]";
  }
}
