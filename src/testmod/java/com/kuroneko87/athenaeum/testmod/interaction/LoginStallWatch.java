/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.client.ThreadDumps;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConnectionListener;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Test diagnostics only (scripted dedicated server, AKI-24): a connection still in the login phase
 * {@link ThreadDumps#DUMP_AFTER_TICKS} server ticks after it was first seen gets one thread dump of the server, before
 * Minecraft's 30 s login timeout drops it. The scripted client logs its own dump at the same point.
 */
@Mod.EventBusSubscriber(modid = AthenaeumTestMod.MOD_ID)
public final class LoginStallWatch {
  private static final Map<Connection, Integer> LOGIN_TICKS = new WeakHashMap<>();

  private LoginStallWatch() {}

  @SubscribeEvent
  public static void onServerTick(TickEvent.ServerTickEvent event) {
    if (!ScriptedInteractionServer.ENABLED || event.phase != TickEvent.Phase.END) {
      return;
    }
    MinecraftServer server = event.getServer();
    ServerConnectionListener listener = server == null ? null : server.getConnection();
    if (listener == null) {
      return;
    }
    synchronized (listener.getConnections()) {
      for (Connection connection : listener.getConnections()) {
        if (connection.getPacketListener() instanceof ServerLoginPacketListenerImpl login) {
          int ticks = LOGIN_TICKS.merge(connection, 1, Integer::sum);
          if (ticks == ThreadDumps.DUMP_AFTER_TICKS) {
            ThreadDumps.log("server: connection " + connection.getRemoteAddress() + " (" + login.getUserName()
                + ") still logging in after " + ticks + " server ticks");
          }
        }
      }
    }
  }
}
