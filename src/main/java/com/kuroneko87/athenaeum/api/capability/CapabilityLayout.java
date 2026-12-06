/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.capability;

import net.minecraft.core.Direction;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * The item and fluid access a block entity offers per face, as data (no subclass overrides), so every consumer sees
 * the same rules.
 *
 * <h2>Resolution for a query on face {@code side}</h2>
 * <ol>
 *   <li>{@code side == null} (an <b>unsided</b> query): the {@code unsided} entry, or nothing. Forge treats a
 *       {@code null} side as "internal/any", and some mods use it for automation, so a layout never falls back to a
 *       sided entry here. Declare {@code unsided(ItemAccess.readOnly(...))} to let display mods read contents without
 *       giving automation a way around the face rules.</li>
 *   <li>An entry for the absolute {@link Direction}, if declared.</li>
 *   <li>Otherwise the entry for the {@link RelativeSide} derived from the block's current facing.</li>
 *   <li>Otherwise nothing: <b>a face without an entry exposes no capability.</b></li>
 * </ol>
 */
public final class CapabilityLayout {

  /**
   * A layout that exposes nothing on any face (the default for block entities without automation, e.g. Pyrotech's
   * drying racks).
   */
  public static final CapabilityLayout NONE = builder().build();

  private final Map<Direction, ItemAccess> itemsAbsolute;
  private final Map<RelativeSide, ItemAccess> itemsRelative;
  private final ItemAccess itemsUnsided;
  private final Map<Direction, FluidAccess> fluidsAbsolute;
  private final Map<RelativeSide, FluidAccess> fluidsRelative;
  private final FluidAccess fluidsUnsided;

  private CapabilityLayout(Builder builder) {

    this.itemsAbsolute = new EnumMap<>(builder.itemsAbsolute);
    this.itemsRelative = new EnumMap<>(builder.itemsRelative);
    this.itemsUnsided = builder.itemsUnsided;
    this.fluidsAbsolute = new EnumMap<>(builder.fluidsAbsolute);
    this.fluidsRelative = new EnumMap<>(builder.fluidsRelative);
    this.fluidsUnsided = builder.fluidsUnsided;
  }

  /** @return a new, empty builder; layouts are immutable once built and may be shared between block entities */
  public static Builder builder() {

    return new Builder();
  }

  /**
   * Resolves the item access for one query, in the order described on the class.
   *
   * @param side   the queried face, or {@code null} for an unsided query
   * @param facing the block's current facing (for {@link RelativeSide} entries)
   * @return the access, or {@code null} when that face exposes no item capability
   */
  public @Nullable ItemAccess items(@Nullable Direction side, Direction facing) {

    if (side == null) {
      return this.itemsUnsided;
    }
    ItemAccess absolute = this.itemsAbsolute.get(side);
    return absolute != null ? absolute : this.itemsRelative.get(RelativeSide.of(facing, side));
  }

  /**
   * Resolves the fluid access for one query, in the order described on the class.
   *
   * @param side   the queried face, or {@code null} for an unsided query
   * @param facing the block's current facing (for {@link RelativeSide} entries)
   * @return the access, or {@code null} when that face exposes no fluid capability
   */
  @ApiStatus.Experimental // FluidAccess is experimental (D-A56)
  public @Nullable FluidAccess fluids(@Nullable Direction side, Direction facing) {

    if (side == null) {
      return this.fluidsUnsided;
    }
    FluidAccess absolute = this.fluidsAbsolute.get(side);
    return absolute != null ? absolute : this.fluidsRelative.get(RelativeSide.of(facing, side));
  }

  /**
   * @return true when some face depends on the block's facing (such capabilities are recreated on rotation)
   */
  public boolean orientationDependent() {

    return !this.itemsRelative.isEmpty() || !this.fluidsRelative.isEmpty();
  }

  /**
   * Collects the per-face entries. A later call for the same face replaces the earlier one; absolute faces win over
   * relative ones at query time.
   */
  public static final class Builder {

    private final Map<Direction, ItemAccess> itemsAbsolute = new EnumMap<>(Direction.class);
    private final Map<RelativeSide, ItemAccess> itemsRelative = new EnumMap<>(RelativeSide.class);
    private ItemAccess itemsUnsided;
    private final Map<Direction, FluidAccess> fluidsAbsolute = new EnumMap<>(Direction.class);
    private final Map<RelativeSide, FluidAccess> fluidsRelative = new EnumMap<>(RelativeSide.class);
    private FluidAccess fluidsUnsided;

    /** Item access on a fixed world face, whatever the block's facing. */
    public Builder items(Direction side, ItemAccess access) {

      this.itemsAbsolute.put(side, access);
      return this;
    }

    /**
     * Item access on a face relative to the block's facing; makes the layout orientation-dependent (capabilities are
     * recreated when the block turns).
     */
    public Builder items(RelativeSide side, ItemAccess access) {

      this.itemsRelative.put(side, access);
      return this;
    }

    /**
     * Item access for {@code null}-side queries only (never a fallback for faces); typically
     * {@link ItemAccess#readOnly} for display mods.
     */
    public Builder unsidedItems(ItemAccess access) {

      this.itemsUnsided = access;
      return this;
    }

    /** Fluid access on a fixed world face, whatever the block's facing. */
    @ApiStatus.Experimental // FluidAccess is experimental (D-A56)
    public Builder fluids(Direction side, FluidAccess access) {

      this.fluidsAbsolute.put(side, access);
      return this;
    }

    /** Fluid access on a face relative to the block's facing; makes the layout orientation-dependent. */
    @ApiStatus.Experimental // FluidAccess is experimental (D-A56)
    public Builder fluids(RelativeSide side, FluidAccess access) {

      this.fluidsRelative.put(side, access);
      return this;
    }

    /** Fluid access for {@code null}-side queries only (never a fallback for faces). */
    @ApiStatus.Experimental // FluidAccess is experimental (D-A56)
    public Builder unsidedFluids(FluidAccess access) {

      this.fluidsUnsided = access;
      return this;
    }

    /** @return an immutable layout (the builder may be reused; later changes do not affect it) */
    public CapabilityLayout build() {

      return new CapabilityLayout(this);
    }
  }
}
