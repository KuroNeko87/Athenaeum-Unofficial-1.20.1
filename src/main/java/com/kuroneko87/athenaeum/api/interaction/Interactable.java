/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Implemented by block entities that expose click zones (1.12 {@code ITileInteractable}). The owning block forwards
 * {@code Block#use} to {@link Interactions#use}.
 *
 * <p><b>Framework callback:</b> Athenaeum calls these methods on both sides (see each method for its side); implement, do not call.
 */
public interface Interactable {

  /**
   * The zones of this block entity. Build the layout once (it is immutable) and return the same instance; a block
   * entity whose zones change with its state can switch between prebuilt layouts or use
   * {@link InteractionZone.Builder#enabledWhen}.
   */
  InteractionLayout<?> interactionLayout();

  /**
   * The horizontal facing that maps canonical NORTH zone space onto the world (1.12 {@code getTileFacing}). Only
   * horizontal values are supported (D-A28); default NORTH.
   */
  default Direction interactionFacing(BlockState state) {

    return Direction.NORTH;
  }

  /**
   * Server-side gate, checked before any zone runs: module state, stages (A5), device-specific permission. A refused
   * player's click is still consumed (1.12 parity) unless the layout falls through.
   */
  default boolean canInteract(Player player) {

    return true;
  }

  /**
   * Client-side, <b>advisory and display-only</b> (D-A38): whether interaction hints (ghost, quantity text) are shown to
   * this player. Defaults to {@link #canInteract}; override when {@code canInteract} depends on server-only or not yet
   * synced information (stages, protection mods), e.g. return {@code true} to always show hints. Must be side-effect
   * free. It never grants anything: the server decides every interaction with {@link #canInteract}.
   */
  default boolean canInteractClientHint(Player player) {

    return this.canInteract(player);
  }

  /**
   * Remaining cooldown in ticks (1.12 {@code getInteractionCooldown}); while above zero no zone runs.
   */
  default int interactionCooldown() {

    return 0;
  }
}
