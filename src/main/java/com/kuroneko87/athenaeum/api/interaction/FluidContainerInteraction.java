/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * Fills or drains a device's fluid handler with the held fluid container (1.12 {@code InteractionBucketBase} over
 * {@code FluidUtilFix.interactWithFluidHandler}). Since 1.20.1-1.2.0 (D-A70; first consumers: Pyrotech's barrel,
 * compost bin, soaking pot and oil lamp).
 *
 * <h2>What Athenaeum does (the transaction)</h2>
 * Any item with a Forge fluid-handler capability works: vanilla buckets (Forge's bucket wrapper), modded buckets and
 * other Forge fluid containers. The transfer is Forge's {@link FluidUtil#interactWithFluidHandler}:
 * <ul>
 *   <li>The container empties into the handler if it can, otherwise fills from it; whatever amount the container and
 *       the handler agree on moves (partial transfers are allowed where the container allows them, for example a
 *       container holding 1000 mB that can leave less), and nothing is created or lost: the handler gains exactly what
 *       the container loses, and the reverse.</li>
 *   <li>The changed container replaces the held one, or, when the player held a stack of several, goes to the
 *       inventory or is dropped at the player when the inventory is full (the "remainder").</li>
 *   <li>In creative mode the held container stays unchanged.</li>
 *   <li>Runs only on the logical server, like every {@link Interaction}; the handler is checked with a simulated
 *       transfer before anything executes, and nothing changes when the transfer cannot complete.</li>
 *   <li>The fluid type's fill or empty sound plays (Forge's container rule).</li>
 * </ul>
 * Passes ({@link InteractionResult#PASS}) when the held item is not a fluid container, when the eligibility rule
 * refuses, or when nothing moved, so a zone behind it can act.
 *
 * <h2>What the consumer decides (the rules)</h2>
 * <ul>
 *   <li>Which handler: pass the device's <b>outside</b> handler (for example an
 *       {@link com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank} itself, whose outside rules then apply to
 *       players too), never its internal view.</li>
 *   <li>Eligibility: {@link #onlyIf} for rules about the device and the held container; zone gating
 *       ({@code enabledWhen}, stages) as for any zone.</li>
 *   <li>Consequences (hot fluids, splashing, recipes): react through the tank's listeners, which see the transfer as an
 *       ordinary outside fill or drain.</li>
 * </ul>
 *
 * @param <T> the device's block entity type
 */
public final class FluidContainerInteraction<T extends BlockEntity> implements Interaction<T> {

  private final Function<T, IFluidHandler> handler;
  private final BiPredicate<T, ItemStack> eligible;

  /**
   * @param handler returns the device's outside fluid handler for a block entity
   */
  public FluidContainerInteraction(Function<T, IFluidHandler> handler) {

    this(handler, (blockEntity, held) -> true);
  }

  private FluidContainerInteraction(Function<T, IFluidHandler> handler, BiPredicate<T, ItemStack> eligible) {

    this.handler = Objects.requireNonNull(handler);
    this.eligible = eligible;
  }

  /**
   * @param rule tested with the block entity and the held container before any transfer; false passes
   * @return a copy that also requires {@code rule}
   */
  public FluidContainerInteraction<T> onlyIf(BiPredicate<T, ItemStack> rule) {

    return new FluidContainerInteraction<>(this.handler, this.eligible.and(Objects.requireNonNull(rule)));
  }

  @Override
  public InteractionResult interact(InteractionContext<T> context) {

    ItemStack held = context.heldItem();

    if (held.isEmpty() || FluidUtil.getFluidHandler(held).resolve().isEmpty()) {
      return InteractionResult.PASS;
    }
    if (!this.eligible.test(context.blockEntity(), held)) {
      return InteractionResult.PASS;
    }
    IFluidHandler target = this.handler.apply(context.blockEntity());

    if (target == null) {
      return InteractionResult.PASS;
    }
    return FluidUtil.interactWithFluidHandler(context.player(), context.hand(), target)
        ? InteractionResult.SUCCESS : InteractionResult.PASS;
  }
}
