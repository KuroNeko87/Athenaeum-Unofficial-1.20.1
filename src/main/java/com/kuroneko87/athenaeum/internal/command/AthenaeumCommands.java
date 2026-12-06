/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.command;

import com.kuroneko87.athenaeum.api.blockentity.BlockEntitySync;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Server debug commands (operators, permission level 2). {@code /athenaeum sync_stats} reports how many block entities
 * the sync tracker holds per level and how many deltas it has sent: the manual check for the upstream #8 leak guard
 * (A2_PLAN §2). Read-only.
 */
public final class AthenaeumCommands {

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
        Commands.literal("athenaeum").requires(source -> source.hasPermission(2))
            .then(Commands.literal("sync_stats").executes(context -> {
              int total = 0;

              for (ServerLevel level : context.getSource().getServer().getAllLevels()) {
                int tracked = BlockEntitySync.trackedCount(level);
                total += tracked;
                String line = level.dimension().location() + ": " + tracked + " tracked block entities";
                context.getSource().sendSuccess(() -> Component.literal(line), false);
              }
              String summary = "total tracked: " + total + "; deltas sent since start: " + BlockEntitySync.deltasProduced();
              context.getSource().sendSuccess(() -> Component.literal(summary), false);
              return total;
            }))));
  }

  private AthenaeumCommands() {
  }
}
