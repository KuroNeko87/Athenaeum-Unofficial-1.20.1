/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedInt;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler;
import com.kuroneko87.athenaeum.api.capability.CapabilityLayout;
import com.kuroneko87.athenaeum.api.capability.ItemAccess;
import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.interaction.ItemSlotInteraction;
import com.kuroneko87.athenaeum.api.inventory.ObservableItemHandler;
import com.kuroneko87.athenaeum.api.recipe.RecipeLookup;
import com.kuroneko87.athenaeum.api.render.Transform;
import com.kuroneko87.athenaeum.api.stage.Stages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One slot. Its contents and the drying progress are saved, loaded and sent to clients by {@link SyncedBlockEntity}
 * (only the values that changed).
 */
public class ShelfBlockEntity extends SyncedBlockEntity implements Interactable {

  public static final ResourceLocation STAGE_KEY = new ResourceLocation(ExampleShelves.MOD_ID, "shelf");
  private static final RecipeLookup<Container, DryingRecipe> RECIPES = RecipeLookup.of(ExampleShelves.DRYING, DryingRecipe::ingredient);

  // region:synced-data
  private final ObservableItemHandler items = new ObservableItemHandler(1, 16);
  private final SyncedInt progress = new SyncedInt(0);
  private final InteractionLayout<ShelfBlockEntity> layout;

  @SuppressWarnings("this-escape") // synced entries and capabilities are declared in the constructor
  public ShelfBlockEntity(BlockPos pos, BlockState state) {

    super(ExampleShelves.SHELF_BLOCK_ENTITY.get(), pos, state);
    this.data.add("items", new SyncedItemHandler(this.items));
    this.data.add("progress", this.progress);
    this.items.addListener((handler, slot) -> this.progress.set(0));

    // hoppers and pipes may only take items out, and only while the module is enabled
    this.exposeCapabilities(CapabilityLayout.builder()
        .unsidedItems(ItemAccess.extractOnly(this.items))
        .build()
    ).enabledWhen(() -> ExampleShelves.MODULES.isEnabled(ExampleShelves.SHELVES));
    // endregion:synced-data

    // region:interaction-layout
    // One click zone over the front half of the block (pixels, in the NORTH-facing frame; rotated with FACING):
    // right click inserts the held item or takes items out, sneak + scroll moves one item at a time.
    this.layout = InteractionLayout.builder(ShelfBlockEntity.class)
        .add(InteractionZone.<ShelfBlockEntity>builder("slot")
            .pixels(2, 2, 0, 14, 14, 8)
            .build(ItemSlotInteraction.<ShelfBlockEntity>builder(0, this.items)
                .display(Transform.translate(0.5, 0.5, 0.25).scale(0.5)) // where the stored item is drawn
                .build()))
        .build();
    // endregion:interaction-layout
  }

  @Override
  public InteractionLayout<?> interactionLayout() {

    return this.layout;
  }

  @Override
  public Direction interactionFacing(BlockState state) {

    return state.getValue(HorizontalDirectionalBlock.FACING);
  }

  // region:can-interact
  /** Decided on the server for every click and scroll; also used by the client for hints. */
  @Override
  public boolean canInteract(Player player) {

    return ExampleShelves.MODULES.isEnabled(ExampleShelves.SHELVES) && Stages.allowed(player, STAGE_KEY);
  }
  // endregion:can-interact

  void serverTick() {

    if (this.level == null) {
      return;
    }
    ItemStack stack = this.items.getStackInSlot(0);
    RECIPES.find(this.level, stack).ifPresent(recipe -> {
      if (this.progress.add(1) >= recipe.durationTicks()) {
        this.items.setStackInSlot(0, recipe.result().copyWithCount(stack.getCount() * recipe.result().getCount()));
      }
      this.setChanged();
    });
  }
}
