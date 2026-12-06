/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.api.blockentity.ISyncedDataHost;
import com.kuroneko87.athenaeum.internal.network.BlockEntityDataPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.ApiStatus;

import java.util.Set;

/**
 * Applies block entity deltas on the client main thread. Only ever class-loaded on the physical client.
 */
@ApiStatus.Internal
public final class ClientSyncHandler {

  /** A6.4 measurement (D-A51): delta packets and bytes received (position, length prefix and delta). */
  private static long packetsReceived;
  private static long bytesReceived;

  /** @return delta packets received since start (performance measurement) */
  public static long packetsReceived() {

    return packetsReceived;
  }

  /** @return bytes of those packets, counted as {@code SyncTracker#bytesSent} counts them */
  public static long bytesReceived() {

    return bytesReceived;
  }

  public static void apply(BlockEntityDataPacket packet) {

    packetsReceived++;
    bytesReceived += Long.BYTES + FriendlyByteBuf.getVarIntSize(packet.delta().length) + packet.delta().length;

    ClientLevel level = Minecraft.getInstance().level;

    if (level == null || !level.isLoaded(packet.pos())) {
      return;
    }
    BlockEntity blockEntity = level.getBlockEntity(packet.pos());

    if (!(blockEntity instanceof ISyncedDataHost host)) {
      return; // block changed meanwhile; the next full update will correct it
    }

    try {
      Set<String> changed = host.syncedData().readDelta(new FriendlyByteBuf(Unpooled.wrappedBuffer(packet.delta())));
      host.onSyncedDataReceived(changed);
    } catch (RuntimeException e) {
      Athenaeum.LOGGER.error("Could not apply synced data at {} ({})", packet.pos(), blockEntity.getType(), e);
    }
  }

  private ClientSyncHandler() {
  }
}
