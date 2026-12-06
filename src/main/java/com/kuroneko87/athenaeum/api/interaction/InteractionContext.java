/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Everything an {@link Interaction} needs, resolved and validated by the server immediately before the call. The
 * block entity is the live one at {@code pos}, never a cached reference.
 *
 * @param blockEntity    the interactable block entity
 * @param level          the server level
 * @param pos            the block position
 * @param state          the current block state
 * @param player         the acting player
 * @param hand           the hand (always the main hand for scroll)
 * @param type           what triggered the interaction
 * @param zone           the zone being run
 * @param canonicalPoint where the ray entered the zone, normalized canonical space
 * @param canonicalSide  the zone face entered, canonical
 * @param facing         the block's interaction facing
 * @param <T>            the block entity type
 */
public record InteractionContext<T extends BlockEntity>(
    T blockEntity,
    ServerLevel level,
    BlockPos pos,
    BlockState state,
    ServerPlayer player,
    InteractionHand hand,
    InteractionType type,
    InteractionZone<T> zone,
    Vec3 canonicalPoint,
    Direction canonicalSide,
    Direction facing
) {

  /** The live held stack of {@link #hand()} (mutations affect the player's inventory). */
  public ItemStack heldItem() {

    return this.player.getItemInHand(this.hand);
  }

  /** Vanilla convention for creative players ({@code Abilities#instabuild}); consumers decide how to use it. */
  public boolean isCreative() {

    return this.player.getAbilities().instabuild;
  }

  /** {@link #canonicalSide()} in world terms. */
  public Direction worldSide() {

    return ZoneSpace.toLocal(this.canonicalSide, this.facing);
  }

  /** {@link #canonicalPoint()} in world coordinates. */
  public Vec3 worldPoint() {

    return ZoneSpace.toLocal(this.canonicalPoint, this.facing).add(this.pos.getX(), this.pos.getY(), this.pos.getZ());
  }
}
