/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.stage;

import net.minecraft.world.entity.player.Player;

/**
 * Source of player stages (D-A41). One provider is active; Athenaeum ships the GameStages adapter, registered only
 * when GameStages is installed. Without a provider nothing is gated (1.12 behaviour).
 * Must work on the server; on the client it is used for display hints only (GameStages syncs a player's own stages).
 *
 * <p><b>Framework callback:</b> Athenaeum calls it from {@code Stages}; implement, do not call.
 */
public interface StageProvider {

  /** @return a short name for logs, e.g. {@code gamestages} */
  String name();

  /** @param stage lower-case stage name */
  boolean hasStage(Player player, String stage);
}
