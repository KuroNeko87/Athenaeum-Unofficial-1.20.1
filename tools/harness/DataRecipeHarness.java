/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.data.DataRegistry;
import com.kuroneko87.athenaeum.api.recipe.RecipeJson;
import com.kuroneko87.athenaeum.internal.data.DataRegistryImpl;
import com.kuroneko87.athenaeum.internal.recipe.RecipeIndex;
import com.mojang.serialization.Codec;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.common.crafting.StrictNBTIngredient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A5.1 cloud checks: DataRegistry states, precedence and snapshot publication; RecipeJson errors; RecipeIndex candidate
 * selection (refinements 1 and 2). Needs the vanilla bootstrap (D-A23).
 */
public class DataRecipeHarness {
  static int pass, fail;
  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }
  static ResourceLocation rl(String s) { return new ResourceLocation(s); }
  static JsonObject json(String s) { return JsonParser.parseString(s).getAsJsonObject(); }

  record TestRecipe(ResourceLocation id, Ingredient ingredient) implements Recipe<Container> {
    public boolean matches(Container c, Level l) { return false; }
    public ItemStack assemble(Container c, RegistryAccess a) { return ItemStack.EMPTY; }
    public boolean canCraftInDimensions(int w, int h) { return true; }
    public ItemStack getResultItem(RegistryAccess a) { return ItemStack.EMPTY; }
    public ResourceLocation getId() { return this.id; }
    public RecipeSerializer<?> getSerializer() { return null; }
    public RecipeType<?> getType() { return null; }
    public NonNullList<Ingredient> getIngredients() { return NonNullList.of(Ingredient.EMPTY, this.ingredient); }
  }

  static <X> List<X> reversed(List<X> in) { List<X> out = new ArrayList<>(in); java.util.Collections.reverse(out); return out; }
  static String ids(List<TestRecipe> list) { List<String> s = new ArrayList<>(); for (TestRecipe r : list) s.add(r.id().getPath()); return String.join(",", s); }

  static boolean throwsMsg(Runnable r, String... parts) {
    try { r.run(); return false; } catch (RuntimeException e) {
      for (String p : parts) if (e.getMessage() == null || !e.getMessage().contains(p)) { System.out.println("     message: " + e.getMessage()); return false; }
      return true;
    }
  }

  public static void main(String[] args) {
    SharedConstants.tryDetectVersion();
    Bootstrap.bootStrap();
    // ForgeMod registers these during mod setup; the harness has no mod loading
    net.minecraftforge.common.crafting.CraftingHelper.register(new ResourceLocation("minecraft", "item"), net.minecraftforge.common.crafting.VanillaIngredientSerializer.INSTANCE);
    net.minecraftforge.common.crafting.CraftingHelper.register(new ResourceLocation("forge", "compound"), CompoundIngredient.Serializer.INSTANCE);
    net.minecraftforge.common.crafting.CraftingHelper.register(new ResourceLocation("forge", "nbt"), StrictNBTIngredient.Serializer.INSTANCE);

    // ------------------------------------------------------------------ DataRegistry (refinement 1)
    Codec<String> codec = Codec.STRING.fieldOf("name").codec();
    DataRegistryImpl<String> reg = (DataRegistryImpl<String>) DataRegistry.create("harness", "values", codec);
    check("before any load: empty snapshot", reg.snapshot().entries().isEmpty() && reg.snapshot().generation() == 0);
    check("overrides closed outside a reload", !reg.scripts().isOpen()
        && throwsMsg(() -> reg.scripts().set(rl("a:x"), "v", "t"), "only be made while data is loading"));

    Map<ResourceLocation, DataEntry<String>> data = new TreeMap<>();
    data.put(rl("a:good"), reg.parse(rl("a:good"), json("{\"name\":\"Alpha\"}"), null, "pack: good"));
    data.put(rl("a:off"), reg.parse(rl("a:off"), json("{\"disabled\":true,\"name\":\"x\"}"), null, "pack: off"));
    data.put(rl("a:on"), reg.parse(rl("a:on"), json("{\"disabled\":false,\"name\":\"On\"}"), null, "pack: on"));
    data.put(rl("a:bad_codec"), reg.parse(rl("a:bad_codec"), json("{\"nam\":\"typo\"}"), null, "pack: bad_codec"));
    data.put(rl("a:bad_flag"), reg.parse(rl("a:bad_flag"), json("{\"disabled\":\"yes\"}"), null, "pack: bad_flag"));
    data.put(rl("a:bad_json"), reg.parse(rl("a:bad_json"), null, "Unterminated object at line 1", "pack: bad_json"));
    data.put(rl("a:reverted"), reg.parse(rl("a:reverted"), json("{\"name\":\"FromData\"}"), null, "pack: reverted"));

    reg.begin(data);
    check("begin opens script overrides", reg.scripts().isOpen());
    check("snapshot unchanged until publish (no partial state)", reg.snapshot().entries().isEmpty());
    reg.scripts().set(rl("a:script_only"), "S", "script line 1");
    reg.scripts().set(rl("a:good"), "Overridden", "script line 2");
    reg.scripts().disable(rl("a:on"), "script line 3");
    reg.scripts().set(rl("a:reverted"), "Temp", "script line 4");
    reg.scripts().revert(rl("a:reverted"), "script line 5");
    reg.scripts().set(rl("a:later"), "first", "script line 6");
    reg.scripts().disable(rl("a:later"), "script line 7");
    check("script JSON uses the same codec (invalid rejected with its message)",
        throwsMsg(() -> reg.scripts().setJson(rl("a:j"), json("{\"wrong\":1}"), "script"), "harness:values"));
    reg.scripts().setJson(rl("a:j"), json("{\"name\":\"ViaJson\"}"), "script");
    check("still unchanged before publish", reg.snapshot().entries().isEmpty());
    // A5.4 pending(): the state a script builds on (datapack file + overrides so far)
    check("pending: datapack value after a reverted override", reg.scripts().pending(rl("a:reverted")).flatMap(DataEntry::value).orElse("").equals("FromData"));
    check("pending: latest override wins", reg.scripts().pending(rl("a:good")).flatMap(DataEntry::value).orElse("").equals("Overridden")
        && reg.scripts().pending(rl("a:later")).get().status() == DataEntry.Status.DISABLED);
    check("pending: disabled and malformed files keep their state", reg.scripts().pending(rl("a:off")).get().status() == DataEntry.Status.DISABLED
        && reg.scripts().pending(rl("a:bad_codec")).get().status() == DataEntry.Status.MALFORMED);
    check("pending: absent id is empty", reg.scripts().pending(rl("a:nothing")).isEmpty());

    List<Long> published = new ArrayList<>();
    reg.onPublished(s -> { throw new IllegalStateException("listener failure must not break publication"); });
    reg.onPublished(s -> published.add(s.generation()));
    reg.publish();
    DataRegistry.Snapshot<String> s1 = reg.snapshot();
    check("publish: one new generation, listeners notified despite a failing one", s1.generation() == 1 && published.equals(List.of(1L)));
    check("overrides closed after publish", !reg.scripts().isOpen()
        && throwsMsg(() -> reg.scripts().pending(rl("a:good")), "no reload in progress"));
    check("present value from data", s1.get(rl("a:bad_codec")).isEmpty() && reg.get(rl("a:on")).isEmpty());
    check("script overrides data (highest precedence)", "Overridden".equals(reg.get(rl("a:good")).orElse(null))
        && reg.entry(rl("a:good")).get().origin() == DataEntry.Origin.SCRIPT);
    check("script-only id present", "S".equals(reg.get(rl("a:script_only")).orElse(null)));
    check("disabled by file is DISABLED, not absent", reg.entry(rl("a:off")).map(DataEntry::status).orElse(null) == DataEntry.Status.DISABLED);
    check("disable by script wins over data", reg.entry(rl("a:on")).map(DataEntry::status).orElse(null) == DataEntry.Status.DISABLED);
    check("revert restores the datapack state", "FromData".equals(reg.get(rl("a:reverted")).orElse(null))
        && reg.entry(rl("a:reverted")).get().origin() == DataEntry.Origin.DATA);
    check("ops apply in call order (set then disable = disabled)", reg.entry(rl("a:later")).map(DataEntry::status).orElse(null) == DataEntry.Status.DISABLED);
    check("setJson value present", "ViaJson".equals(reg.get(rl("a:j")).orElse(null)));
    DataEntry<String> badCodec = reg.entry(rl("a:bad_codec")).orElseThrow();
    check("codec failure is MALFORMED and kept, error names registry, file, id and value",
        badCodec.status() == DataEntry.Status.MALFORMED && badCodec.error().get().contains("harness:values")
            && badCodec.error().get().contains("pack: bad_codec") && badCodec.error().get().contains("a:bad_codec") && badCodec.error().get().contains("typo"));
    check("non-boolean 'disabled' is MALFORMED", reg.entry(rl("a:bad_flag")).map(DataEntry::status).orElse(null) == DataEntry.Status.MALFORMED
        && reg.entry(rl("a:bad_flag")).get().error().get().contains("'disabled'"));
    check("unreadable JSON is MALFORMED, not absent", reg.entry(rl("a:bad_json")).map(DataEntry::status).orElse(null) == DataEntry.Status.MALFORMED
        && reg.entry(rl("a:bad_json")).get().error().get().contains("not valid JSON"));
    check("absent id has no entry", reg.entry(rl("a:nothing")).isEmpty() && reg.get(rl("a:nothing")).isEmpty());
    check("entries sorted by id", new ArrayList<>(s1.entries().keySet()).equals(new ArrayList<>(new TreeMap<>(s1.entries()).keySet())));

    // a second reload: scripts are reset (a removed script line no longer applies), data replaced as a whole
    Map<ResourceLocation, DataEntry<String>> data2 = new TreeMap<>();
    data2.put(rl("a:good"), reg.parse(rl("a:good"), json("{\"name\":\"Alpha2\"}"), null, "pack2: good"));
    data2.put(rl("a:on"), reg.parse(rl("a:on"), json("{\"disabled\":false,\"name\":\"On\"}"), null, "pack2: on"));
    reg.begin(data2);
    check("during the next reload readers still see the previous complete snapshot", reg.snapshot() == s1);
    reg.publish();
    check("reload: script overrides from the last reload are gone", "Alpha2".equals(reg.get(rl("a:good")).orElse(null))
        && reg.get(rl("a:script_only")).isEmpty() && reg.entry(rl("a:off")).isEmpty());
    check("disabled:false parses as a normal value", "On".equals(reg.get(rl("a:on")).orElse(null)));
    check("generation increases per publication", reg.snapshot().generation() == 2);
    reg.publish();
    check("publish without a pending reload changes nothing", reg.snapshot().generation() == 2);
    reg.reset();
    check("server stop: empty, closed", reg.snapshot().entries().isEmpty() && !reg.scripts().isOpen());
    check("duplicate registry id rejected", throwsMsg(() -> DataRegistry.create("harness", "values", codec), "already exists"));

    // ------------------------------------------------------------------ RecipeJson
    ResourceLocation r = rl("test:r");
    check("int: valid", RecipeJson.intAtLeast(r, json("{\"time\":40}"), "time", 0) == 40);
    check("int: negative named", throwsMsg(() -> RecipeJson.intAtLeast(r, json("{\"time\":-5}"), "time", 0), "Recipe test:r", "'time'", ">= 0", "-5"));
    check("int: fraction rejected", throwsMsg(() -> RecipeJson.intAtLeast(r, json("{\"time\":1.5}"), "time", 0), "'time'", "1.5"));
    check("int: string rejected", throwsMsg(() -> RecipeJson.intAtLeast(r, json("{\"time\":\"ten\"}"), "time", 0), "'time'", "ten"));
    check("int: missing named", throwsMsg(() -> RecipeJson.intAtLeast(r, json("{}"), "time", 0), "Recipe test:r", "missing field 'time'"));
    check("int: optional fallback", RecipeJson.intAtLeast(r, json("{}"), "time", 0, 7) == 7);
    check("bool: default and value", RecipeJson.bool(r, json("{}"), "inherit", true) && !RecipeJson.bool(r, json("{\"inherit\":false}"), "inherit", true));
    check("bool: wrong type named", throwsMsg(() -> RecipeJson.bool(r, json("{\"inherit\":\"no\"}"), "inherit", true), "'inherit'", "true or false"));
    check("ingredient: item", RecipeJson.ingredient(r, json("{\"i\":{\"item\":\"minecraft:stick\"}}"), "i").test(new ItemStack(Items.STICK)));
    check("ingredient: unknown item names recipe and field", throwsMsg(() -> RecipeJson.ingredient(r, json("{\"i\":{\"item\":\"minecraft:nope\"}}"), "i"), "Recipe test:r", "'i'", "nope"));
    check("ingredient: empty array rejected", throwsMsg(() -> RecipeJson.ingredient(r, json("{\"i\":[]}"), "i"), "'i'"));
    ItemStack res = RecipeJson.itemResult(r, json("{\"out\":{\"item\":\"minecraft:paper\",\"count\":3,\"nbt\":\"{a:1b}\"}}"), "out");
    check("result: item, count, NBT", res.is(Items.PAPER) && res.getCount() == 3 && res.getTag() != null && res.getTag().getByte("a") == 1);
    check("result: unknown item named", throwsMsg(() -> RecipeJson.itemResult(r, json("{\"out\":{\"item\":\"minecraft:nope\"}}"), "out"), "Recipe test:r", "'out'"));
    check("result: not an object", throwsMsg(() -> RecipeJson.itemResult(r, json("{\"out\":\"minecraft:paper\"}"), "out"), "'out'", "object"));

    // ------------------------------------------------------------------ RecipeIndex (refinement 2)
    ItemStack named = new ItemStack(Items.STICK);
    CompoundTag tag = new CompoundTag(); tag.putString("k", "v"); named.setTag(tag);
    List<TestRecipe> recipes = List.of(
        new TestRecipe(rl("t:d_stick"), Ingredient.of(Items.STICK)),
        new TestRecipe(rl("t:a_stick_or_apple"), Ingredient.of(Items.STICK, Items.APPLE, Items.STICK)),
        new TestRecipe(rl("t:c_nbt_stick"), StrictNBTIngredient.of(named)),
        new TestRecipe(rl("t:b_compound"), CompoundIngredient.of(Ingredient.of(Items.BOOK), StrictNBTIngredient.of(named))),
        new TestRecipe(rl("t:f_merged"), CompoundIngredient.of(Ingredient.of(Items.APPLE), Ingredient.of(Items.PAPER))),
        new TestRecipe(rl("t:e_paper"), Ingredient.of(Items.PAPER)));
    RecipeIndex<TestRecipe> index = RecipeIndex.build(recipes, TestRecipe::ingredient);
    check("non-vanilla ingredients (NBT, compound) go to the fallback", index.fallbackSize() == 2 && index.size() == 6);
    check("stick candidates: indexed + fallback, sorted by id", ids(index.candidates(new ItemStack(Items.STICK))).equals("a_stick_or_apple,b_compound,c_nbt_stick,d_stick"));
    check("item listed twice is indexed once", ids(index.candidates(new ItemStack(Items.STICK))).split("a_stick_or_apple", -1).length == 2);
    check("unindexed item still sees the fallback", ids(index.candidates(new ItemStack(Items.DIAMOND))).equals("b_compound,c_nbt_stick"));
    check("empty stack: fallback only", ids(index.candidates(ItemStack.EMPTY)).equals("b_compound,c_nbt_stick"));
    // real matching over candidates (what RecipeLookup#find does)
    java.util.function.Function<ItemStack, String> first = st -> index.candidates(st).stream().filter(x -> x.ingredient().test(st)).findFirst().map(x -> x.id().getPath()).orElse("none");
    check("deterministic first match = lowest id (stick: a_ before d_)", first.apply(new ItemStack(Items.STICK)).equals("a_stick_or_apple"));
    check("compound ingredient matches through the fallback (book)", first.apply(new ItemStack(Items.BOOK)).equals("b_compound"));
    check("Forge merges an all-vanilla compound into a vanilla ingredient, which is indexed (paper: e_paper, then f_merged)", ids(index.candidates(new ItemStack(Items.PAPER))).equals("b_compound,c_nbt_stick,e_paper,f_merged"));
    check("NBT ingredient matches only with the NBT", index.candidates(named).stream().anyMatch(x -> x.id().getPath().equals("c_nbt_stick") && x.ingredient().test(named))
        && !StrictNBTIngredient.of(named).test(new ItemStack(Items.STICK)));
    check("no recipe: diamond matches nothing", first.apply(new ItemStack(Items.DIAMOND)).equals("none"));
    check("index is the same regardless of input order", ids(RecipeIndex.build(reversed(recipes), TestRecipe::ingredient).candidates(new ItemStack(Items.STICK)))
        .equals(ids(index.candidates(new ItemStack(Items.STICK)))));

    System.out.println("DataRecipeHarness PASS " + pass + " FAIL " + fail);
    if (fail > 0) System.exit(1);
  }
}
