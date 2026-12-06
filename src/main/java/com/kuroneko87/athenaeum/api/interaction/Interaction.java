/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The action behind one {@link InteractionZone} (1.12 {@code IInteraction#interact}). Called <b>only on the logical
 * server</b>, after validation, gating and an uncancelled {@link InteractionEvent}; it may mutate the block entity,
 * the player's inventory and play feedback. Clients learn the outcome through block-entity sync.
 *
 * <p>Result semantics (the vanilla caller always receives {@code CONSUME} on the server, see {@link Interactions}):
 * <ul>
 *   <li>{@code PASS}: this zone does not handle the request; the next ranked zone is tried.</li>
 *   <li>{@code SUCCESS}, {@code CONSUME}, {@code CONSUME_PARTIAL}: handled; no further zone runs. The three are
 *       equivalent here; use whichever reads best.</li>
 *   <li>{@code FAIL}: explicit rejection; <b>no further zone runs</b>. Use it when an action applies but must not
 *       happen (for example a full slot that should not let a zone behind it act instead).</li>
 * </ul>
 *
 * @param <T> the block entity type that owns the layout
 *
 * <p><b>Framework callback:</b> Athenaeum calls {@code interact} on the logical server; implement, do not call.
 */
@FunctionalInterface
public interface Interaction<T extends BlockEntity> {

  /**
   * Performs the zone's action. Called by Athenaeum; implement, do not call.
   *
   * @param context the validated request (server level, player, zone, hit point, held item)
   * @return {@code PASS} to let the next zone try, {@code FAIL} to stop, any other result when handled
   */
  InteractionResult interact(InteractionContext<T> context);
}
