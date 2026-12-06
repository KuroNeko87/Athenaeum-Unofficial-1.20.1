/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import org.jetbrains.annotations.ApiStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Posted on {@code MinecraftForge.EVENT_BUS} on the logical server immediately before a zone's {@link Interaction}
 * runs, after the zone has been resolved and every server-side check has passed, and before any mutation or feedback.
 * Fired for every zone attempted, so a zone reached by {@code PASS} fall-through is announced too.
 *
 * <p><b>Cancelling</b> stops the whole interaction: the zone does not run and <i>no lower-ranked zone runs instead</i>.
 * The click stays consumed. Intended for protection, claim and permission mods and for downstream integrations
 * (D-A29). Scroll interactions are announced here as well; see API_CONTRACTS for how they relate to Forge's own
 * interaction events.
 */
@Cancelable
public final class InteractionEvent extends Event {

  private final ServerPlayer player;
  private final ServerLevel level;
  private final BlockPos pos;
  private final BlockEntity blockEntity;
  private final InteractionZone<?> zone;
  private final InteractionType type;
  private final InteractionHand hand;
  private final ItemStack heldItem;

  /** Creates the event for one attempted zone. Athenaeum only. */
  @ApiStatus.Internal // posted by Athenaeum's interaction executor (A6.1, D-A50)
  public InteractionEvent(InteractionContext<?> context) {

    this.player = context.player();
    this.level = context.level();
    this.pos = context.pos();
    this.blockEntity = context.blockEntity();
    this.zone = context.zone();
    this.type = context.type();
    this.hand = context.hand();
    this.heldItem = context.heldItem().copy();
  }

  /** @return the player who clicked or scrolled */
  public ServerPlayer getPlayer() {

    return this.player;
  }

  /** @return the server level of the block */
  public ServerLevel getLevel() {

    return this.level;
  }

  /** @return the position of the block entity that owns the zone */
  public BlockPos getPos() {

    return this.pos;
  }

  /** @return the block entity that owns the zone; do not modify it from a listener (cancel instead) */
  public BlockEntity getBlockEntity() {

    return this.blockEntity;
  }

  /** @return the zone that would act (resolved by Athenaeum's server-side trace) */
  public InteractionZone<?> getZone() {

    return this.zone;
  }

  /** @return use (right click) or a scroll direction */
  public InteractionType getType() {

    return this.type;
  }

  /** @return the hand the action uses */
  public InteractionHand getHand() {

    return this.hand;
  }

  /** A copy of the held stack at the time of the event; changing it has no effect. */
  public ItemStack getHeldItem() {

    return this.heldItem;
  }
}
