/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * One click zone (1.12 {@code IInteraction} + {@code InteractionBase}).
 *
 * <p><b>Coordinate convention.</b> Bounds are in <i>normalized canonical block space</i>: {@code 0..1} on every axis
 * of the block cell, drawn for a block facing NORTH. {@link Interactable#interactionFacing} rotates them onto the
 * world ({@link ZoneSpace}). {@link Builder#pixels} accepts the familiar 0..16 pixel coordinates of
 * {@code Block.box}. Sides ({@link Builder#sides}) are canonical too: NORTH is the face a NORTH-facing block shows
 * towards {@code -z}.
 *
 * <p>Defaults match 1.12: every side, the main hand only, every {@link InteractionType}, priority 0, always enabled.
 *
 * @param <T> the block entity type that owns the layout
 */
public final class InteractionZone<T extends BlockEntity> {

  private final String id;
  private final AABB bounds;
  private final Set<Direction> sides;
  private final Set<InteractionHand> hands;
  private final Set<InteractionType> types;
  private final int priority;
  private final BooleanSupplier enabled;
  private final Interaction<T> interaction;
  private int index = -1;

  private InteractionZone(Builder<T> builder, Interaction<T> interaction) {

    this.id = builder.id;
    this.bounds = builder.bounds;
    this.sides = Set.copyOf(builder.sides);
    this.hands = Set.copyOf(builder.hands);
    this.types = Set.copyOf(builder.types);
    this.priority = builder.priority;
    this.enabled = builder.enabled;
    this.interaction = interaction;
  }

  /**
   * @param id unique within the layout; appears in {@link InteractionEvent} and logs
   * @return a builder with the 1.12 defaults (all sides, main hand, all types, priority 0, enabled)
   */
  public static <T extends BlockEntity> Builder<T> builder(String id) {

    return new Builder<>(id);
  }

  /** Unique within its layout; reported in {@link InteractionEvent} and logs. */
  public String id() {

    return this.id;
  }

  /** Normalized canonical bounds (NORTH facing, 0..1). */
  public AABB bounds() {

    return this.bounds;
  }

  /**
   * @param canonicalSide the clicked face in canonical (NORTH-facing) space
   * @return whether the zone reacts to clicks on that face
   */
  public boolean allowsSide(Direction canonicalSide) {

    return this.sides.contains(canonicalSide);
  }

  /** @return whether the zone reacts to that hand */
  public boolean allowsHand(InteractionHand hand) {

    return this.hands.contains(hand);
  }

  /** @return whether the zone reacts to that kind of interaction */
  public boolean allowsType(InteractionType type) {

    return this.types.contains(type);
  }

  /** Higher runs first; ties are broken by distance along the ray, then by declaration order. */
  public int priority() {

    return this.priority;
  }

  /** @return the current {@code enabledWhen} value; evaluated on both sides, so it must read synced state only */
  public boolean isEnabled() {

    return this.enabled.getAsBoolean();
  }

  /** @return the action Athenaeum runs on the server when this zone is chosen */
  public Interaction<T> interaction() {

    return this.interaction;
  }

  /** Declaration order within the layout (the final tie-breaker). */
  public int index() {

    return this.index;
  }

  void assignIndex(int index) {

    if (this.index != -1) {
      throw new IllegalStateException("zone '" + this.id + "' is already part of a layout");
    }
    this.index = index;
  }

  @Override
  public String toString() {

    return "InteractionZone[" + this.id + "]";
  }

  /** Configures one zone; bounds are required, everything else has the 1.12 default. */
  public static final class Builder<T extends BlockEntity> {

    private final String id;
    private AABB bounds;
    private Set<Direction> sides = EnumSet.allOf(Direction.class);
    private Set<InteractionHand> hands = EnumSet.of(InteractionHand.MAIN_HAND);
    private Set<InteractionType> types = EnumSet.allOf(InteractionType.class);
    private int priority;
    private BooleanSupplier enabled = () -> true;

    private Builder(String id) {

      if (id == null || id.isBlank()) {
        throw new IllegalArgumentException("zone id must not be blank");
      }
      this.id = id;
    }

    /** Bounds in normalized canonical coordinates (0..1 per axis). */
    public Builder<T> box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

      double[] v = {minX, minY, minZ, maxX, maxY, maxZ};
      for (double d : v) {
        if (!Double.isFinite(d)) {
          throw new IllegalArgumentException("zone '" + this.id + "': bounds must be finite");
        }
      }
      if (!(minX < maxX && minY < maxY && minZ < maxZ)) {
        throw new IllegalArgumentException("zone '" + this.id + "': min must be below max on every axis");
      }
      this.bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
      return this;
    }

    /** Bounds in 0..16 pixel coordinates, like {@code Block.box}. */
    public Builder<T> pixels(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

      return this.box(minX / 16, minY / 16, minZ / 16, maxX / 16, maxY / 16, maxZ / 16);
    }

    /** Canonical sides the zone can be clicked from (1.12 {@code allowInteractionWithSide}); default all. */
    public Builder<T> sides(Direction... sides) {

      this.sides = sides.length == 0 ? EnumSet.noneOf(Direction.class) : EnumSet.of(sides[0], sides);
      return this;
    }

    /** Hands that can use the zone; default main hand only (1.12). Scroll always uses the main hand. */
    public Builder<T> hands(InteractionHand... hands) {

      this.hands = hands.length == 0 ? EnumSet.noneOf(InteractionHand.class) : EnumSet.of(hands[0], hands);
      return this;
    }

    /** Interaction types the zone reacts to; default all. */
    public Builder<T> types(InteractionType... types) {

      this.types = types.length == 0 ? EnumSet.noneOf(InteractionType.class) : EnumSet.of(types[0], types);
      return this;
    }

    /**
     * Ranking among zones crossed by the same ray: higher first, then distance, then declaration order. Default 0.
     */
    public Builder<T> priority(int priority) {

      this.priority = priority;
      return this;
    }

    /**
     * Dynamic enablement (1.12 {@code isEnabled}). It must depend only on state both sides know (synced data):
     * the client evaluates it for outlines and fall-through decisions.
     */
    public Builder<T> enabledWhen(BooleanSupplier enabled) {

      this.enabled = Objects.requireNonNull(enabled);
      return this;
    }

    /**
     * @param interaction the server-side action
     * @return the immutable zone
     * @throws IllegalStateException if no bounds were set
     */
    public InteractionZone<T> build(Interaction<T> interaction) {

      if (this.bounds == null) {
        throw new IllegalStateException("zone '" + this.id + "' has no bounds");
      }
      return new InteractionZone<>(this, Objects.requireNonNull(interaction, "interaction"));
    }
  }
}
