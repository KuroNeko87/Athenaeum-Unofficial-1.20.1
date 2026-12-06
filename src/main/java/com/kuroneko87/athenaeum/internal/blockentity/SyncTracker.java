/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.blockentity;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.api.blockentity.ISyncedDataHost;
import com.kuroneko87.athenaeum.internal.network.AthenaeumNetwork;
import com.kuroneko87.athenaeum.internal.network.BlockEntityDataPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.ApiStatus;

import java.util.*;

/**
 * Per-level registry of synced block entities. Entries are removed explicitly (block entity removed, chunk unloaded,
 * level unloaded, server stopped) and defensively (an entry found removed or moved to another level during a tick):
 * the structural fix for upstream issue #8. Server main thread only.
 */
@ApiStatus.Internal
public final class SyncTracker {

  private static final Map<ServerLevel, Set<BlockEntity>> TRACKED = new IdentityHashMap<>();
  private static long deltasProduced;
  /** A6.4 measurement (D-A51): delta packets and their bytes as sent, counted once per receiving player. */
  private static long packetsSent;
  private static long bytesSent;

  public static void register(IEventBus forgeBus) {

    forgeBus.addListener(SyncTracker::onLevelTick);
    forgeBus.addListener(SyncTracker::onLevelUnload);
    forgeBus.addListener((ServerStoppedEvent event) -> TRACKED.clear());
  }

  public static void track(BlockEntity blockEntity) {

    if (!(blockEntity.getLevel() instanceof ServerLevel level) || !(blockEntity instanceof ISyncedDataHost)) {
      return;
    }
    if (!level.getServer().isSameThread()) {
      level.getServer().execute(() -> track(blockEntity));
      return;
    }
    if (!blockEntity.isRemoved()) {
      TRACKED.computeIfAbsent(level, l -> Collections.newSetFromMap(new IdentityHashMap<>())).add(blockEntity);
    }
  }

  public static void untrack(BlockEntity blockEntity) {

    if (!(blockEntity.getLevel() instanceof ServerLevel level)) {
      return;
    }
    if (!level.getServer().isSameThread()) {
      level.getServer().execute(() -> untrack(blockEntity));
      return;
    }
    Set<BlockEntity> set = TRACKED.get(level);

    if (set != null) {
      set.remove(blockEntity);
    }
  }

  public static int trackedCount(ServerLevel level) {

    Set<BlockEntity> set = TRACKED.get(level);
    return set == null ? 0 : set.size();
  }

  public static long deltasProduced() {

    return deltasProduced;
  }

  /** @return delta packets sent since start, one per receiving player (performance measurement) */
  public static long packetsSent() {

    return packetsSent;
  }

  /** @return bytes of those packets (position, length prefix and delta; channel framing excluded), per receiving player */
  public static long bytesSent() {

    return bytesSent;
  }

  private static void onLevelTick(TickEvent.LevelTickEvent event) {

    if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
      return;
    }
    Set<BlockEntity> set = TRACKED.get(level);

    if (set == null || set.isEmpty()) {
      return;
    }

    for (Iterator<BlockEntity> it = set.iterator(); it.hasNext(); ) {
      BlockEntity blockEntity = it.next();

      if (blockEntity.isRemoved() || blockEntity.getLevel() != level) {
        it.remove();
        continue;
      }
      BlockPos pos = blockEntity.getBlockPos();

      if (!level.isLoaded(pos)) {
        continue; // skip until the chunk is ticking/loaded again (no NPE paths: upstream 90d80b9 / 710c1f8)
      }
      FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

      try {
        if (((ISyncedDataHost) blockEntity).syncedData().writeDelta(buffer)) {
          byte[] bytes = new byte[buffer.readableBytes()];
          buffer.readBytes(bytes);
          deltasProduced++;
          int recipients = level.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(pos), false).size();
          packetsSent += recipients;
          bytesSent += (long) recipients * (Long.BYTES + FriendlyByteBuf.getVarIntSize(bytes.length) + bytes.length);
          AthenaeumNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)),
              new BlockEntityDataPacket(pos, bytes));
        }
      } catch (RuntimeException e) {
        Athenaeum.LOGGER.error("Failed to sync block entity {} at {}", blockEntity.getType(), pos, e);
      } finally {
        buffer.release();
      }
    }
  }

  private static void onLevelUnload(LevelEvent.Unload event) {

    if (event.getLevel() instanceof Level level && !level.isClientSide()) {
      TRACKED.remove(level);
    }
  }

  private SyncTracker() {
  }
}
