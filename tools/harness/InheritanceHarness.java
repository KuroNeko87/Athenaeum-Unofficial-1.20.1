/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */

import com.kuroneko87.athenaeum.api.data.DataEntry;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceReport.State;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceRule;
import com.kuroneko87.athenaeum.api.recipe.inherit.InheritanceSwitch;
import com.kuroneko87.athenaeum.internal.recipe.InheritanceEngine;
import com.kuroneko87.athenaeum.internal.recipe.RecipePostProcessContextImpl;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.function.Function;

/**
 * A5.3 cloud checks: the inheritance engine as a pure function of (recipe set, rules, switches). Plain JVM, no Minecraft
 * bootstrap: stub recipes, real RecipeTypes, the real post-process context.
 */
public class InheritanceHarness {
  static int pass, fail;
  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }

  static RecipeType<R> A, B, C, D, X, Y, Z;

  record R(ResourceLocation id, RecipeType<?> type, int time, boolean flag, boolean derived) implements Recipe<Container> {
    public boolean matches(Container c, Level l) { return false; }
    public ItemStack assemble(Container c, RegistryAccess a) { return null; }
    public boolean canCraftInDimensions(int w, int h) { return true; }
    public ItemStack getResultItem(RegistryAccess a) { return null; }
    public ResourceLocation getId() { return this.id; }
    public RecipeSerializer<?> getSerializer() { return null; }
    public RecipeType<?> getType() { return this.type; }
  }

  static ResourceLocation rl(String p) { return new ResourceLocation("t", p); }
  static R src(String path, RecipeType<?> type, int time) { return new R(rl(path), type, time, true, false); }

  static InheritanceRule.Builder<R, R> rule(String id, RecipeType<R> from, RecipeType<R> to, String parent, int factor) {
    return InheritanceRule.<R, R>builder(rl(id), () -> from, () -> to, R.class, parent)
        .transform((s, newId, access) -> new R(newId, to, s.time() * factor, s.flag(), true));
  }

  static Map<ResourceLocation, DataEntry<InheritanceSwitch>> switches = new HashMap<>();
  static DataEntry<InheritanceSwitch> sw(String json) {
    var r = InheritanceSwitch.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    return r.result().map(v -> DataEntry.present(v, DataEntry.Origin.DATA, "test")).orElseGet(() -> DataEntry.malformed(r.error().get().message(), DataEntry.Origin.DATA, "test"));
  }

  static RecipePostProcessContextImpl ctx;
  static InheritanceReport run(List<R> recipes, List<InheritanceRule<?, ?>> rules) {
    ctx = new RecipePostProcessContextImpl(new ArrayList<>(recipes), null);
    Function<ResourceLocation, Optional<DataEntry<InheritanceSwitch>>> f = id -> Optional.ofNullable(switches.get(id));
    return InheritanceEngine.run(ctx, rules, f);
  }
  static Set<String> ids(RecipeType<?> type) { Set<String> s = new TreeSet<>(); ctx.recipes().forEach(r -> { if (r.getType() == type) s.add(r.getId().getPath()); }); return s; }
  static R get(String path) { return (R) ctx.recipes().stream().filter(r -> r.getId().equals(rl(path))).findFirst().orElse(null); }
  static InheritanceReport.RuleResult res(InheritanceReport rep, String id) { return rep.rule(rl(id)).orElse(null); }

  public static void main(String[] args) {
    net.minecraft.SharedConstants.tryDetectVersion();
    net.minecraft.server.Bootstrap.bootStrap();
    A = RecipeType.simple(rl("a")); B = RecipeType.simple(rl("b")); C = RecipeType.simple(rl("c")); D = RecipeType.simple(rl("d"));
    X = RecipeType.simple(rl("x")); Y = RecipeType.simple(rl("y")); Z = RecipeType.simple(rl("z"));
    // 1. chain, order by topology (the b->c rule's id sorts first), duration modifier, 1.12 ids
    List<R> base = List.of(src("s1", A, 100), src("s2", A, 10), src("b_own", B, 5));
    List<InheritanceRule<?, ?>> chain = List.of(rule("a_first_b_to_c", B, C, "pb", 1).build(), rule("z_a_to_b", A, B, "pa", 2).build());
    InheritanceReport rep = run(base, chain);
    check("1.12 id scheme <ns>:<parent>/<path>", ids(B).equals(Set.of("b_own", "pa/s1", "pa/s2")));
    check("transitive chain reaches c through b", ids(C).equals(Set.of("pb/b_own", "pb/pa/s1", "pb/pa/s2")));
    check("topological order beats id order", rep.rules().get(0).rule().equals(rl("z_a_to_b")) && rep.rules().get(1).rule().equals(rl("a_first_b_to_c")));
    check("duration modifier applied per rule (100 x 2 x 1)", get("pb/pa/s1").time() == 200 && get("pa/s2").time() == 20);
    check("derived recipes marked and sources untouched", get("pa/s1").derived() && !get("s1").derived() && ids(A).equals(Set.of("s1", "s2")));

    // 2. determinism and idempotence: shuffled input, registration order, repeated runs give the same state
    Set<String> all1 = new TreeSet<>(); ctx.recipes().forEach(r -> all1.add(r.getId() + "=" + ((R) r).time()));
    List<R> shuffled = new ArrayList<>(base); Collections.reverse(shuffled);
    List<InheritanceRule<?, ?>> reversed = new ArrayList<>(chain); Collections.reverse(reversed);
    InheritanceReport rep2 = run(shuffled, reversed);
    Set<String> all2 = new TreeSet<>(); ctx.recipes().forEach(r -> all2.add(r.getId() + "=" + ((R) r).time()));
    check("same final state for shuffled recipes and rules", all1.equals(all2));
    check("same report contents (derived lists, in order)", rep.rules().stream().map(r -> r.rule() + "" + r.derived()).toList()
        .equals(rep2.rules().stream().map(r -> r.rule() + "" + r.derived()).toList()));
    run(base, chain); Set<String> all3 = new TreeSet<>(); ctx.recipes().forEach(r -> all3.add(r.getId() + "=" + ((R) r).time()));
    check("a second load from the same sources is identical (no accumulation)", all1.equals(all3));

    // 3. non-transitive: only recipes that were not derived in this load
    rep = run(base, List.of(rule("a_to_b", A, B, "pa", 1).build(), rule("b_to_d", B, D, "pd", 1).transitive(false).build()));
    check("non-transitive rule skips derived sources", ids(D).equals(Set.of("pd/b_own")));
    check("non-transitive skips reported as excluded", res(rep, "b_to_d").excluded().equals(List.of(rl("pa/s1"), rl("pa/s2"))));

    // 4. explicit wins, and an explicit recipe with a derived id is a normal (non-derived) source further down
    List<R> withExplicit = new ArrayList<>(base); withExplicit.add(new R(rl("pa/s1"), B, 7, true, false));
    rep = run(withExplicit, List.of(rule("a_to_b", A, B, "pa", 2).build(), rule("b_to_d", B, D, "pd", 1).transitive(false).build()));
    check("explicit recipe with the derived id is kept", get("pa/s1").time() == 7 && !get("pa/s1").derived());
    check("reported as kept explicit", res(rep, "a_to_b").keptExplicit().equals(List.of(rl("pa/s1"))));
    check("explicit override feeds a non-transitive rule", ids(D).equals(Set.of("pd/b_own", "pd/pa/s1")));

    // 5. two rules derive the same id: the earlier one in the order wins
    rep = run(base, List.of(rule("r1", A, C, "x", 3).ids(s -> rl("same/" + s.getPath())).build(),
        rule("r2", B, C, "y", 1).ids(s -> rl("same/" + s.getPath().replace("pa/", ""))).build(),
        rule("r0", A, B, "pa", 1).build()));
    // order: r0 (a->b) and r1 (a->c) are ready; r0 < r1; then r2 (b->c) after r1 by id
    check("collision: earlier rule's recipe kept", get("same/s1").time() == 300);
    check("collision reported with the winning rule", res(rep, "r2").collisions().stream().map(c -> c.id().getPath() + "<" + c.keptFromRule().getPath()).toList()
        .equals(List.of("same/s1<r1", "same/s2<r1")));
    rep = run(base, List.of(rule("one_id", A, B, "p", 1).ids(s -> rl("only")).build()));
    check("rule's own id function mapping two sources to one id: first source wins", ids(B).equals(Set.of("b_own", "only")) && get("only").time() == 100
        && res(rep, "one_id").collisions().size() == 1);

    // 6. cycles and self-loops rejected; everything else still runs
    rep = run(List.of(src("x1", X, 1), src("s1", A, 1)), List.of(rule("x_to_y", X, Y, "px", 1).build(), rule("y_to_x", Y, X, "py", 1).build(),
        rule("y_to_z", Y, Z, "pz", 1).build(), rule("self", A, A, "self", 1).build(), rule("a_to_b", A, B, "pa", 1).build()));
    check("cycle x<->y rejected", res(rep, "x_to_y").state() == State.CYCLE && res(rep, "y_to_x").state() == State.CYCLE && ids(Y).isEmpty());
    check("self-loop rejected", res(rep, "self").state() == State.CYCLE && ids(A).equals(Set.of("s1")));
    check("rule leaving a cycle still runs on the static set", res(rep, "y_to_z").state() == State.RAN);
    check("unrelated rule still runs", ids(B).equals(Set.of("pa/s1")));

    // 7. switches: config, data off, disabled, malformed, exclusions (source and derived, chain cut)
    switches.put(rl("off"), sw("{\"enabled\": false}"));
    switches.put(rl("dis"), DataEntry.disabled(DataEntry.Origin.SCRIPT, "script"));
    switches.put(rl("bad"), sw("{\"exclude\": \"t:s1\"}"));
    switches.put(rl("a_to_b"), sw("{\"exclude\": [\"t:s2\", \"t:pa/b_x\"]}"));
    List<R> more = new ArrayList<>(base); more.add(src("b_x", A, 1));
    rep = run(more, List.of(rule("off", A, D, "o", 1).build(), rule("dis", A, D, "d", 1).build(), rule("bad", A, D, "m", 1).build(),
        rule("cfg", A, D, "c", 1).enabledWhen(() -> false).build(), rule("a_to_b", A, B, "pa", 1).build(), rule("b_to_c", B, C, "pb", 1).build()));
    check("enabled:false -> DISABLED_BY_DATA", res(rep, "off").state() == State.DISABLED_BY_DATA);
    check("{disabled:true} -> DISABLED_BY_DATA", res(rep, "dis").state() == State.DISABLED_BY_DATA);
    check("malformed switch fails closed", res(rep, "bad").state() == State.SWITCH_MALFORMED);
    check("config switch is a master switch", res(rep, "cfg").state() == State.DISABLED_BY_CONFIG);
    check("no recipes from switched-off rules", ids(D).isEmpty());
    check("exclude by source id and by derived id", ids(B).equals(Set.of("b_own", "pa/s1")));
    check("excluded recipe is not inherited further down", ids(C).equals(Set.of("pb/b_own", "pb/pa/s1")));
    check("switch codec rejects unknown keys", sw("{\"exlude\": []}").status() == DataEntry.Status.MALFORMED);
    check("switch codec rejects bad ids", sw("{\"exclude\": [\"Not An Id\"]}").status() == DataEntry.Status.MALFORMED);
    switches.clear();

    // 8. per-recipe flag through the filter; transformer returning null
    List<R> flagged = List.of(src("s1", A, 1), new R(rl("s2"), A, 1, false, false), src("s3", A, 1));
    rep = run(flagged, List.of(InheritanceRule.<R, R>builder(rl("f"), () -> A, () -> B, R.class, "p").filter(R::flag)
        .transform((s, id, a) -> s.id().getPath().equals("s3") ? null : new R(id, B, 1, true, true)).build()));
    check("flag false not inherited; null from the transformer skips", ids(B).equals(Set.of("p/s1")) && res(rep, "f").excluded().equals(List.of(rl("s2"), rl("s3"))));

    // 9. contract violations and exceptions: nothing of the rule is added, others continue
    rep = run(base, List.of(InheritanceRule.<R, R>builder(rl("wrong_id"), () -> A, () -> B, R.class, "p").transform((s, id, a) -> new R(rl("elsewhere"), B, 1, true, true)).build(),
        InheritanceRule.<R, R>builder(rl("wrong_type"), () -> A, () -> C, R.class, "q").transform((s, id, a) -> new R(id, D, 1, true, true)).build(),
        InheritanceRule.<R, R>builder(rl("throws"), () -> A, () -> D, R.class, "r").transform((s, id, a) -> { if (s.time() == 10) throw new IllegalStateException("boom"); return new R(id, D, 1, true, true); }).build(),
        rule("fine", A, Z, "z", 1).build()));
    check("wrong id -> FAILED, nothing added", res(rep, "wrong_id").state() == State.FAILED && ids(B).equals(Set.of("b_own")));
    check("wrong type -> FAILED", res(rep, "wrong_type").state() == State.FAILED && ids(C).isEmpty() && ids(D).isEmpty());
    check("throwing transformer -> FAILED with no partial additions", res(rep, "throws").state() == State.FAILED);
    check("other rules unaffected", ids(Z).equals(Set.of("z/s1", "z/s2")));
    rep = run(base, List.of(InheritanceRule.<R, R>builder(rl("no_type"), () -> null, () -> B, R.class, "p").transform((s, id, a) -> null).build()));
    check("unregistered type -> FAILED", res(rep, "no_type").state() == State.FAILED);
    rep = run(base, List.of(rule("cfg_throws", A, B, "p", 1).enabledWhen(() -> { throw new IllegalStateException("config not loaded"); }).build(), rule("ok", A, C, "q", 1).build()));
    check("unreadable config switch fails only that rule", res(rep, "cfg_throws").state() == State.FAILED && ids(C).equals(Set.of("q/s1", "q/s2")));

    // 11. "lowest id" is the full id text (run 20261205-181216: ResourceLocation.compareTo compares the path first)
    ResourceLocation ct = new ResourceLocation("crafttweaker:ct_overlap"), py = new ResourceLocation("pyrotech:crude_drying_rack/crude_drying/straw");
    check("RecipeIds.ORDER: full id text (crafttweaker:... < pyrotech:...), unlike ResourceLocation.compareTo",
        com.kuroneko87.athenaeum.api.recipe.RecipeIds.ORDER.compare(ct, py) < 0 && ct.compareTo(py) > 0);
    // documented edge (API_CONTRACTS §2.1): plain String order, ':' (0x3A) sorts after '-', '.', '/' and digits, before '_' and letters
    java.util.Comparator<ResourceLocation> order = com.kuroneko87.athenaeum.api.recipe.RecipeIds.ORDER;
    check("RecipeIds.ORDER edges: a.b:x < a:x < a_b:x < ab:x; p:crude_drying/x < p:crude_drying_rack/x",
        order.compare(new ResourceLocation("a.b:x"), new ResourceLocation("a:x")) < 0 && order.compare(new ResourceLocation("a:x"), new ResourceLocation("a_b:x")) < 0
            && order.compare(new ResourceLocation("a_b:x"), new ResourceLocation("ab:x")) < 0
            && order.compare(new ResourceLocation("p:crude_drying/x"), new ResourceLocation("p:crude_drying_rack/x")) < 0);
    rep = run(List.of(new R(new ResourceLocation("zz:a"), A, 9, true, false), new R(new ResourceLocation("aa:z"), A, 5, true, false)),
        List.of(rule("one_id_ns", A, B, "p", 1).ids(s -> rl("only")).build()));
    check("within-rule collision across namespaces: source aa:z (lower text) wins, not zz:a (lower path)",
        get("only") != null && get("only").time() == 5 && res(rep, "one_id_ns").collisions().size() == 1);

    // 10. builder validation
    boolean threw = false;
    try { InheritanceRule.<R, R>builder(rl("bad_parent"), () -> A, () -> B, R.class, "Bad Parent"); } catch (IllegalArgumentException e) { threw = true; }
    check("invalid parent segment rejected", threw);

    System.out.println("RESULT " + (fail == 0 ? "PASS" : "FAIL") + " " + pass + "/" + (pass + fail));
    System.exit(fail == 0 ? 0 : 1);
  }
}
