/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

import com.kuroneko87.athenaeum.api.render.DisplayTransform;
import com.kuroneko87.athenaeum.api.render.Transform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import net.minecraftforge.items.IItemHandler;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * One item slot backed by one or more handlers (1.12 {@code InteractionItemStack}). The device's own handlers are
 * passed in, so their filters, limits and observers apply to players exactly as they do to automation.
 *
 * <h2>Behaviour (1.12)</h2>
 * <ul>
 *   <li><b>Right click, empty hand:</b> extracts the whole slot from the first non-empty handler into the player's
 *       inventory; what does not fit is dropped on top of the block. Pickup sound (0.25, blocks).</li>
 *   <li><b>Right click, item in hand:</b> inserts as many as the chosen handler accepts (partial insertion) into the
 *       handler picked by {@link Builder#insertionIndex}; the held stack shrinks by the amount actually inserted.</li>
 *   <li><b>Scroll down:</b> extracts one item, no sound.</li>
 *   <li><b>Scroll up:</b> inserts one item from the held stack; if the slot is occupied and the held stack does not fit,
 *       from the first stack in the player's main inventory that does.</li>
 *   <li>Returns PASS when nothing moved (the next zone may act), SUCCESS otherwise.</li>
 * </ul>
 *
 * <h2>Guarantees</h2>
 * <ul>
 *   <li>Items are moved, never copied: the handler receives a copy of exactly the amount the player loses, and the
 *       player receives exactly what was extracted (inventory first, the rest as one item entity).</li>
 *   <li>Callbacks ({@link Builder#onInsert}, {@link Builder#onExtract}) and feedback run only when something moved and
 *       receive a copy holding the quantity actually transferred. (1.12 could call {@code onInsert} with zero items
 *       when a scroll insertion failed; fixed.)</li>
 *   <li>Creative behaviour is the consumer's choice ({@link CreativePolicy}); the default is 1.12's.</li>
 * </ul>
 *
 * <h2>Display (A4)</h2>
 * {@link Builder#display} declares where the stored item is drawn (canonical space, {@link Transform}); without it the
 * slot is not drawn. The client's {@code ItemSlotRenderer} reads {@link #displayedStack()}, {@link #displayTransform},
 * {@link #textOffset()} and {@link #isValidForDisplay} (the held-item ghost, 1.12 {@code isItemStackValid}).
 *
 * @param <T> the block entity type
 */
public final class ItemSlotInteraction<T extends BlockEntity> implements Interaction<T> {

  /** What happens to the held stack when a creative player inserts it. */
  public enum CreativePolicy {
    /** 1.12: the held stack shrinks, as in survival. */
    CONSUME,
    /** Vanilla convention: the held stack is kept; the device still receives the items. */
    KEEP
  }

  /** Chooses the handler (index into the handler list) that receives an insertion. */
  @FunctionalInterface
  public interface InsertionIndex<T extends BlockEntity> {

    /**
     * @param context the server-side request
     * @param held    the held stack (do not modify)
     * @return the index into the interaction's handler list; out-of-range values insert nothing
     */
    int index(InteractionContext<T> context, ItemStack held);
  }

  /** How many items of {@code stack} one insertion offers; default: one for scroll, the whole stack otherwise. */
  @FunctionalInterface
  public interface InsertCount {

    /**
     * @param type  use or scroll
     * @param stack the held stack (do not modify)
     * @return how many items to offer, clamped to the stack size; 0 offers nothing
     */
    int count(InteractionType type, ItemStack stack);
  }

  private final List<IItemHandler> handlers;
  private final int slot;
  private final InsertionIndex<T> insertionIndex;
  private final InsertCount insertCount;
  private final Predicate<ItemStack> validator;
  private final CreativePolicy creativePolicy;
  private final BiConsumer<InteractionContext<T>, ItemStack> onInsert;
  private final BiConsumer<InteractionContext<T>, ItemStack> onExtract;
  private final boolean extractSound;
  private final double dropOffsetY;
  @Nullable
  private final DisplayTransform display;
  private final Vec3 textOffset;

  private ItemSlotInteraction(Builder<T> b) {

    this.handlers = List.copyOf(b.handlers);
    this.slot = b.slot;
    this.insertionIndex = b.insertionIndex;
    this.insertCount = b.insertCount;
    this.validator = b.validator;
    this.creativePolicy = b.creativePolicy;
    this.onInsert = b.onInsert;
    this.onExtract = b.onExtract;
    this.extractSound = b.extractSound;
    this.dropOffsetY = b.dropOffsetY;
    this.display = b.display;
    this.textOffset = b.textOffset;
  }

  /**
   * @param slot     the slot index, the same in every handler
   * @param handlers the handlers, searched in order (for the drying rack: input, output)
   */
  public static <T extends BlockEntity> Builder<T> builder(int slot, IItemHandler... handlers) {

    return new Builder<>(slot, List.of(handlers));
  }

  /** The first non-empty stack in the slot across the handlers (for renderers and tooltips); do not modify it. */
  public ItemStack displayedStack() {

    for (IItemHandler handler : this.handlers) {
      ItemStack stack = handler.getStackInSlot(this.slot);

      if (!stack.isEmpty()) {
        return stack;
      }
    }
    return ItemStack.EMPTY;
  }

  /** Whether this slot is drawn (a display transform was declared). */
  public boolean hasDisplay() {

    return this.display != null;
  }

  /** Where {@code stack} is drawn, in canonical space; {@code null} without a display. Called every frame. */
  @Nullable
  public Transform displayTransform(ItemStack stack) {

    return this.display == null ? null : this.display.transform(stack);
  }

  /** Quantity text position relative to the display translation (1.12 item zones: +0.1 Y). */
  public Vec3 textOffset() {

    return this.textOffset;
  }

  /** Whether a held item may be shown as a ghost in this empty slot (1.12 {@code isItemStackValid}: the validator). */
  public boolean isValidForDisplay(ItemStack held) {

    return !held.isEmpty() && this.validator.test(held);
  }

  /** @return whether the slot is empty in every handler (equivalently, {@link #displayedStack()} is empty) */
  public boolean isEmpty() {

    return this.displayedStack().isEmpty();
  }

  @Override
  public InteractionResult interact(InteractionContext<T> context) {

    ItemStack held = context.heldItem();
    InteractionType type = context.type();

    if ((type == InteractionType.USE && held.isEmpty()) || type == InteractionType.SCROLL_DOWN) {
      return this.extract(context, type == InteractionType.USE ? Integer.MAX_VALUE : 1)
          ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }
    return this.insert(context, held) ? InteractionResult.SUCCESS : InteractionResult.PASS;
  }

  private boolean insert(InteractionContext<T> context, ItemStack held) {

    int index = this.insertionIndex.index(context, held);

    if (index < 0 || index >= this.handlers.size()) {
      return false;
    }
    IItemHandler target = this.handlers.get(index);
    ItemStack source = held;

    if (context.type() == InteractionType.SCROLL_UP && !this.isEmpty() && !accepts(target, this.slot, held)) {
      source = ItemStack.EMPTY;

      for (ItemStack candidate : context.player().getInventory().items) {
        if (!candidate.isEmpty() && accepts(target, this.slot, candidate)) {
          source = candidate;
          break;
        }
      }
    }
    if (source.isEmpty() || !this.validator.test(source)) {
      return false;
    }
    int offered = Math.min(source.getCount(), Math.max(0, this.insertCount.count(context.type(), source)));

    if (offered <= 0) {
      return false;
    }
    ItemStack remainder = target.insertItem(this.slot, source.copyWithCount(offered), false);
    int inserted = offered - remainder.getCount();

    if (inserted <= 0) {
      return false;
    }
    ItemStack transferred = source.copyWithCount(inserted);

    if (!(context.isCreative() && this.creativePolicy == CreativePolicy.KEEP)) {
      source.shrink(inserted);
    }
    this.onInsert.accept(context, transferred);
    return true;
  }

  private boolean extract(InteractionContext<T> context, int amount) {

    for (IItemHandler handler : this.handlers) {

      if (handler.getStackInSlot(this.slot).isEmpty()) {
        continue;
      }
      ItemStack extracted = handler.extractItem(this.slot, amount, false);

      if (extracted.isEmpty()) {
        return false; // 1.12: only the first non-empty handler is asked
      }
      ItemStack transferred = extracted.copy();
      this.give(context, extracted, context.type() == InteractionType.USE);

      if (this.extractSound && context.type() == InteractionType.USE) {
        BlockPos pos = context.pos();
        context.level().playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS,
            0.25f, (float) (1 + context.level().getRandom().nextGaussian() * 0.4f));
      }
      this.onExtract.accept(context, transferred);
      return true;
    }
    return false;
  }

  /** 1.12 {@code StackHelper.addToInventoryOrSpawn(..., preferActiveSlot = false, ...)}: inventory, then the block top. */
  private void give(InteractionContext<T> context, ItemStack stack, boolean pickupSound) {

    ServerPlayer player = context.player();
    ServerLevel level = context.level();
    int before = stack.getCount();
    player.getInventory().add(stack); // shrinks stack by what fit

    if (pickupSound && stack.getCount() != before) {
      level.playSound(player, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2f,
          ((level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.7f + 1.0f) * 2.0f);
    }
    if (!stack.isEmpty()) {
      BlockPos pos = context.pos();
      ItemEntity entity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5 + this.dropOffsetY, pos.getZ() + 0.5, stack.copy(), 0, 0, 0);
      entity.setDefaultPickUpDelay();

      if (!level.addFreshEntity(entity)) {
        player.drop(stack.copy(), false); // never lose items, even if the spawn is refused
      }
      stack.setCount(0);
    }
  }

  private static boolean accepts(IItemHandler handler, int slot, ItemStack stack) {

    return !stack.isEmpty() && handler.insertItem(slot, stack.copyWithCount(1), true).isEmpty();
  }

  /** Configures one slot interaction; the defaults reproduce the 1.12 item zones. */
  public static final class Builder<T extends BlockEntity> {

    private final int slot;
    private final List<IItemHandler> handlers;
    private InsertionIndex<T> insertionIndex = (context, held) -> 0;
    private InsertCount insertCount = (type, stack) -> type == InteractionType.SCROLL_UP ? 1 : stack.getCount();
    private Predicate<ItemStack> validator = stack -> true;
    private CreativePolicy creativePolicy = CreativePolicy.CONSUME;
    private BiConsumer<InteractionContext<T>, ItemStack> onInsert = (context, stack) -> { };
    private BiConsumer<InteractionContext<T>, ItemStack> onExtract = (context, stack) -> { };
    private boolean extractSound = true;
    private double dropOffsetY = 1.0;
    private DisplayTransform display;
    private Vec3 textOffset = new Vec3(0, 0.1, 0);

    private Builder(int slot, List<IItemHandler> handlers) {

      if (handlers.isEmpty()) {
        throw new IllegalArgumentException("at least one handler is required");
      }
      for (IItemHandler handler : handlers) {
        if (slot < 0 || slot >= Objects.requireNonNull(handler, "handler").getSlots()) {
          throw new IllegalArgumentException("slot " + slot + " is outside a handler with " + handler.getSlots() + " slots");
        }
      }
      this.slot = slot;
      this.handlers = handlers;
    }

    /** 1.12 {@code getInsertionIndex}; default 0. An out-of-range index refuses the insertion. */
    public Builder<T> insertionIndex(InsertionIndex<T> rule) {

      this.insertionIndex = Objects.requireNonNull(rule);
      return this;
    }

    /** 1.12 {@code getInsertItemCount}. */
    public Builder<T> insertCount(InsertCount rule) {

      this.insertCount = Objects.requireNonNull(rule);
      return this;
    }

    /** 1.12 {@code doItemStackValidation}: items failing it are never inserted (the handler's own rules still apply). */
    public Builder<T> validator(Predicate<ItemStack> validator) {

      this.validator = Objects.requireNonNull(validator);
      return this;
    }

    /** Default {@link CreativePolicy#CONSUME} (1.12). */
    public Builder<T> creativePolicy(CreativePolicy policy) {

      this.creativePolicy = Objects.requireNonNull(policy);
      return this;
    }

    /** Called after a successful insertion with a copy holding the quantity actually inserted. */
    public Builder<T> onInsert(BiConsumer<InteractionContext<T>, ItemStack> callback) {

      this.onInsert = Objects.requireNonNull(callback);
      return this;
    }

    /** Called after a successful extraction with a copy holding the quantity actually extracted. */
    public Builder<T> onExtract(BiConsumer<InteractionContext<T>, ItemStack> callback) {

      this.onExtract = Objects.requireNonNull(callback);
      return this;
    }

    /** The 1.12 pickup sound on right-click extraction; default on. */
    public Builder<T> extractSound(boolean enabled) {

      this.extractSound = enabled;
      return this;
    }

    /** Height above the block's centre-bottom offset where items that do not fit are dropped; 1.12 default 1.0. */
    public Builder<T> dropOffsetY(double offset) {

      this.dropOffsetY = offset;
      return this;
    }

    /** Draws the stored item with this transform (canonical space). */
    public Builder<T> display(Transform transform) {

      return this.display(DisplayTransform.constant(Objects.requireNonNull(transform)));
    }

    /** Draws the stored item with a transform chosen per item (return prebuilt transforms). */
    public Builder<T> display(DisplayTransform transform) {

      this.display = Objects.requireNonNull(transform);
      return this;
    }

    /** Quantity text offset from the display translation; 1.12 default (0, 0.1, 0). */
    public Builder<T> textOffset(double x, double y, double z) {

      this.textOffset = new Vec3(x, y, z);
      return this;
    }

    /** @return the immutable interaction, ready for {@link InteractionZone.Builder#build} */
    public ItemSlotInteraction<T> build() {

      return new ItemSlotInteraction<>(this);
    }
  }
}
