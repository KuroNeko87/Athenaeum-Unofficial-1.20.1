/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import com.kuroneko87.athenaeum.internal.interaction.InteractionExecutor;
import com.kuroneko87.athenaeum.internal.interaction.ZoneTracer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Entry points of the interaction framework.
 *
 * <h2>Right click</h2>
 * Call {@link #use} from the block's {@code use} and return its result. Vanilla only calls {@code use} when the player
 * is not sneaking with an item in hand, so sneak + held item keeps placing or using the item, as in 1.12; sneaking with
 * empty hands reaches the zones.
 * <ul>
 *   <li><b>Client:</b> nothing is simulated or changed. Returns SUCCESS (the arm swings locally) when the click will be
 *       consumed, PASS otherwise.</li>
 *   <li><b>Server:</b> resolves, validates and runs the zones ({@link Interaction} for result semantics) and returns
 *       CONSUME (no second, server-broadcast swing) or PASS.</li>
 * </ul>
 * The click is consumed when the block entity is {@link Interactable}, unless its layout
 * {@linkplain InteractionLayout.Builder#fallThroughWhenNoZone() falls through} and the ray crosses no eligible zone.
 * Both sides apply that rule with the same geometry, so a consumed click never places the held item and a passed
 * click never runs a zone. Because the main-hand call consumes, vanilla never makes the off-hand call for the same
 * click: one click runs at most one zone.
 */
public final class Interactions {

  /**
   * Handles a right click on an interactable block; call from {@code Block#use} with its arguments and return the
   * result. Safe on both sides (see the class description for what each side does).
   *
   * @return client: {@code SUCCESS} or {@code PASS}; server: {@code CONSUME} or {@code PASS}
   */
  public static InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                      BlockHitResult hit) {

    if (level.isClientSide()) {
      return consumesOnClient(state, level, pos, player, hand, hit) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }
    if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
      return InteractionResult.PASS;
    }
    return InteractionExecutor.run(serverPlayer, serverLevel, pos, state, hand, InteractionType.USE, hit.getLocation())
        .toVanilla();
  }

  /**
   * The eligible zones the ray from {@code eye} through {@code through} crosses at {@code pos}, best first (priority,
   * then distance, then declaration order): exactly the order the server tries them in. Geometry and eligibility
   * only; no checks, no side effects, safe every frame on the client.
   */
  public static List<ZoneHit> trace(BlockGetter level, BlockPos pos, Vec3 eye, Vec3 through, InteractionHand hand,
                                    InteractionType type) {

    BlockEntity be = level.getBlockEntity(pos);

    if (!(be instanceof Interactable interactable) || be.isRemoved()) {
      return List.of();
    }
    return ZoneTracer.trace(interactable.interactionLayout(), pos, interactable.interactionFacing(be.getBlockState()),
        eye, through, hand, type);
  }

  /** The highest-ranked eligible zone, as used by client outlines. */
  public static Optional<ZoneHit> pick(BlockGetter level, BlockPos pos, Vec3 eye, Vec3 through, InteractionHand hand,
                                       InteractionType type) {

    List<ZoneHit> hits = trace(level, pos, eye, through, hand, type);
    return hits.isEmpty() ? Optional.empty() : Optional.of(hits.get(0));
  }

  private static boolean consumesOnClient(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                          BlockHitResult hit) {

    BlockEntity be = level.getBlockEntity(pos);

    if (!(be instanceof Interactable interactable) || be.isRemoved()) {
      return false;
    }
    InteractionLayout<?> layout = interactable.interactionLayout();

    if (!layout.fallsThroughWhenNoZone()) {
      return true;
    }
    return !ZoneTracer.trace(layout, pos, interactable.interactionFacing(state), player.getEyePosition(),
        hit.getLocation(), hand, InteractionType.USE).isEmpty();
  }

  private Interactions() {
  }
}
