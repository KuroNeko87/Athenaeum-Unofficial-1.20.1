/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionContext;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionType;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * A chopping-block-like tool interaction written as a plain {@code Interaction} lambda, with no library class beyond
 * the core: right click with an axe counts a hit, damages the axe by one (not in creative) and starts a 10-tick
 * cooldown through {@link Interactable#interactionCooldown()}. Any other item passes.
 */
public class ToolTestBlockEntity extends BlockEntity implements Interactable {

  public static final int COOLDOWN_TICKS = 10;

  public int hits;
  private long readyAt;
  private final InteractionLayout<ToolTestBlockEntity> layout = InteractionLayout.builder(ToolTestBlockEntity.class)
      .add(InteractionZone.<ToolTestBlockEntity>builder("chop").pixels(0, 8, 0, 16, 16, 16).types(InteractionType.USE)
          .build(ToolTestBlockEntity::chop))
      .build();

  public ToolTestBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.TOOL_TEST_BLOCK_ENTITY.get(), pos, state);
  }

  private static InteractionResult chop(InteractionContext<ToolTestBlockEntity> context) {

    ItemStack held = context.heldItem();

    if (!held.is(ItemTags.AXES)) {
      return InteractionResult.PASS;
    }
    ToolTestBlockEntity be = context.blockEntity();
    be.hits++;
    be.readyAt = context.level().getGameTime() + COOLDOWN_TICKS;

    if (!context.isCreative()) {
      held.hurtAndBreak(1, context.player(), player -> player.broadcastBreakEvent(context.hand()));
    }
    return InteractionResult.SUCCESS;
  }

  @Override
  public InteractionLayout<?> interactionLayout() {

    return this.layout;
  }

  @Override
  public Direction interactionFacing(BlockState state) {

    return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
  }

  @Override
  public int interactionCooldown() {

    return this.level == null ? 0 : (int) Math.max(0, this.readyAt - this.level.getGameTime());
  }
}
