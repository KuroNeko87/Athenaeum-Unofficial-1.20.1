/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
/**
 * Persisted, server-to-client synchronized block entities (A2). <b>Stable.</b>
 * <p>
 * Side: common. Lifecycle: entries are added in the block entity constructor; tracking follows {@code onLoad} /
 * {@code setRemoved} / {@code onChunkUnloaded} ({@link com.kuroneko87.athenaeum.api.blockentity.BlockEntitySync}).
 * Extension points: {@link com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity} or
 * {@link com.kuroneko87.athenaeum.api.blockentity.ISyncedDataHost}.
 */
package com.kuroneko87.athenaeum.api.blockentity;
