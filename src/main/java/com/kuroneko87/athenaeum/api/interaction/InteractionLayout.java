/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The immutable zone list of an {@link Interactable} block entity, in declaration order.
 *
 * <p><b>Unhandled clicks.</b> By default a right click on an interactable block is always consumed, even when no zone
 * acts (1.12 parity: the arm swings and a held block item is never placed against the device). With
 * {@link Builder#fallThroughWhenNoZone()} a click whose ray crosses no eligible zone passes to vanilla instead (item use,
 * block placement). Eligibility for that decision is geometric (bounds, side, hand, type, {@code enabledWhen}) and is
 * computed identically on client and server; zone results never change it.
 *
 * @param <T> the block entity type that owns the layout
 */
public final class InteractionLayout<T extends BlockEntity> {

  private final Class<T> owner;
  private final List<InteractionZone<T>> zones;
  private final boolean fallThrough;

  private InteractionLayout(Builder<T> builder) {

    this.owner = builder.owner;
    this.zones = List.copyOf(builder.zones);
    this.fallThrough = builder.fallThrough;
  }

  /**
   * @param owner the block entity class the zones' interactions are written for
   * @return a builder; build the layout once (e.g. in a static field) and return it from
   *         {@link Interactable#interactionLayout()}
   */
  public static <T extends BlockEntity> Builder<T> builder(Class<T> owner) {

    return new Builder<>(owner);
  }

  /** The block entity class the zones' interactions expect; checked before every execution. */
  public Class<T> owner() {

    return this.owner;
  }

  /** @return the zones in declaration order (the order also breaks ties after priority and distance); immutable */
  public List<InteractionZone<T>> zones() {

    return this.zones;
  }

  /** @return whether a click that hits no eligible zone goes to vanilla (see the class description) */
  public boolean fallsThroughWhenNoZone() {

    return this.fallThrough;
  }

  /** Collects zones; one use only. Zone ids must be unique within the layout. */
  public static final class Builder<T extends BlockEntity> {

    private final Class<T> owner;
    private final List<InteractionZone<T>> zones = new ArrayList<>();
    private final Set<String> ids = new HashSet<>();
    private boolean fallThrough;

    private Builder(Class<T> owner) {

      this.owner = Objects.requireNonNull(owner, "owner");
    }

    /**
     * Appends a zone.
     *
     * @throws IllegalArgumentException if a zone with the same id was already added
     */
    public Builder<T> add(InteractionZone<T> zone) {

      if (!this.ids.add(zone.id())) {
        throw new IllegalArgumentException("duplicate zone id '" + zone.id() + "'");
      }
      this.zones.add(zone);
      return this;
    }

    /** Lets clicks that hit no eligible zone pass to vanilla instead of being consumed. */
    public Builder<T> fallThroughWhenNoZone() {

      this.fallThrough = true;
      return this;
    }

    /** @return the immutable layout; assigns each zone its index (zones must not be reused in another layout) */
    public InteractionLayout<T> build() {

      for (int i = 0; i < this.zones.size(); i++) {
        this.zones.get(i).assignIndex(i);
      }
      return new InteractionLayout<>(this);
    }
  }
}
