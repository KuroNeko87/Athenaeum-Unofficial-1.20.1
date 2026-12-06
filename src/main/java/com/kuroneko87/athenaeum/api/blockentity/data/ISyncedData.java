/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity.data;

import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.ApiStatus;

import javax.annotation.Nullable;

/**
 * One persisted and synchronized value of a block entity (successor of 1.12/1.16 {@code ITileData}).
 * Instances belong to exactly one {@link SyncedDataSet}.
 *
 * <h2>Contract</h2>
 * <ul>
 *   <li><b>Server-authoritative:</b> only the logical server changes values; clients apply received data.</li>
 *   <li><b>Persistence:</b> {@link #save()} / {@link #load(Tag)} define the saved form (and the full sync form sent
 *       with the chunk). {@code load} must tolerate tags written by older versions (keep the default if unreadable).</li>
 *   <li><b>Deltas:</b> {@link #writeDelta} / {@link #readDelta} carry changes since the last send.</li>
 *   <li><b>Dirty:</b> set by real value changes only (no-op writes do not mark dirty). Applying received data
 *       ({@code readDelta}, {@code load}) never leaves an entry dirty.</li>
 * </ul>
 * Implement by extending {@link SyncedDataBase}.
 */
@ApiStatus.NonExtendable
public interface ISyncedData {

  /**
   * Whether a change is waiting to be sent. Framework use; consumers read and write values through the entry type.
   */
  boolean isDirty();

  /**
   * Flags a pending change and notifies the owning set (which marks the block entity changed). Called by entry types
   * when their value really changes; framework use, not for consumers.
   */
  void markDirty();

  /** Clears the pending-change flag after a send or a load. Framework use. */
  void clearDirty();

  /**
   * Called once per sync tick by the owning set; drives the send interval.
   *
   * @return {@code true} if a pending change may be sent this tick
   */
  boolean tickSend();

  /**
   * Writes the current value for a delta packet. Called by the owning set on the logical server; implement, do not call.
   */
  void writeDelta(FriendlyByteBuf buffer);

  /**
   * Applies a value written by {@link #writeDelta} on the logical client; must not mark the entry dirty. Implement, do
   * not call.
   */
  void readDelta(FriendlyByteBuf buffer);

  /** @return the saved form (also the full sync form), or {@code null} to write nothing. Implement, do not call. */
  @Nullable
  Tag save();

  /**
   * Restores the value from {@link #save}'s form; tolerate older or unreadable tags by keeping the default. Leaves the
   * entry clean. Implement, do not call.
   */
  void load(Tag tag);
}
