package xaero.pac.common.server.claims.protection.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

public interface IChunkProtectionAPI {
  /** true = protect against */
  default boolean onBlockInteraction(Entity entity, InteractionHand hand, ItemStack heldItem, ServerLevel world, BlockPos pos,
                                     Direction direction, boolean breaking, boolean messages, boolean targetExceptions) {
    stubcontrol.Stubs.opacCalls++;
    if (breaking) throw new IllegalArgumentException("scroll must not be checked as breaking");
    switch (stubcontrol.Stubs.opac) {
      case "deny": return true;
      case "throw": throw new IllegalStateException("stub OPAC failure");
      default: return false;
    }
  }
}
