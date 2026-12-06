/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.ApiStatus;

/**
 * Server to client: a {@code SyncedDataSet} delta for the block entity at {@code pos}.
 */
@ApiStatus.Internal
public record BlockEntityDataPacket(BlockPos pos, byte[] delta) {

  /**
   * Upper bound for one block entity delta (2 MiB) to reject corrupt packets early.
   */
  public static final int MAX_BYTES = 2 * 1024 * 1024;

  public void encode(FriendlyByteBuf buffer) {

    buffer.writeBlockPos(this.pos);
    buffer.writeByteArray(this.delta);
  }

  public static BlockEntityDataPacket decode(FriendlyByteBuf buffer) {

    return new BlockEntityDataPacket(buffer.readBlockPos(), buffer.readByteArray(MAX_BYTES));
  }
}
