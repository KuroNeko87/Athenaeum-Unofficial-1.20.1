/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity;

import com.kuroneko87.athenaeum.api.blockentity.data.SyncedDataSet;

import java.util.Set;

/**
 * A {@code BlockEntity} whose {@link SyncedDataSet} Athenaeum persists and synchronizes. Implemented by
 * {@link SyncedBlockEntity}; consumers that need their own base class implement it directly and follow the same
 * lifecycle calls (see {@link BlockEntitySync}).
 */
public interface ISyncedDataHost {

  /**
   * The host's entries. Must return the same set for the block entity's whole life; the host persists it with
   * {@code save}/{@code load} in its own NBT methods and sends it in its update tag.
   */
  SyncedDataSet syncedData();

  /**
   * Logical client only: called after received data was applied (full update or delta).
   *
   * @param changed names of the entries that changed
   */
  default void onSyncedDataReceived(Set<String> changed) {
  }
}
