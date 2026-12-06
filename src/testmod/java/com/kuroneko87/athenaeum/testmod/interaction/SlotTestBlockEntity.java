/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.interaction.ItemSlotInteraction;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * Drying-rack-shaped reference for {@link ItemSlotInteraction}: one slot over two handlers. Input takes logs only, up
 * to 16; output takes anything, up to 16. Routing (1.12 rack rule): the occupied handler, else input for logs and
 * output for everything else. Bedrock fails the interaction's validator. Callbacks log "insert|extract:&lt;n&gt; &lt;item&gt;".
 */
public class SlotTestBlockEntity extends BlockEntity implements Interactable {

  public final ItemStackHandler input = new ItemStackHandler(1) {

    @Override
    public int getSlotLimit(int slot) {

      return 16;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {

      return stack.is(ItemTags.LOGS);
    }
  };

  public final ItemStackHandler output = new ItemStackHandler(1) {

    @Override
    public int getSlotLimit(int slot) {

      return 16;
    }
  };

  public final List<String> log = new ArrayList<>();
  private ItemSlotInteraction.CreativePolicy policy = ItemSlotInteraction.CreativePolicy.CONSUME;
  private InteractionLayout<SlotTestBlockEntity> layout;

  /** A5.2: stage requirement key checked by {@link #canInteract}; {@code null} = ungated (every A3 test). */
  @javax.annotation.Nullable
  public net.minecraft.resources.ResourceLocation gate;

  @Override
  public boolean canInteract(net.minecraft.world.entity.player.Player player) {

    return this.gate == null || com.kuroneko87.athenaeum.api.stage.Stages.allowed(player, this.gate);
  }

  public SlotTestBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.SLOT_TEST_BLOCK_ENTITY.get(), pos, state);
  }

  public void setCreativePolicy(ItemSlotInteraction.CreativePolicy policy) {

    this.policy = policy;
    this.layout = null;
  }

  @Override
  public InteractionLayout<?> interactionLayout() {

    if (this.layout == null) {
      ItemSlotInteraction<SlotTestBlockEntity> slot = ItemSlotInteraction.<SlotTestBlockEntity>builder(0, this.input, this.output)
          .insertionIndex((context, held) -> {
            if (!this.input.getStackInSlot(0).isEmpty()) {
              return 0;
            }
            if (!this.output.getStackInSlot(0).isEmpty()) {
              return 1;
            }
            return held.is(ItemTags.LOGS) ? 0 : 1;
          })
          .validator(stack -> !stack.is(Items.BEDROCK))
          .creativePolicy(this.policy)
          .onInsert((context, stack) -> this.log.add("insert:" + stack.getCount() + " " + stack.getItem()))
          .onExtract((context, stack) -> this.log.add("extract:" + stack.getCount() + " " + stack.getItem()))
          .build();
      this.layout = InteractionLayout.builder(SlotTestBlockEntity.class)
          .add(InteractionZone.<SlotTestBlockEntity>builder("slot").box(0, 0, 0, 1, 1, 1).build(slot))
          .build();
    }
    return this.layout;
  }

  @Override
  public Direction interactionFacing(BlockState state) {

    return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
  }
}
