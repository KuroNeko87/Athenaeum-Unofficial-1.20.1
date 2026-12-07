/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.inventory.ItemHandlers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Block for {@link LifoTestBlockEntity} (1.1.0 LifoItemHandler tests); drops its contents when broken. */
public class LifoTestBlock extends Block implements EntityBlock {

  public LifoTestBlock(Properties properties) {

    super(properties);
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {

    return new LifoTestBlockEntity(pos, state);
  }

  @Override
  @SuppressWarnings("deprecation")
  public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {

    if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof LifoTestBlockEntity be) {
      ItemHandlers.dropContents(level, pos, be.stack);
    }
    super.onRemove(state, level, pos, newState, moved);
  }
}
