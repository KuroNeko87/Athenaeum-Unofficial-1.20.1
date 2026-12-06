import com.google.gson.JsonObject;
import com.kuroneko87.athenaeum.api.module.*;
import com.kuroneko87.athenaeum.internal.recipe.RecipePostProcessContextImpl;
import com.kuroneko87.athenaeum.api.module.ModuleConditions;
import com.kuroneko87.athenaeum.internal.module.ModuleEnabledCondition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.*;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.crafting.conditions.ICondition;
import java.lang.reflect.Proxy;
import java.util.*;

public class CoreHarness {
  static int pass, fail;
  static void check(String n, boolean ok) { if (ok) { pass++; System.out.println("ok   " + n); } else { fail++; System.out.println("FAIL " + n); } }

  static Recipe<?> fake(String id, RecipeType<?> type) {
    ResourceLocation rl = new ResourceLocation(id);
    return (Recipe<?>) Proxy.newProxyInstance(CoreHarness.class.getClassLoader(), new Class<?>[]{Recipe.class}, (p, m, a) -> switch (m.getName()) {
      case "getId" -> rl; case "getType" -> type; case "toString" -> "fake(" + id + ")";
      case "hashCode" -> System.identityHashCode(p); case "equals" -> p == a[0]; default -> null; });
  }

  static RecipeType<?> fakeType(String n) {
    return (RecipeType<?>) Proxy.newProxyInstance(CoreHarness.class.getClassLoader(), new Class<?>[]{RecipeType.class}, (p, m, a) -> switch (m.getName()) {
      case "toString" -> n; case "hashCode" -> System.identityHashCode(p); case "equals" -> p == a[0]; default -> null; });
  }

  public static void main(String[] args) {
    // --- condition (manager created like a real mod would)
    ModuleManager m = ModuleManager.create("h_cond").add(ModuleSpec.of("on")).add(ModuleSpec.of("off").disabledByDefault());
    m.defineConfig(new ForgeConfigSpec.Builder());
    var ser = ModuleEnabledCondition.Serializer.INSTANCE;
    JsonObject j = new JsonObject(); ser.write(j, new ModuleEnabledCondition("h_cond", "on"));
    check("serializer writes mod+module: " + j, j.get("mod").getAsString().equals("h_cond") && j.get("module").getAsString().equals("on"));
    ModuleEnabledCondition back = ser.read(j);
    check("round trip equals", back.equals(new ModuleEnabledCondition("h_cond", "on")));
    check("enabled module -> true", back.test(ICondition.IContext.EMPTY));
    check("disabled module -> false", !new ModuleEnabledCondition("h_cond", "off").test(ICondition.IContext.EMPTY));
    check("unknown module -> false", !new ModuleEnabledCondition("h_cond", "nope").test(ICondition.IContext.EMPTY));
    check("unknown mod -> false", !new ModuleEnabledCondition("nomod", "on").test(ICondition.IContext.EMPTY));
    boolean threw = false; try { ser.read(new JsonObject()); } catch (RuntimeException e) { threw = true; }
    check("missing fields rejected", threw);


    // --- post-process context
    RecipeType<?> a = fakeType("h:a"), b = fakeType("h:b");
    List<Recipe<?>> base = new ArrayList<>(List.of(fake("h:a1", a), fake("h:a2", a), fake("h:b1", b)));
    var ctx = new RecipePostProcessContextImpl(base, null);
    check("unmodified initially", !ctx.isModified());
    check("recipesOfType filters", ctx.recipesOfType((RecipeType) a).size() == 2);
    check("add new", ctx.add(fake("h:new", b)));
    check("add never overwrites existing", !ctx.add(fake("h:a1", b)) && ctx.skippedAdditions().contains(new ResourceLocation("h:a1")));
    check("existing a1 keeps its type", ctx.recipes().stream().filter(r -> r.getId().equals(new ResourceLocation("h:a1"))).allMatch(r -> r.getType() == a));
    check("remove existing", ctx.remove(new ResourceLocation("h:b1")) && !ctx.contains(new ResourceLocation("h:b1")));
    check("remove missing -> false", !ctx.remove(new ResourceLocation("h:zzz")));
    check("bookkeeping", ctx.added().equals(List.of(new ResourceLocation("h:new"))) && ctx.removed().equals(List.of(new ResourceLocation("h:b1"))) && ctx.isModified());
    check("final count 3", ctx.recipes().size() == 3);
    check("input list not mutated", base.size() == 3 && base.stream().anyMatch(r -> r.getId().getPath().equals("b1")));

    // --- per-processor rollback (a failing processor must not leave an intermediate state)
    ctx.checkpoint();
    ctx.add(fake("h:tmp1", a));
    ctx.remove(new ResourceLocation("h:a2"));
    ctx.add(fake("h:a1", a)); // skipped
    ctx.rollback();
    check("rollback restores recipes", ctx.contains(new ResourceLocation("h:a2")) && !ctx.contains(new ResourceLocation("h:tmp1")) && ctx.recipes().size() == 3);
    check("rollback restores bookkeeping", ctx.added().equals(List.of(new ResourceLocation("h:new"))) && ctx.removed().equals(List.of(new ResourceLocation("h:b1")))
        && ctx.skippedAdditions().equals(List.of(new ResourceLocation("h:a1"))));
    boolean noCheckpoint = false; try { ctx.rollback(); } catch (IllegalStateException e) { noCheckpoint = true; }
    check("rollback without checkpoint rejected", noCheckpoint);
    // removing a recipe added in the same reload is a net no-op, not a source removal
    ctx.add(fake("h:transient", b));
    ctx.remove(new ResourceLocation("h:transient"));
    check("add+remove is net no-op", !ctx.added().contains(new ResourceLocation("h:transient")) && !ctx.removed().contains(new ResourceLocation("h:transient")));

    // --- stable datagen factories
    check("ModuleConditions.recipe builds the internal condition", ModuleConditions.recipe("h_cond", "on").equals(new ModuleEnabledCondition("h_cond", "on")));
    check("ModuleConditions.ID", ModuleConditions.ID.toString().equals("athenaeum:module_enabled") && ModuleEnabledCondition.ID.equals(ModuleConditions.ID));
    System.out.println("PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
