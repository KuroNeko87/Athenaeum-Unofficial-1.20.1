package com.kuroneko87.athenaeum.testmod.sync;

import com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity;
import com.kuroneko87.athenaeum.api.blockentity.data.*;
import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import com.kuroneko87.athenaeum.api.inventory.ObservableItemHandler;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Block entity with one entry of every A2.1 type (SyncGameTests, client sync check).
 */
public class SyncedTestBlockEntity extends SyncedBlockEntity {

  public enum Mode { IDLE, WORKING, DONE }

  public final SyncedBoolean flag = this.data.add("flag", new SyncedBoolean(false));
  public final SyncedInt count = this.data.add("count", new SyncedInt(0));
  public final SyncedFloat speed = this.data.add("speed", new SyncedFloat(0f));
  public final SyncedString label = this.data.add("label", new SyncedString(""));
  public final SyncedEnum<Mode> mode = this.data.add("mode", new SyncedEnum<>(Mode.class, Mode.IDLE));
  public final SyncedItemStack stack = this.data.add("stack", new SyncedItemStack());
  public final SyncedItemHandler items = this.data.add("items", new SyncedItemHandler(new ObservableItemHandler(3)));
  public final SyncedFluidTank tank = this.data.add("tank", new SyncedFluidTank(new ObservableFluidTank(4000)));
  public final SyncedInt slow = this.data.add("slow", new SyncedInt(0, 5));

  /**
   * Client side: entry names received so far (cleared by readers).
   */
  public final Set<String> received = new LinkedHashSet<>();

  public SyncedTestBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.SYNCED_TEST_BLOCK_ENTITY.get(), pos, state);
  }

  @Override
  public void onSyncedDataReceived(Set<String> changed) {

    this.received.addAll(changed);
  }
}
