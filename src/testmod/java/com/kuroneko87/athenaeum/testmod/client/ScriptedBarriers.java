/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.client;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client side of the A6.3 barrier protocol (D-A54): a scripted client sends {@code /athenaeum_scripted barrier <id>}
 * and the server answers {@code [barrier] <id> open} once both the actor and the observer have arrived. The answer
 * arrives as command feedback (a system chat message), recorded here.
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ScriptedBarriers {

  private static final Set<String> OPEN = ConcurrentHashMap.newKeySet();

  @SubscribeEvent
  public static void onChat(ClientChatReceivedEvent event) {

    String text = event.getMessage().getString();

    if (text.startsWith("[barrier] ") && text.endsWith(" open")) {
      OPEN.add(text.substring("[barrier] ".length(), text.length() - " open".length()));
    }
  }

  /** @return whether the server has reported the barrier open to this client */
  public static boolean isOpen(String id) {

    return OPEN.contains(id);
  }

  private ScriptedBarriers() {
  }
}
