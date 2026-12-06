/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler;
import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.interaction.ItemSlotInteraction;
import com.kuroneko87.athenaeum.api.inventory.ObservableItemHandler;
import com.kuroneko87.athenaeum.api.render.Transform;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The A4 reference block (ARCHITECTURE §4.6 "4-slot shelf"): four synced item slots on the front face, each an
 * {@link ItemSlotInteraction} with a display transform, drawn by Athenaeum's generic {@code InteractableRenderer}.
 * Quadrant layout as in the A3 tests (x0y0, x1y0, x0y1, x1y1).
 */
public class DisplayShelfBlockEntity extends SyncedBlockEntity implements Interactable {

  public static final String[] IDS = {"x0y0", "x1y0", "x0y1", "x1y1"};
  private static final double[][] CENTRES = {{0.25, 0.25}, {0.75, 0.25}, {0.25, 0.75}, {0.75, 0.75}};

  public final ObservableItemHandler items = new ObservableItemHandler(4, 64);
  private final InteractionLayout<DisplayShelfBlockEntity> layout;

  @SuppressWarnings("this-escape") // vanilla pattern: entries registered in the constructor
  public DisplayShelfBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.DISPLAY_SHELF_BLOCK_ENTITY.get(), pos, state);
    this.data.add("items", new SyncedItemHandler(this.items));
    InteractionLayout.Builder<DisplayShelfBlockEntity> b = InteractionLayout.builder(DisplayShelfBlockEntity.class);

    for (int i = 0; i < 4; i++) {
      double x = CENTRES[i][0];
      double y = CENTRES[i][1];
      b.add(InteractionZone.<DisplayShelfBlockEntity>builder(IDS[i]).box(x - 0.25, y - 0.25, 0, x + 0.25, y + 0.25, 0.25)
          .build(ItemSlotInteraction.<DisplayShelfBlockEntity>builder(i, this.items)
              .display(Transform.translate(x, y, -0.1875).scale(0.375))
              .build()));
    }
    this.layout = b.build();
  }

  @Override
  public InteractionLayout<?> interactionLayout() {

    return this.layout;
  }

  @Override
  public Direction interactionFacing(BlockState state) {

    return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
  }
}
