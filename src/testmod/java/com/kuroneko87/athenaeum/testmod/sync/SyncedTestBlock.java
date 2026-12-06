package com.kuroneko87.athenaeum.testmod.sync;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class SyncedTestBlock extends Block implements EntityBlock {

  public SyncedTestBlock(Properties properties) {

    super(properties);
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {

    return new SyncedTestBlockEntity(pos, state);
  }
}
