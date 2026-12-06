package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedFluidTank;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler;
import com.kuroneko87.athenaeum.api.capability.CapabilityLayout;
import com.kuroneko87.athenaeum.api.capability.FluidAccess;
import com.kuroneko87.athenaeum.api.capability.ItemAccess;
import com.kuroneko87.athenaeum.api.capability.RelativeSide;
import com.kuroneko87.athenaeum.api.inventory.CombinedItemHandler;
import com.kuroneko87.athenaeum.api.inventory.FilteredItemHandler;
import com.kuroneko87.athenaeum.api.inventory.ItemFilter;
import com.kuroneko87.athenaeum.api.inventory.LargeItemHandler;
import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import com.kuroneko87.athenaeum.api.inventory.ObservableItemHandler;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reference block entity for the A2.2 capability and inventory tests. Layout (relative to the block's facing):
 * <pre>
 *   TOP      input   insert only   (input accepts #minecraft:logs only, live tag)
 *   BOTTOM   output  extract only  (absolute: Direction.DOWN)
 *   FRONT    bin     full          (large: 10 stacks; external view capped to one max stack)
 *   LEFT     input+output combined, full
 *   BACK     tank    fill only, water only
 *   RIGHT    nothing
 *   unsided  input+output+bin, read only; tank read only
 * </pre>
 */
public class CapabilityTestBlockEntity extends SyncedBlockEntity {

  /**
   * Simulated module toggle (tests restore it).
   */
  public static final AtomicBoolean ENABLED = new AtomicBoolean(true);

  public final FilteredItemHandler input = new FilteredItemHandler(2, 64, ItemFilter.tag(ItemTags.LOGS));
  public final ObservableItemHandler output = new ObservableItemHandler(2);
  public final LargeItemHandler bin = new LargeItemHandler(1, LargeItemHandler.Limit.stacks(10));
  public final ObservableFluidTank tank = new ObservableFluidTank(4000);

  private final com.kuroneko87.athenaeum.api.capability.ManagedCapabilities capabilities;

  @SuppressWarnings("this-escape")
  public CapabilityTestBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.CAPABILITY_TEST_BLOCK_ENTITY.get(), pos, state);
    this.data.add("input", new SyncedItemHandler(this.input));
    this.data.add("output", new SyncedItemHandler(this.output));
    this.data.add("bin", new SyncedItemHandler(this.bin));
    this.data.add("tank", new SyncedFluidTank(this.tank));

    this.capabilities = this.exposeCapabilities(CapabilityLayout.builder()
        .items(RelativeSide.TOP, ItemAccess.insertOnly(this.input))
        .items(Direction.DOWN, ItemAccess.extractOnly(this.output))
        .items(RelativeSide.FRONT, ItemAccess.full(this.bin))
        .items(RelativeSide.LEFT, ItemAccess.full(CombinedItemHandler.of(this.input, this.output)))
        .fluids(RelativeSide.BACK, FluidAccess.fillOnly(this.tank).fillIf(fluid -> fluid.getFluid().isSame(Fluids.WATER)))
        .unsidedItems(ItemAccess.readOnly(CombinedItemHandler.of(this.input, this.output, this.bin)))
        .unsidedFluids(FluidAccess.readOnly(this.tank))
        .build()
    ).enabledWhen(ENABLED::get);
  }

  public int capabilityGeneration() {

    return this.capabilities.generation();
  }

  // ------------------------------------------------------------------ lifecycle diagnostics (unload test position only)

  private void diag(String event) {

    if (this.worldPosition.equals(InventoryGameTests.UNLOAD_POS)) {
      AthenaeumTestMod.LOGGER.info("[capdiag] {} instance={} removed={} generation={}", event,
          Integer.toHexString(System.identityHashCode(this)), this.isRemoved(), this.capabilities.generation());
    }
  }

  @Override
  public void onLoad() {

    super.onLoad();
    this.diag("onLoad");
  }

  @Override
  public void onChunkUnloaded() {

    super.onChunkUnloaded();
    this.diag("onChunkUnloaded");
  }

  @Override
  public void setRemoved() {

    super.setRemoved();
    this.diag("setRemoved");
  }

  @Override
  public void clearRemoved() {

    super.clearRemoved();
    this.diag("clearRemoved");
  }

  @Override
  public void invalidateCaps() {

    super.invalidateCaps();
    this.diag("invalidateCaps");
  }
}
