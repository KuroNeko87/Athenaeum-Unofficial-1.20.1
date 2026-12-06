package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.inventory.ItemHandlers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Horizontal-facing block for {@link CapabilityTestBlockEntity}; drops its contents when broken.
 */
public class CapabilityTestBlock extends Block implements EntityBlock {

  @SuppressWarnings("this-escape") // vanilla pattern
  public CapabilityTestBlock(Properties properties) {

    super(properties);
    this.registerDefaultState(this.stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.NORTH));
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {

    builder.add(BlockStateProperties.HORIZONTAL_FACING);
  }

  @Override
  public BlockState getStateForPlacement(BlockPlaceContext context) {

    return this.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {

    return new CapabilityTestBlockEntity(pos, state);
  }

  @Override
  @SuppressWarnings("deprecation")
  public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {

    if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CapabilityTestBlockEntity be) {
      ItemHandlers.dropContents(level, pos, be.input, be.output, be.bin);
    }
    super.onRemove(state, level, pos, newState, moved);
  }
}
