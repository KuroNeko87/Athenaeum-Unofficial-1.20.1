/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity;

import com.kuroneko87.athenaeum.internal.blockentity.SyncTracker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.ApiStatus;

/**
 * Registration of {@link ISyncedDataHost} block entities with Athenaeum's per-level sync tracker.
 *
 * <h2>Lifecycle (done for you by {@link SyncedBlockEntity})</h2>
 * <ul>
 *   <li>{@link #track} from {@code onLoad()}: logical server only (a no-op on the client).</li>
 *   <li>{@link #untrack} from {@code setRemoved()} <b>and</b> {@code onChunkUnloaded()}.</li>
 * </ul>
 * At the end of every server level tick, each tracked block entity's pending changes are sent to the players
 * tracking its chunk. A level's registry is dropped when the level unloads and everything is dropped when the server
 * stops, so nothing outlives its block entity (upstream issue #8: the 1.12 service leaked removed tiles).
 * <p>Threading: server main thread; calls from other threads are re-scheduled onto it.
 * <p><b>Experimental</b> (D-A56, reviewed in D-A71): no downstream consumer uses this yet; it may change in a minor
 * release once its first consumer shapes it.
 */
@ApiStatus.Experimental
public final class BlockEntitySync {

  /**
   * Starts delta synchronization for a block entity that implements {@link ISyncedDataHost} without extending
   * {@link SyncedBlockEntity}. Call from {@code onLoad} on the logical server; idempotent. Pair with {@link #untrack}.
   *
   * @param blockEntity the host; its {@code syncedData()} must be complete (frozen on first sync)
   */
  public static <B extends BlockEntity & ISyncedDataHost> void track(B blockEntity) {

    SyncTracker.track(blockEntity);
  }

  /**
   * Stops synchronization. Call from both {@code setRemoved} and {@code onChunkUnloaded}; a block entity that is never
   * untracked stays referenced by the tracker (the 1.12 #8 leak this API exists to prevent). Safe to call twice.
   */
  public static void untrack(BlockEntity blockEntity) {

    SyncTracker.untrack(blockEntity);
  }

  /**
   * Diagnostics: number of block entities currently tracked in a level (leak regression tests, debug command).
   */
  public static int trackedCount(ServerLevel level) {

    return SyncTracker.trackedCount(level);
  }

  /**
   * Diagnostics: total number of delta packets produced since the server started.
   */
  public static long deltasProduced() {

    return SyncTracker.deltasProduced();
  }

  private BlockEntitySync() {
  }
}
