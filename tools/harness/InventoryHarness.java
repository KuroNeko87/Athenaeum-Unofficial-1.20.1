import com.kuroneko87.athenaeum.api.blockentity.data.SyncedDataSet;
import com.kuroneko87.athenaeum.api.blockentity.data.SyncedItemHandler;
import com.kuroneko87.athenaeum.api.capability.CapabilityLayout;
import com.kuroneko87.athenaeum.api.capability.FluidAccess;
import com.kuroneko87.athenaeum.api.capability.ItemAccess;
import com.kuroneko87.athenaeum.api.capability.RelativeSide;
import com.kuroneko87.athenaeum.api.inventory.CombinedItemHandler;
import com.kuroneko87.athenaeum.api.inventory.FilteredItemHandler;
import com.kuroneko87.athenaeum.api.inventory.ItemFilter;
import com.kuroneko87.athenaeum.api.inventory.LargeItemHandler;
import com.kuroneko87.athenaeum.api.inventory.LargeStacks;
import com.kuroneko87.athenaeum.api.inventory.ObservableFluidTank;
import com.kuroneko87.athenaeum.api.inventory.ObservableItemHandler;
import com.kuroneko87.athenaeum.internal.capability.GuardedFluidHandler;
import com.kuroneko87.athenaeum.internal.capability.GuardedItemHandler;
import com.kuroneko87.athenaeum.internal.reload.ReloadCounter;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Cloud checks of the A2.2 inventory and capability layer against a bootstrapped vanilla registry (no world).
 * Mutation through capabilities on a real server, orientation, chunk unload and tags are covered by GameTests
 * (CapabilityGameTests, InventoryGameTests). Needs {@code assets/minecraft/lang/en_us.json} (may be "{}") on the
 * classpath for the bootstrap.
 */
