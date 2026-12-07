/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inventory;

import com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler;
import com.kuroneko87.athenaeum.api.capability.CapabilityLayout;
import com.kuroneko87.athenaeum.api.capability.ItemAccess;
import com.kuroneko87.athenaeum.api.inventory.ItemFilter;
import com.kuroneko87.athenaeum.api.inventory.LifoItemHandler;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.state.BlockState;

/** A campfire-like LIFO of 4 logs, synced and exposed on every side to automation. */
public class LifoTestBlockEntity extends SyncedBlockEntity {

  public final LifoItemHandler stack = new LifoItemHandler(4, ItemFilter.tag(ItemTags.LOGS));

  @SuppressWarnings("this-escape")
  public LifoTestBlockEntity(BlockPos pos, BlockState state) {

    super(AthenaeumTestMod.LIFO_TEST_BLOCK_ENTITY.get(), pos, state);
    this.data.add("stack", new SyncedItemHandler(this.stack));
    this.exposeCapabilities(CapabilityLayout.builder().unsidedItems(ItemAccess.full(this.stack)).build());
  }
}
