/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.capability;

import com.kuroneko87.athenaeum.internal.capability.GuardedFluidHandler;
import com.kuroneko87.athenaeum.internal.capability.GuardedItemHandler;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Runtime side of a {@link CapabilityLayout} for one block entity: hands out item and fluid capabilities and keeps
 * them from outliving the state they were created for (A2.2, successor of the hand-written 1.12
 * {@code hasCapability}/{@code getCapability} pairs).
 *
 * <h2>Lifecycle</h2>
 * <ul>
 *   <li><b>Invalidation:</b> {@link #invalidate()} invalidates every {@link LazyOptional} handed out and starts a new
 *       generation. It runs when the block entity is removed or its chunk unloads (Forge's {@code invalidateCaps}),
 *       when the block's facing changes and the layout has relative faces ({@link #onBlockStateChanged}), and on
 *       request.</li>
 *   <li><b>Recreation:</b> the next query after an invalidation creates new capabilities, unless the block entity is
 *       removed. This covers {@code clearRemoved()} (Forge does not revive capabilities itself) and a replaced block
 *       entity, which has its own instance.</li>
 *   <li><b>Stale references:</b> handlers obtained earlier keep working only while their generation is current, the
 *       block entity is not removed and the {@linkplain #enabledWhen enable condition} holds. Otherwise they report
 *       no slots or tanks and refuse every operation, so a caller that kept a resolved handler can never modify a
 *       removed, unloaded, rotated or disabled block entity.</li>
 *   <li><b>Server authority:</b> handlers on a client-side block entity are read-only.</li>
 *   <li><b>Module disabling:</b> while the enable condition is false, queries return nothing and existing handlers are
 *       inert. Module state is fixed for a game session (Athenaeum modules need a restart), so this needs no event.</li>
 * </ul>
 *
 * <p>{@link com.kuroneko87.athenaeum.api.blockentity.SyncedBlockEntity} wires the three hooks. Other block entities
 * call {@link #get} from {@code getCapability}, {@link #invalidate} from an {@code invalidateCaps} override and
 * {@link #onBlockStateChanged} from a {@code setBlockState} override.
 */
public final class ManagedCapabilities {

  private static final int UNSIDED = 6;

  private final BlockEntity owner;
  private final CapabilityLayout layout;
  private Function<BlockState, Direction> facing = ManagedCapabilities::defaultFacing;
  private BooleanSupplier enabled = () -> true;
  private final LazyOptional<?>[] items = new LazyOptional<?>[7];
  private final LazyOptional<?>[] fluids = new LazyOptional<?>[7];
  private int generation;
  private Direction lastFacing;

  private ManagedCapabilities(BlockEntity owner, CapabilityLayout layout) {

    this.owner = owner;
    this.layout = layout;
  }

  /**
   * Creates the runtime for one block entity. Call once, in its constructor ({@code SyncedBlockEntity#exposeCapabilities}
   * does this and wires the hooks).
   *
   * @param owner  the block entity whose state guards the handlers (removal, side, facing)
   * @param layout the faces and their access rules
   */
  public static ManagedCapabilities create(BlockEntity owner, CapabilityLayout layout) {

    return new ManagedCapabilities(owner, layout);
  }

  /**
   * How to read the block's facing for {@link RelativeSide} faces. Default: {@code horizontal_facing}, then a
   * horizontal {@code facing}, else north.
   */
  public ManagedCapabilities facing(Function<BlockState, Direction> facing) {

    this.facing = facing;
    return this;
  }

  /**
   * Capabilities exist only while this holds (e.g. the owning module is enabled).
   */
  public ManagedCapabilities enabledWhen(BooleanSupplier enabled) {

    this.enabled = enabled;
    return this;
  }

  /**
   * Answers a capability query: item or fluid handler for that face per the layout, or empty. Returns the same
   * {@link LazyOptional} until the next invalidation. Safe on both sides (client handlers are read-only).
   */
  @SuppressWarnings("unchecked")
  public <T> LazyOptional<T> get(Capability<T> capability, @Nullable Direction side) {

    if (this.owner.isRemoved() || !this.enabled.getAsBoolean()) {
      return LazyOptional.empty();
    }
    boolean item = capability == ForgeCapabilities.ITEM_HANDLER;

    if (!item && capability != ForgeCapabilities.FLUID_HANDLER) {
      return LazyOptional.empty();
    }
    // also catches a rotation that bypassed setBlockState (defensive; the hook is the normal path)
    this.onBlockStateChanged(this.owner.getBlockState());
    Direction currentFacing = this.lastFacing;
    int index = side == null ? UNSIDED : side.get3DDataValue();
    LazyOptional<?>[] cache = item ? this.items : this.fluids;
    LazyOptional<?> cached = cache[index];

    if (cached != null && cached.isPresent()) {
      return (LazyOptional<T>) cached;
    }
    LazyOptional<?> created;

    if (item) {
      ItemAccess access = this.layout.items(side, currentFacing);

      if (access == null) {
        return LazyOptional.empty();
      }
      GuardedItemHandler handler = new GuardedItemHandler(access, this.liveCheck(), this.mutableCheck());
      created = LazyOptional.of(() -> handler);
    } else {
      FluidAccess access = this.layout.fluids(side, currentFacing);

      if (access == null) {
        return LazyOptional.empty();
      }
      GuardedFluidHandler handler = new GuardedFluidHandler(access, this.liveCheck(), this.mutableCheck());
      created = LazyOptional.of(() -> handler);
    }
    cache[index] = created;
    return (LazyOptional<T>) created;
  }

  /**
   * Invalidates everything handed out so far; the next query creates fresh capabilities.
   */
  public void invalidate() {

    this.generation++;

    for (int i = 0; i < this.items.length; i++) {
      if (this.items[i] != null) {
        this.items[i].invalidate();
        this.items[i] = null;
      }
      if (this.fluids[i] != null) {
        this.fluids[i].invalidate();
        this.fluids[i] = null;
      }
    }
  }

  /**
   * Recreates orientation-dependent capabilities when the facing changed.
   */
  public void onBlockStateChanged(BlockState state) {

    Direction newFacing = this.facing.apply(state);

    if (this.lastFacing != null && newFacing != this.lastFacing && this.layout.orientationDependent()) {
      this.invalidate();
    }
    this.lastFacing = newFacing;
  }

  /**
   * Generation of the current capabilities; increases on every invalidation.
   */
  public int generation() {

    return this.generation;
  }

  private BooleanSupplier liveCheck() {

    int created = this.generation;
    return () -> created == this.generation && !this.owner.isRemoved() && this.enabled.getAsBoolean();
  }

  private BooleanSupplier mutableCheck() {

    return () -> {
      Level level = this.owner.getLevel();
      return level != null && !level.isClientSide();
    };
  }

  private static Direction defaultFacing(BlockState state) {

    if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
      return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
    }
    if (state.hasProperty(BlockStateProperties.FACING)) {
      Direction direction = state.getValue(BlockStateProperties.FACING);

      if (direction.getAxis() != Direction.Axis.Y) {
        return direction;
      }
    }
    return Direction.NORTH;
  }
}
