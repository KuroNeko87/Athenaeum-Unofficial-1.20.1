package dev.ftb.mods.ftbchunks.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;

public interface ClaimedChunkManager {
  /** true = prevent */
  default boolean shouldPreventInteraction(Entity actor, InteractionHand hand, BlockPos pos, Protection protection, Entity targetEntity) {
    stubcontrol.Stubs.ftbCalls++;
    if (protection != Protection.INTERACT_BLOCK) throw new IllegalArgumentException("expected INTERACT_BLOCK, got " + protection);
    switch (stubcontrol.Stubs.ftb) {
      case "deny": return true;
      case "throw": throw new IllegalStateException("stub FTB failure");
      default: return false;
    }
  }
}
