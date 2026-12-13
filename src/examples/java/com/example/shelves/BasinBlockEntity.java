/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedFluidTank;
import com.kuroneko87.athenaeum.api.capability.CapabilityLayout;
import com.kuroneko87.athenaeum.api.capability.FluidAccess;
import com.kuroneko87.athenaeum.api.interaction.FluidContainerInteraction;
import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * A 2000 mB basin for fluids in {@code #minecraft:water}. Buckets fill and empty it; pipes may only fill it from above,
 * and nothing goes in or out while it is covered. An outside fill splashes; {@link #evaporate} is the basin's own use.
 */
public class BasinBlockEntity extends SyncedBlockEntity implements Interactable {

  // region:fluid-tank
  private final ObservableFluidTank tank = new ObservableFluidTank(2000, FluidAccess.inTag(FluidTags.WATER));
  private boolean covered;
  private final InteractionLayout<BasinBlockEntity> layout;

  @SuppressWarnings("this-escape") // listeners, synced entries and capabilities are declared in the constructor
  public BasinBlockEntity(BlockPos pos, BlockState state) {

    super(ExampleShelves.BASIN_BLOCK_ENTITY.get(), pos, state);
    // outside rules: pipes and buckets alike; the basin's own transfers use tank.internal() and ignore them
    this.tank.outsideFillIf(fluid -> !this.covered).outsideDrainIf(fluid -> !this.covered);
    // gameplay reaction: only real transfers, never a world load or a client update
    this.tank.addMutationListener((tank, mutation) -> {
      if (mutation.kind() == ObservableFluidTank.Kind.FILL && !mutation.internal() && this.level != null) {
        this.level.playSound(null, this.worldPosition, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.5f, 1.0f);
      }
    });
    this.data.add("tank", new SyncedFluidTank(this.tank)); // saved and synced; loading is not a mutation
    this.exposeCapabilities(CapabilityLayout.builder()
        .fluids(Direction.UP, FluidAccess.fillOnly(this.tank)) // a face rule adds to the tank's outside rules
        .build());
    // buckets and other fluid containers, through the tank's outside rules
    this.layout = InteractionLayout.builder(BasinBlockEntity.class)
        .add(InteractionZone.<BasinBlockEntity>builder("fluid").pixels(0, 0, 0, 16, 16, 16)
            .build(new FluidContainerInteraction<>(basin -> basin.tank)))
        .build();
  }

  /** The basin's own use: drains through the internal view, so the cover does not stop it. */
  public void evaporate(int millibuckets) {

    this.tank.internal().drain(millibuckets, IFluidHandler.FluidAction.EXECUTE);
  }
  // endregion:fluid-tank

  public void setCovered(boolean covered) {

    this.covered = covered;
  }

  @Override
  public InteractionLayout<?> interactionLayout() {

    return this.layout;
  }

  @Override
  public Direction interactionFacing(BlockState state) {

    return Direction.NORTH;
  }
}
