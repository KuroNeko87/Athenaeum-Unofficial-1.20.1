/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.interaction;

import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionContext;
import com.kuroneko87.athenaeum.api.interaction.InteractionEvent;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.interaction.ZoneHit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Server-side execution of one interaction request (click or scroll): target resolution, hit detection, the consume
 * decision, validation, gating, the per-zone {@link InteractionEvent} and the zone chain. At most one zone acts per
 * request (a non-PASS result or a cancelled event ends the chain).
 */
public final class InteractionExecutor {

  private static final Logger LOGGER = LoggerFactory.getLogger("Athenaeum/interaction");

  /**
   * How a request ended; {@link #toVanilla()} gives the result for the vanilla caller.
   *
   * @param consumed whether the request is consumed (false only for fall-through layouts with no eligible zone, or
   *                 when the target is not interactable)
   * @param zone     the zone that acted, or null
   * @param reason   short diagnostic reason (logged at debug level)
   */
  public record Outcome(boolean consumed, String zone, String reason) {

    static final Outcome NOT_INTERACTABLE = new Outcome(false, null, "not interactable");

    /** Server side: CONSUME (no server-side swing broadcast; the client swings itself) or PASS. */
    public InteractionResult toVanilla() {

      return this.consumed ? InteractionResult.CONSUME : InteractionResult.PASS;
    }
  }

  public static Outcome run(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, InteractionHand hand,
                            InteractionType type, Vec3 hit) {

    BlockEntity be = InteractionValidator.target(level, pos, state);

    if (be == null) {
      return log(player, pos, type, Outcome.NOT_INTERACTABLE);
    }
    Interactable interactable = (Interactable) be;
    InteractionLayout<?> layout = interactable.interactionLayout();

    if (!layout.owner().isInstance(be)) {
      LOGGER.error("{} at {} returned an interaction layout for {}; ignoring the interaction", be.getClass().getName(),
          pos, layout.owner().getName());
      return log(player, pos, type, new Outcome(true, null, "layout owner mismatch"));
    }
    Direction facing = interactable.interactionFacing(state);
    Vec3 eye = player.getEyePosition();
    List<ZoneHit> hits = ZoneTracer.trace(layout, pos, facing, eye, hit, hand, type);

    if (hits.isEmpty()) {
      return log(player, pos, type, new Outcome(!layout.fallsThroughWhenNoZone(), null, "no eligible zone"));
    }
    InteractionValidator.Rejection rejection = InteractionValidator.check(player, level, pos, hit);

    if (rejection != null) {
      return log(player, pos, type, new Outcome(true, null, "rejected: " + rejection));
    }
    if (type.isScroll()) { // A6.5 (D-A52): claim mods see right clicks through RightClickBlock, scrolls only here
      ScrollAuthorization.Denial denial = ScrollAuthorization.check(player, level, pos, hit, hand);

      if (denial != null) {
        return log(player, pos, type, new Outcome(true, null, "scroll refused by " + denial.authorizer() + " (" + denial.reason() + ")"));
      }
    }
    if (!interactable.canInteract(player)) {
      return log(player, pos, type, new Outcome(true, null, "canInteract refused"));
    }
    if (interactable.interactionCooldown() > 0) {
      return log(player, pos, type, new Outcome(true, null, "cooldown"));
    }
    return log(player, pos, type, runChain(layout, be, player, level, pos, state, hand, type, facing, hits));
  }

  private static <T extends BlockEntity> Outcome runChain(InteractionLayout<T> layout, BlockEntity be, ServerPlayer player,
                                                          ServerLevel level, BlockPos pos, BlockState state,
                                                          InteractionHand hand, InteractionType type, Direction facing,
                                                          List<ZoneHit> hits) {

    T owner = layout.owner().cast(be);

    for (ZoneHit hit : hits) {

      if (be.isRemoved()) {
        return new Outcome(true, null, "block entity removed during the interaction");
      }
      @SuppressWarnings("unchecked") // the hit came from this layout
      InteractionZone<T> zone = (InteractionZone<T>) hit.zone();
      InteractionContext<T> context = new InteractionContext<>(owner, level, pos, state, player, hand, type, zone,
          hit.canonicalPoint(), hit.canonicalSide(), facing);

      if (MinecraftForge.EVENT_BUS.post(new InteractionEvent(context))) {
        return new Outcome(true, null, "cancelled by InteractionEvent at zone '" + zone.id() + "'");
      }
      InteractionResult result = zone.interaction().interact(context);

      if (result == InteractionResult.PASS) {
        continue;
      }
      if (result == InteractionResult.FAIL) {
        return new Outcome(true, null, "zone '" + zone.id() + "' rejected (FAIL)");
      }
      return new Outcome(true, zone.id(), "handled");
    }
    return new Outcome(true, null, "every zone passed");
  }

  private static Outcome log(ServerPlayer player, BlockPos pos, InteractionType type, Outcome outcome) {

    if (LOGGER.isDebugEnabled()) {
      LOGGER.debug("{} {} at {}: {}{}", player.getScoreboardName(), type, pos, outcome.reason(),
          outcome.zone() == null ? "" : " (zone '" + outcome.zone() + "')");
    }
    return outcome;
  }

  private InteractionExecutor() {
  }
}
