/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.blockentity;

import com.kuroneko87.athenaeum.api.blockentity.data.SyncedDataSet;
import com.kuroneko87.athenaeum.api.capability.CapabilityLayout;
import com.kuroneko87.athenaeum.api.capability.ManagedCapabilities;
import net.minecraft.core.Direction;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashSet;

/**
 * Block entity with persisted, server-to-client synchronized data (successor of 1.12/1.16
 * {@code TileEntityDataBase} and of 1.12 {@code TileEntityBase}, D-A13).
 *
 * <ul>
 *   <li>Add entries to {@link #data} in the constructor.</li>
 *   <li>Saving, loading and the chunk's full update tag are handled here. Override {@code saveAdditional} /
 *       {@code load} only for extra non-synced fields, and call {@code super}.</li>
 *   <li>Changes are sent as deltas at the end of the server tick to players tracking the chunk; a player who starts
 *       tracking the chunk later gets the full state with the chunk (fixes upstream d4d15a1 without a dimension-wide
 *       broadcast).</li>
 *   <li>Any change marks the block entity changed (saved with the chunk).</li>
 *   <li>Item and fluid capabilities: call {@link #exposeCapabilities} in the constructor; the invalidation and rotation
 *       hooks of {@link ManagedCapabilities} are wired here.</li>
 * </ul>
 */
public abstract class SyncedBlockEntity extends BlockEntity implements ISyncedDataHost {

  /**
   * The synced entries of this block entity. Add them in the constructor only (the set freezes on first save, load or
   * sync); change values on the logical server.
   */
  protected final SyncedDataSet data = new SyncedDataSet();
  private ManagedCapabilities capabilities;

  /**
   * Creates the block entity; subclasses add their entries to {@link #data} and call {@link #exposeCapabilities} here.
   */
  @SuppressWarnings("this-escape") // the listener is only invoked after construction
  protected SyncedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {

    super(type, pos, state);
    this.data.onChange(this::setChanged);
  }

  /**
   * Exposes item and fluid capabilities by {@code layout}. Call once, in the constructor.
   *
   * @return the runtime, for {@code enabledWhen} / {@code facing} configuration
   */
  protected final ManagedCapabilities exposeCapabilities(CapabilityLayout layout) {

    if (this.capabilities != null) {
      throw new IllegalStateException("capabilities already exposed");
    }
    this.capabilities = ManagedCapabilities.create(this, layout);
    return this.capabilities;
  }

  @Override
  public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> capability, @Nullable Direction side) {

    if (this.capabilities != null) {
      LazyOptional<T> result = this.capabilities.get(capability, side);

      if (result.isPresent()) {
        return result;
      }
    }
    return super.getCapability(capability, side);
  }

  @Override
  public void invalidateCaps() {

    super.invalidateCaps();
    this.newCapabilityGeneration();
  }

  /**
   * Also invalidates directly (not only through Forge's {@code invalidateCaps}): a chunk brought back from memory revives
   * the same block entity through {@code clearRemoved()}, and handlers handed out before must stay dead (found by
   * InventoryGameTests#invRealChunkUnloadReload, run 20261204-134131).
   */
  @Override
  public void clearRemoved() {

    super.clearRemoved();
    this.newCapabilityGeneration();
    BlockEntitySync.track(this); // a revived block entity syncs again (no-op before it has a server level)
  }

  private void newCapabilityGeneration() {

    if (this.capabilities != null) {
      this.capabilities.invalidate();
    }
  }

  @Override
  @SuppressWarnings("deprecation") // Mojang marks setBlockState deprecated for callers; overriding it is the hook
  public void setBlockState(BlockState state) {

    super.setBlockState(state);

    if (this.capabilities != null) {
      this.capabilities.onBlockStateChanged(state);
    }
  }

  @Override
  public final SyncedDataSet syncedData() {

    return this.data;
  }

  @Override
  public void onLoad() {

    super.onLoad();
    BlockEntitySync.track(this);
  }

  @Override
  public void setRemoved() {

    super.setRemoved();
    BlockEntitySync.untrack(this);
  }

  @Override
  public void onChunkUnloaded() {

    super.onChunkUnloaded();
    BlockEntitySync.untrack(this);
  }

  @Override
  protected void saveAdditional(CompoundTag tag) {

    super.saveAdditional(tag);
    this.data.save(tag);
  }

  @Override
  public void load(CompoundTag tag) {

    super.load(tag);
    this.data.load(tag);
  }

  /**
   * Full state, sent with the chunk.
   */
  @Override
  public CompoundTag getUpdateTag() {

    return this.saveWithoutMetadata();
  }

  @Override
  public void handleUpdateTag(CompoundTag tag) {

    this.load(tag);
    this.onSyncedDataReceived(new LinkedHashSet<>(this.data.names()));
  }

  /**
   * Full state for explicit block updates ({@code Level#sendBlockUpdated}), e.g. when the block entity is placed.
   */
  @Override
  public Packet<ClientGamePacketListener> getUpdatePacket() {

    return ClientboundBlockEntityDataPacket.create(this);
  }

  @Override
  public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet) {

    CompoundTag tag = packet.getTag();

    if (tag != null) {
      this.handleUpdateTag(tag);
    }
  }
}