public class InventoryHarness {
  static int pass, fail;
  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }
  static void expectThrow(String n, Runnable r) { try { r.run(); check(n, false); } catch (RuntimeException e) { check(n + " (" + e.getClass().getSimpleName() + ")", true); } }

  static ItemStack s(net.minecraft.world.level.ItemLike i, int n) { return new ItemStack(i, n); }
  static boolean same(ItemStack a, ItemStack b) { return ItemStack.matches(a, b); }

  static CompoundTag nbtRoundTrip(CompoundTag t) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    NbtIo.write(t, new DataOutputStream(out));
    return NbtIo.read(new DataInputStream(new ByteArrayInputStream(out.toByteArray())));
  }

  public static void main(String[] args) throws Exception {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();

    // ------------------------------------------------------------ filters
    ItemFilter apples = ItemFilter.item(Items.APPLE);
    check("item filter matches item", apples.test(s(Items.APPLE, 1)));
    check("item filter rejects other item", !apples.test(s(Items.STICK, 1)));
    check("filters never match empty", !apples.test(ItemStack.EMPTY) && !ItemFilter.of(x -> true).test(ItemStack.EMPTY));
    check("ingredient filter", ItemFilter.ingredient(Ingredient.of(Items.STICK)).test(s(Items.STICK, 3)));
    ItemStack named = s(Items.PAPER, 1); named.getOrCreateTag().putString("k", "v"); named.getOrCreateTag().putInt("n", 2);
    ItemStack plain = s(Items.PAPER, 1);
    check("NBT exact: same tags match, different count ignored", ItemFilter.sameItemSameTags(named).test(named.copyWithCount(5)));
    check("NBT exact: missing tag rejected", !ItemFilter.sameItemSameTags(named).test(plain));
    CompoundTag req = new CompoundTag(); req.putString("k", "v");
    check("NBT subset: required keys present (extra keys allowed)", ItemFilter.nbtSubset(Items.PAPER, req).test(named));
    check("NBT subset: missing key rejected", !ItemFilter.nbtSubset(Items.PAPER, req).test(plain));
    check("and / or / negate", apples.or(ItemFilter.item(Items.STICK)).test(s(Items.STICK, 1)) && !apples.and(ItemFilter.item(Items.STICK)).test(s(Items.APPLE, 1)) && apples.negate().test(s(Items.STICK, 1)) && !apples.negate().test(ItemStack.EMPTY));
    AtomicBoolean allowSticks = new AtomicBoolean(false);
    ItemFilter dynamic = ItemFilter.dynamic(() -> allowSticks.get() ? ItemFilter.item(Items.STICK) : ItemFilter.none());
    boolean before = dynamic.test(s(Items.STICK, 1)); allowSticks.set(true);
    check("dynamic filter follows its source", !before && dynamic.test(s(Items.STICK, 1)));
    AtomicInteger computations = new AtomicInteger(); AtomicBoolean answer = new AtomicBoolean(true);
    ItemFilter cached = ItemFilter.perItemCached(item -> { computations.incrementAndGet(); return answer.get(); });
    cached.test(s(Items.APPLE, 1)); cached.test(s(Items.APPLE, 2));
    check("per-item cache computes once per item", computations.get() == 1);
    answer.set(false);
    check("per-item cache keeps answer until a reload", cached.test(s(Items.APPLE, 1)));
    ReloadCounter.bump();
    check("per-item cache drops stale answer after a data reload", !cached.test(s(Items.APPLE, 1)) && computations.get() == 2);

    // tag-backed ingredient after a tag change (bug found in run 20261204-122657; Forge 47 never invalidates)
    net.minecraft.tags.TagKey<net.minecraft.world.item.Item> probe = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new net.minecraft.resources.ResourceLocation("harness", "probe"));
    java.util.function.Consumer<net.minecraft.world.item.Item> bindProbe = item -> net.minecraft.core.registries.BuiltInRegistries.ITEM.bindTags(java.util.Map.of(probe, java.util.List.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.wrapAsHolder(item))));
    bindProbe.accept(Items.APPLE);
    Ingredient tagIngredient = Ingredient.of(probe);
    ItemFilter tagIngredientFilter = ItemFilter.ingredient(tagIngredient);
    check("tag ingredient matches the bound tag", tagIngredientFilter.test(s(Items.APPLE, 1)));
    bindProbe.accept(Items.STICK);
    check("raw Ingredient#test is stale after a tag change (the Forge 47 behaviour being worked around)", tagIngredient.test(s(Items.APPLE, 1)) && !tagIngredient.test(s(Items.STICK, 1)));
    ReloadCounter.onTagsUpdated();
    check("after the tag update hook the filter sees the new tag", tagIngredientFilter.test(s(Items.STICK, 1)) && !tagIngredientFilter.test(s(Items.APPLE, 1)));
    ItemStack[] first = tagIngredient.getItems();
    tagIngredientFilter.test(s(Items.STICK, 1));
    check("revalidated once: item list not recomputed on every test", tagIngredient.getItems() == first);

    // ------------------------------------------------------------ observable + filtered
    ObservableItemHandler limited = new ObservableItemHandler(1, 1);
    check("slot limit 1: insert 5 leaves 4", limited.insertItem(0, s(Items.APPLE, 5), false).getCount() == 4 && limited.getStackInSlot(0).getCount() == 1);
    check("slot limit never exceeds item max (ender pearl 16 in a 64 handler)", new ObservableItemHandler(1).insertItem(0, s(Items.ENDER_PEARL, 64), true).getCount() == 48);
    expectThrow("slot limit < 1 rejected", () -> new ObservableItemHandler(1, 0));
    FilteredItemHandler filtered = new FilteredItemHandler(2, 64, (slot, st) -> slot == 0 ? st.is(Items.APPLE) : st.is(Items.STICK));
    check("filter enforced per slot on insert", filtered.insertItem(0, s(Items.STICK, 1), false).getCount() == 1 && filtered.insertItem(1, s(Items.STICK, 1), false).isEmpty());
    check("isItemValid reports filter", filtered.isItemValid(0, s(Items.APPLE, 1)) && !filtered.isItemValid(0, s(Items.STICK, 1)));
    ItemStack fsim = filtered.insertItem(0, s(Items.APPLE, 10), true);
    check("simulated insert changes nothing", fsim.isEmpty() && filtered.getStackInSlot(0).isEmpty());

    // ------------------------------------------------------------ large stacks
    LargeItemHandler large = new LargeItemHandler(2, LargeItemHandler.Limit.stacks(10));
    AtomicInteger largeChanges = new AtomicInteger();
    large.addListener((h, slot) -> largeChanges.incrementAndGet());
    check("large: 640 stone fit in 10 stacks", large.insertItem(0, s(Items.STONE, 700), false).getCount() == 60 && large.getStackInSlot(0).getCount() == 640);
    check("large: limit follows the item (ender pearl 10x16)", large.insertItem(1, s(Items.ENDER_PEARL, 500), true).getCount() == 340);
    check("large: getSlotLimit nominal 640", large.getSlotLimit(0) == 640);
    check("large: full slot accepts nothing", large.insertItem(0, s(Items.STONE, 1), false).getCount() == 1);
    ItemStack partial = large.extractItem(0, 100, false);
    check("large: internal extract above max stack size (100)", partial.getCount() == 100 && large.getStackInSlot(0).getCount() == 540);
    check("large: extract more than present returns what is there", large.extractItem(0, 10_000, true).getCount() == 540);
    check("large: zero and negative extract return empty", large.extractItem(0, 0, false).isEmpty() && large.extractItem(0, -5, false).isEmpty() && large.getStackInSlot(0).getCount() == 540);
    LargeItemHandler huge = new LargeItemHandler(1, LargeItemHandler.Limit.items(Long.MAX_VALUE));
    check("large: limit clamped to Integer.MAX_VALUE", huge.getSlotLimit(0) == Integer.MAX_VALUE);
    huge.setStackInSlot(0, s(Items.STONE, Integer.MAX_VALUE - 5));
    ItemStack overflowRest = huge.insertItem(0, s(Items.STONE, 64), false);
    check("large: no int overflow near Integer.MAX_VALUE (accepts 5, returns 59)", huge.getStackInSlot(0).getCount() == Integer.MAX_VALUE && overflowRest.getCount() == 59);
    LargeItemHandler over = new LargeItemHandler(1, LargeItemHandler.Limit.items(10));
    over.setStackInSlot(0, s(Items.STONE, 50));
    check("large: over-limit content (config lowered) kept, accepts nothing", over.getStackInSlot(0).getCount() == 50 && over.insertItem(0, s(Items.STONE, 1), false).getCount() == 1);

    // NBT: CountLarge
    CompoundTag big = LargeStacks.save(s(Items.STONE, 1000), new CompoundTag());
    check("NBT: vanilla Count clamped to 127, CountLarge exact", big.getByte("Count") == 127 && big.getInt(LargeStacks.COUNT_LARGE) == 1000);
    check("NBT: exact count after real NBT write/read", LargeStacks.load(nbtRoundTrip(big)).getCount() == 1000);
    check("NBT: foreign vanilla reader gets 127, never a wrapped byte", ItemStack.of(big).getCount() == 127);
    CompoundTag small = LargeStacks.save(s(Items.STONE, 20), new CompoundTag());
    check("NBT: small stacks stay vanilla (no CountLarge)", !small.contains(LargeStacks.COUNT_LARGE) && LargeStacks.load(small).getCount() == 20);
    CompoundTag legacy = s(Items.STONE, 1).save(new CompoundTag()); legacy.putInt("CountLarge", 300);
    check("NBT: 1.12-style CountLarge tag read", LargeStacks.load(legacy).getCount() == 300);
    CompoundTag handlerTag = nbtRoundTrip(large.serializeNBT());
    LargeItemHandler reloaded = new LargeItemHandler(2, LargeItemHandler.Limit.stacks(10));
    reloaded.deserializeNBT(handlerTag);
    check("large handler serializeNBT round trip keeps 540", reloaded.getStackInSlot(0).getCount() == 540);
    LargeItemHandler smaller = new LargeItemHandler(1, LargeItemHandler.Limit.stacks(10));
    large.setStackInSlot(1, s(Items.COAL, 5));
    smaller.deserializeNBT(nbtRoundTrip(large.serializeNBT()));
    check("large handler keeps its capacity on load (slot 1 of a bigger save ignored)", smaller.getSlots() == 1 && smaller.getStackInSlot(0).getCount() == 540);

    // network
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    LargeStacks.write(buf, s(Items.STONE, 70_000)); LargeStacks.write(buf, ItemStack.EMPTY); LargeStacks.write(buf, named);
    ItemStack r1 = LargeStacks.read(buf), r2 = LargeStacks.read(buf), r3 = LargeStacks.read(buf);
    check("network: 70000 exact, empty stays empty, NBT preserved", r1.getCount() == 70_000 && r2.isEmpty() && same(r3, named) && buf.readableBytes() == 0);
    List<ItemStack> parts = LargeStacks.split(s(Items.STONE, 150));
    check("split 150 stone -> 64+64+22", parts.size() == 3 && parts.get(0).getCount() == 64 && parts.get(2).getCount() == 22);
    check("split keeps total for 16-stackers (100 pearls -> 7)", LargeStacks.split(s(Items.ENDER_PEARL, 100)).size() == 7);

    // synced entry with large counts (delta + NBT)
    SyncedDataSet set = new SyncedDataSet();
    LargeItemHandler syncedLarge = new LargeItemHandler(1, LargeItemHandler.Limit.stacks(20));
    set.add("bin", new SyncedItemHandler(syncedLarge));
    syncedLarge.setStackInSlot(0, s(Items.STONE, 1200));
    FriendlyByteBuf delta = new FriendlyByteBuf(Unpooled.buffer());
    set.writeDelta(delta);
    SyncedDataSet set2 = new SyncedDataSet();
    LargeItemHandler client = new LargeItemHandler(1, LargeItemHandler.Limit.stacks(20));
    set2.add("bin", new SyncedItemHandler(client));
    set2.readDelta(delta);
    check("synced large delta carries 1200 exactly", client.getStackInSlot(0).getCount() == 1200);
    CompoundTag beTag = new CompoundTag(); set.save(beTag);
    SyncedDataSet set3 = new SyncedDataSet(); LargeItemHandler loaded = new LargeItemHandler(1, LargeItemHandler.Limit.stacks(20));
    set3.add("bin", new SyncedItemHandler(loaded)); set3.load(nbtRoundTrip(beTag));
    check("synced large save/load keeps 1200 exactly", loaded.getStackInSlot(0).getCount() == 1200);

    // ------------------------------------------------------------ combined
    ItemStackHandler a = new ItemStackHandler(2), b = new ItemStackHandler(3);
    CombinedItemHandler comb = CombinedItemHandler.of(a, b);
    check("combined: 5 slots, mapping 0-1 -> a, 2-4 -> b", comb.getSlots() == 5 && comb.handlerIndex(1) == 0 && comb.handlerIndex(2) == 1 && comb.localSlot(4) == 2);
    check("combined: out of range -> -1 / locked", comb.handlerIndex(5) == -1 && comb.handlerIndex(-1) == -1 && comb.insertItem(5, s(Items.APPLE, 1), false).getCount() == 1 && comb.getSlotLimit(9) == 0 && comb.getStackInSlot(-3).isEmpty());
    ItemStack rest = comb.insertItem(1, s(Items.APPLE, 100), false);
    check("combined: insert into last slot of a never spills into b", rest.getCount() == 36 && a.getStackInSlot(1).getCount() == 64 && b.getStackInSlot(0).isEmpty());
    comb.insertItem(2, s(Items.STICK, 10), false);
    check("combined: slot 2 writes b[0]", b.getStackInSlot(0).getCount() == 10);
    ItemStack ext = comb.extractItem(2, 4, true);
    check("combined: simulated partial extract changes nothing", ext.getCount() == 4 && b.getStackInSlot(0).getCount() == 10);
    comb.extractItem(2, 4, false);
    check("combined: partial extract", b.getStackInSlot(0).getCount() == 6);
    FilteredItemHandler onlyApples = new FilteredItemHandler(1, apples);
    CombinedItemHandler comb2 = CombinedItemHandler.of(new ItemStackHandler(1), onlyApples);
    check("combined: constituent filters apply", comb2.insertItem(1, s(Items.STICK, 1), false).getCount() == 1 && !comb2.isItemValid(1, s(Items.STICK, 1)) && comb2.isItemValid(1, s(Items.APPLE, 1)));
    comb.setStackInSlot(4, s(Items.COAL, 3));
    check("combined: setStackInSlot maps", b.getStackInSlot(2).getCount() == 3);
    // persistence: constituents persist themselves; reload them, a new view maps the same
    ItemStackHandler a2 = new ItemStackHandler(2), b2 = new ItemStackHandler(3);
    a2.deserializeNBT(nbtRoundTrip(a.serializeNBT())); b2.deserializeNBT(nbtRoundTrip(b.serializeNBT()));
    CombinedItemHandler comb3 = CombinedItemHandler.of(a2, b2);
    boolean allSame = true;
    for (int i = 0; i < 5; i++) allSame &= same(comb.getStackInSlot(i), comb3.getStackInSlot(i));
    check("combined: persistence through constituents, same mapping after reload", allSame);
    // dead constituent: guarded handler going stale
    AtomicBoolean bAlive = new AtomicBoolean(true);
    GuardedItemHandler guardedB = new GuardedItemHandler(ItemAccess.full(b), bAlive::get, () -> true);
    CombinedItemHandler comb4 = CombinedItemHandler.of(a, guardedB);
    bAlive.set(false);
    check("combined: invalid constituent -> its slots locked, layout unchanged", comb4.getSlots() == 5 && comb4.getStackInSlot(4).isEmpty() && comb4.insertItem(3, s(Items.STICK, 1), false).getCount() == 1 && comb4.extractItem(2, 1, false).isEmpty() && b.getStackInSlot(0).getCount() == 6);
    check("combined: other constituent still works", comb4.extractItem(1, 1, false).getCount() == 1 && a.getStackInSlot(1).getCount() == 63);
    expectThrow("combined: setStackInSlot on a non-modifiable constituent throws", () -> CombinedItemHandler.of(new GuardedItemHandler(ItemAccess.full(new ItemStackHandler(1)), () -> true, () -> true)).setStackInSlot(0, s(Items.APPLE, 1)));
    expectThrow("combined: needs at least one handler", CombinedItemHandler::of);

    // ------------------------------------------------------------ access rules (guarded handler)
    ItemStackHandler backing = new ItemStackHandler(3);
    backing.setStackInSlot(2, s(Items.COAL, 10));
    AtomicBoolean live = new AtomicBoolean(true), mutable = new AtomicBoolean(true);
    GuardedItemHandler insertOnly = new GuardedItemHandler(ItemAccess.insertOnly(backing).insertIf(apples), live::get, mutable::get);
    check("insert-only: filter applies", insertOnly.insertItem(0, s(Items.STICK, 1), false).getCount() == 1 && insertOnly.insertItem(0, s(Items.APPLE, 2), false).isEmpty());
    check("insert-only: extract refused", insertOnly.extractItem(0, 1, false).isEmpty() && backing.getStackInSlot(0).getCount() == 2);
    check("insert-only: isItemValid combines rule and handler", insertOnly.isItemValid(0, s(Items.APPLE, 1)) && !insertOnly.isItemValid(0, s(Items.STICK, 1)));
    GuardedItemHandler extractOnly = new GuardedItemHandler(ItemAccess.extractOnly(backing).slots(2, 3), live::get, mutable::get);
    check("slot range: 1 slot exposed, external 0 = backing 2", extractOnly.getSlots() == 1 && extractOnly.getStackInSlot(0).is(Items.COAL) && extractOnly.getStackInSlot(1).isEmpty());
    check("extract-only: insert refused, isItemValid false", extractOnly.insertItem(0, s(Items.COAL, 1), false).getCount() == 1 && !extractOnly.isItemValid(0, s(Items.COAL, 1)));
    check("extract-only: simulate == execute result, no mutation on simulate", same(extractOnly.extractItem(0, 3, true), s(Items.COAL, 3)) && backing.getStackInSlot(2).getCount() == 10);
    check("extract-only: partial extract", extractOnly.extractItem(0, 3, false).getCount() == 3 && backing.getStackInSlot(2).getCount() == 7);
    GuardedItemHandler readOnly = new GuardedItemHandler(ItemAccess.readOnly(backing), live::get, mutable::get);
    check("read-only: visible, immutable", readOnly.getStackInSlot(2).getCount() == 7 && readOnly.extractItem(2, 1, false).isEmpty() && readOnly.insertItem(1, s(Items.APPLE, 1), false).getCount() == 1);
    GuardedItemHandler extractIf = new GuardedItemHandler(ItemAccess.full(backing).extractIf(ItemFilter.item(Items.APPLE)), live::get, mutable::get);
    check("extractIf sees the stack in the slot", extractIf.extractItem(2, 1, true).isEmpty() && extractIf.extractItem(0, 1, true).is(Items.APPLE));
    // oversized stacks never leave through a default access
    LargeItemHandler bin = new LargeItemHandler(1, LargeItemHandler.Limit.stacks(10));
    bin.setStackInSlot(0, s(Items.STONE, 500));
    GuardedItemHandler external = new GuardedItemHandler(ItemAccess.full(bin), live::get, mutable::get);
    check("oversized: shown as one max stack", external.getStackInSlot(0).getCount() == 64 && bin.getStackInSlot(0).getCount() == 500);
    ItemStack got = external.extractItem(0, 500, false);
    check("oversized: at most one max stack per extract, rest stays (no loss)", got.getCount() == 64 && bin.getStackInSlot(0).getCount() == 436);
    check("oversized: getSlotLimit reports the real capacity", external.getSlotLimit(0) == 640);
    check("oversized: insert still accepts up to the real capacity", external.insertItem(0, s(Items.STONE, 64), true).isEmpty());
    GuardedItemHandler raw = new GuardedItemHandler(ItemAccess.full(bin).allowOversizedStacks(), live::get, mutable::get);
    check("allowOversizedStacks: explicit opt-in shows 436", raw.getStackInSlot(0).getCount() == 436);
    // dupe/loss: an external extract + reinsert cycle conserves the total
    int total = bin.getStackInSlot(0).getCount();
    for (int i = 0; i < 20; i++) { ItemStack out = external.extractItem(0, 64, false); ItemStack back = external.insertItem(0, out, false); check("cycle " + i + " returns everything", back.isEmpty()); }
    check("no duplication or loss over 20 extract/insert cycles", bin.getStackInSlot(0).getCount() == total);
    // stale / client
    mutable.set(false);
    check("client-side (not mutable): reads ok, every change refused", extractOnly.getStackInSlot(0).is(Items.COAL) && extractOnly.extractItem(0, 1, false).isEmpty() && insertOnly.insertItem(0, s(Items.APPLE, 1), false).getCount() == 1 && backing.getStackInSlot(2).getCount() == 7);
    mutable.set(true); live.set(false);
    check("stale: 0 slots, nothing visible, nothing changes", insertOnly.getSlots() == 0 && readOnly.getStackInSlot(2).isEmpty() && extractOnly.extractItem(0, 1, false).isEmpty() && insertOnly.insertItem(0, s(Items.APPLE, 1), false).getCount() == 1 && backing.getStackInSlot(0).getCount() == 2 && insertOnly.getSlotLimit(0) == 0 && !insertOnly.isItemValid(0, s(Items.APPLE, 1)));
    live.set(true);

    // fluids
    ObservableFluidTank tank = new ObservableFluidTank(4000);
    AtomicBoolean fLive = new AtomicBoolean(true);
    GuardedFluidHandler fillWater = new GuardedFluidHandler(FluidAccess.fillOnly(tank).fillIf(f -> f.getFluid() == Fluids.WATER), fLive::get, () -> true);
    check("fluid fill rule: lava refused, water accepted", fillWater.fill(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.EXECUTE) == 0 && fillWater.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE) == 1000);
    check("fluid simulate fill changes nothing", fillWater.fill(new FluidStack(Fluids.WATER, 500), IFluidHandler.FluidAction.SIMULATE) == 500 && tank.getFluidAmount() == 1000);
    check("fluid fill-only: both drain forms refused", fillWater.drain(100, IFluidHandler.FluidAction.EXECUTE).isEmpty() && fillWater.drain(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.EXECUTE).isEmpty() && tank.getFluidAmount() == 1000);
    GuardedFluidHandler drainLava = new GuardedFluidHandler(FluidAccess.drainOnly(tank).drainIf(f -> f.getFluid() == Fluids.LAVA), fLive::get, () -> true);
    check("fluid drain rule checked via simulation for drain(int)", drainLava.drain(100, IFluidHandler.FluidAction.EXECUTE).isEmpty() && tank.getFluidAmount() == 1000);
    GuardedFluidHandler drainAny = new GuardedFluidHandler(FluidAccess.drainOnly(tank), fLive::get, () -> true);
    check("fluid partial drain", drainAny.drain(300, IFluidHandler.FluidAction.EXECUTE).getAmount() == 300 && tank.getFluidAmount() == 700);
    fLive.set(false);
    check("stale fluid handler: 0 tanks, nothing drains", drainAny.getTanks() == 0 && drainAny.drain(100, IFluidHandler.FluidAction.EXECUTE).isEmpty() && tank.getFluidAmount() == 700 && drainAny.getFluidInTank(0).isEmpty());

    // ------------------------------------------------------------ layout + managed capabilities (no level)
    check("relative sides: north-facing front=N right=E", RelativeSide.of(Direction.NORTH, Direction.NORTH) == RelativeSide.FRONT && RelativeSide.of(Direction.NORTH, Direction.EAST) == RelativeSide.RIGHT && RelativeSide.of(Direction.NORTH, Direction.WEST) == RelativeSide.LEFT);
    boolean roundTrip = true;
    for (Direction f : Direction.Plane.HORIZONTAL) for (Direction side : Direction.values()) roundTrip &= RelativeSide.of(f, side).toAbsolute(f) == side;
    check("relative <-> absolute round trip for every facing and face", roundTrip);
    ItemStackHandler in = new ItemStackHandler(1), out = new ItemStackHandler(1);
    CapabilityLayout layout = CapabilityLayout.builder()
        .items(RelativeSide.FRONT, ItemAccess.insertOnly(in))
        .items(Direction.DOWN, ItemAccess.extractOnly(out))
        .unsidedItems(ItemAccess.readOnly(CombinedItemHandler.of(in, out)))
        .build();
    check("layout: relative front resolves by facing", layout.items(Direction.SOUTH, Direction.SOUTH) != null && layout.items(Direction.NORTH, Direction.SOUTH) == null);
    check("layout: absolute entry wins, undeclared face exposes nothing", layout.items(Direction.DOWN, Direction.EAST).handler() == out && layout.items(Direction.UP, Direction.EAST) == null);
    check("layout: unsided query uses only the unsided entry", layout.items(null, Direction.NORTH).handler() instanceof CombinedItemHandler && CapabilityLayout.NONE.items(null, Direction.NORTH) == null);
    check("layout: orientation dependence detected", layout.orientationDependent() && !CapabilityLayout.builder().items(Direction.UP, ItemAccess.full(in)).build().orientationDependent());

    // A6.2 (D-A50): documented contracts that had no check yet
    check("ItemFilter.any accepts the empty stack, none rejects everything", ItemFilter.any().test(ItemStack.EMPTY) && !ItemFilter.none().test(s(Items.APPLE, 1)));
    check("ItemFilter.of never matches the empty stack", !ItemFilter.of(stack -> true).test(ItemStack.EMPTY));
    ObservableItemHandler loadSource = new ObservableItemHandler(2);
    loadSource.setStackInSlot(1, s(Items.APPLE, 3));
    CompoundTag savedItems = loadSource.serializeNBT();
    AtomicInteger loadEvents = new AtomicInteger();
    ObservableItemHandler loadTarget = new ObservableItemHandler(2).addListener((h, slot) -> loadEvents.incrementAndGet());
    loadTarget.deserializeNBT(savedItems);
    check("item listener: deserializeNBT loads without notifying (documented)", loadEvents.get() == 0 && loadTarget.getStackInSlot(1).getCount() == 3);
    loadTarget.extractItem(1, 1, false);
    check("item listener: extract notifies once", loadEvents.get() == 1);
    ObservableFluidTank tankSource = new ObservableFluidTank(1000);
    tankSource.fill(new FluidStack(Fluids.WATER, 250), IFluidHandler.FluidAction.EXECUTE);
    CompoundTag savedTank = tankSource.writeToNBT(new CompoundTag());
    AtomicInteger tankEvents = new AtomicInteger();
    ObservableFluidTank tankTarget = new ObservableFluidTank(1000);
    tankTarget.addListener(t -> tankEvents.incrementAndGet());
    tankTarget.readFromNBT(savedTank);
    check("tank listener: readFromNBT notifies once (through loadFluid: observed, not a mutation; documented)", tankEvents.get() == 1 && tankTarget.getFluidAmount() == 250);
    tankTarget.setFluid(FluidStack.EMPTY);
    check("tank listener: setFluid notifies", tankEvents.get() == 2);

    // ManagedCapabilities.get needs ForgeCapabilities, which needs ModLauncher's transformer: covered by
    // CapabilityGameTests (presence per face, invalidation, recreation, rotation, removal, module disabling).

    System.out.println("PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
