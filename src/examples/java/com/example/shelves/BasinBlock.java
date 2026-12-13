/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.kuroneko87.athenaeum.api.interaction.Interactions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** A water basin: the fluid example of the developer guide (section 4). */
public class BasinBlock extends Block implements EntityBlock {

  public BasinBlock(Properties properties) {

    super(properties);
  }

  @Override
  @SuppressWarnings("deprecation")
  public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {

    return Interactions.use(state, level, pos, player, hand, hit);
  }

  @Override
  public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {

    return new BasinBlockEntity(pos, state);
  }
}
