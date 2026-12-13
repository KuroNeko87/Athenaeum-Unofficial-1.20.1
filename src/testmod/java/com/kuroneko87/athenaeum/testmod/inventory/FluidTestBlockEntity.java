/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedFluidTank;
import com.kuroneko87.athenaeum.api.capability.CapabilityLayout;
import com.kuroneko87.athenaeum.api.capability.FluidAccess;
import com.kuroneko87.athenaeum.api.interaction.FluidContainerInteraction;
import com.kuroneko87.athenaeum.api.interaction.Interactable;
import com.kuroneko87.athenaeum.api.interaction.InteractionLayout;
import com.kuroneko87.athenaeum.api.interaction.InteractionZone;
import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Reference device for the 1.2.0 fluid contracts (D-A69, D-A70). A 4000 mB tank that accepts any fluid internally;
 * outside, only fluids in {@code #minecraft:water}, and nothing while {@link #locked}. Faces: TOP full access; unsided
 * read only. One zone (the whole block): {@link FluidContainerInteraction} on the tank, refused while
 * {@link #refuseContainers}. Logs every mutation as {@code KIND:amount fluid:inside|outside} and counts observations.
 */
public class FluidTestBlockEntity extends SyncedBlockEntity implements Interactable {

  public final ObservableFluidTank tank = new ObservableFluidTank(4000);
  public final List<String> mutations = new ArrayList<>();
  public int observations;
  public boolean locked;
  public boolean refuseContainers;
  private InteractionLayout<FluidTestBlockEntity> layout;

  @SuppressWarnings("this-escape")
  public FluidTestBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.FLUID_TEST_BLOCK_ENTITY.get(), pos, state);
    this.tank.outsideFillIf(FluidAccess.inTag(FluidTags.WATER))
        .outsideFillIf(fluid -> !this.locked)
        .outsideDrainIf(fluid -> !this.locked)
        .addListener(t -> this.observations++)
        .addMutationListener((t, m) -> this.mutations.add(describe(m)));
    this.data.add("tank", new SyncedFluidTank(this.tank));
    this.exposeCapabilities(CapabilityLayout.builder()
        .fluids(Direction.UP, FluidAccess.full(this.tank))
        .unsidedFluids(FluidAccess.readOnly(this.tank))
        .build());
  }

  public static String describe(ObservableFluidTank.Mutation m) {

    return m.kind() + ":" + m.fluid().getAmount() + " " + net.minecraftforge.registries.ForgeRegistries.FLUIDS.getKey(m.fluid().getFluid()).getPath()
        + ":" + (m.internal() ? "inside" : "outside");
  }

  @Override
  public InteractionLayout<?> interactionLayout() {

    if (this.layout == null) {
      this.layout = InteractionLayout.builder(FluidTestBlockEntity.class)
          .add(InteractionZone.<FluidTestBlockEntity>builder("fluid").box(0, 0, 0, 1, 1, 1)
              .build(new FluidContainerInteraction<FluidTestBlockEntity>(be -> be.tank).onlyIf((be, held) -> !be.refuseContainers)))
          .build();
    }
    return this.layout;
  }

  @Override
  public Direction interactionFacing(BlockState state) {

    return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
  }
}
