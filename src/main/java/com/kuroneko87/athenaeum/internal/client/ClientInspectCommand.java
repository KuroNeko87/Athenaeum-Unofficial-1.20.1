/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client;

import com.kuroneko87.athenaeum.api.blockentity.ISyncedDataHost;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Debug: {@code /athenaeum_client inspect} prints the <b>client's</b> copy of the synced data of the block entity the
 * player looks at (compare with the server's copy from {@code /data get block}). Used by the multiplayer verification;
 * runs entirely on the client and changes nothing.
 */
public final class ClientInspectCommand {

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener((RegisterClientCommandsEvent event) -> register(event.getDispatcher()));
  }

  private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {

    dispatcher.register(Commands.literal("athenaeum_client").then(Commands.literal("inspect").executes(context -> {
      Minecraft mc = Minecraft.getInstance();
      HitResult hit = mc.hitResult;

      if (mc.level == null || !(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
        context.getSource().sendFailure(Component.literal("Look at a block."));
        return 0;
      }
      BlockPos pos = blockHit.getBlockPos();
      BlockEntity be = mc.level.getBlockEntity(pos);

      if (!(be instanceof ISyncedDataHost host)) {
        context.getSource().sendFailure(Component.literal("No Athenaeum synced block entity at " + pos.toShortString()));
        return 0;
      }
      CompoundTag tag = new CompoundTag();
      host.syncedData().save(tag);
      context.getSource().sendSuccess(() -> Component.literal("[client] " + pos.toShortString() + " " + tag), false);
      return 1;
    })));
  }

  private ClientInspectCommand() {
  }
}
