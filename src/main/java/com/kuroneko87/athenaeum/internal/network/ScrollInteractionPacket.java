/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/**
 * Client → server: sneak + mouse wheel over an interaction zone (1.12 {@code CSPacketInteractionMouseWheel}). Only a
 * request: the server re-checks everything (A3_PLAN §2.3); the hit point is a hint validated against the server's view.
 *
 * @param pos the targeted block
 * @param up  wheel forward ({@code SCROLL_UP}) or backward ({@code SCROLL_DOWN})
 * @param hit the client's crosshair hit point, world coordinates
 */
public record ScrollInteractionPacket(BlockPos pos, boolean up, Vec3 hit) {

  public void encode(FriendlyByteBuf buf) {

    buf.writeBlockPos(this.pos);
    buf.writeBoolean(this.up);
    buf.writeDouble(this.hit.x);
    buf.writeDouble(this.hit.y);
    buf.writeDouble(this.hit.z);
  }

  public static ScrollInteractionPacket decode(FriendlyByteBuf buf) {

    return new ScrollInteractionPacket(buf.readBlockPos(), buf.readBoolean(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
  }
}
