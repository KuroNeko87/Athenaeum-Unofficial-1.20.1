import com.kuroneko87.athenaeum.api.module.*;
import net.minecraftforge.common.ForgeConfigSpec;
import java.util.function.Supplier;

public class ModuleHarness {
  static int pass, fail;
  static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL " + name); } }
  static void expectThrow(String name, Runnable r) { try { r.run(); check(name, false); } catch (RuntimeException e) { check(name + " (" + e.getClass().getSimpleName() + ": " + e.getMessage() + ")", true); System.out.println("ok   " + name + " -> " + e.getMessage()); } }
  public static void main(String[] a) {
    ModuleManager m = ModuleManager.create("h_main")
      .add(ModuleSpec.of("alpha")).add(ModuleSpec.of("beta").dependsOn("alpha"))
      .add(ModuleSpec.of("gamma").disabledByDefault()).add(ModuleSpec.of("delta.sub").dependsOn("gamma"));
    ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
    m.defineConfig(b);
    ForgeConfigSpec spec = b.build();
    System.out.println("spec keys: " + spec.getValues().valueMap().keySet() + " / modules: " + ((com.electronwill.nightconfig.core.UnmodifiableConfig) spec.getValues().valueMap().get("modules")).valueMap().keySet());
    check("alpha", m.isEnabled("alpha")); check("beta", m.isEnabled("beta"));
    check("gamma off", !m.isEnabled("gamma")); check("delta.sub off", !m.isEnabled("delta.sub"));
    check("unknown off", !m.isEnabled("nope"));
    check("static", ModuleManager.isEnabled("h_main", "beta")); check("static unknown mod", !ModuleManager.isEnabled("x", "alpha"));
    check("configKey", ModuleManager.configKey("delta.sub").equals("delta_sub"));
    expectThrow("cycle", () -> ModuleManager.create("h_cyc").add(ModuleSpec.of("a").dependsOn("b")).add(ModuleSpec.of("b").dependsOn("a")).defineConfig(new ForgeConfigSpec.Builder()));
    expectThrow("self cycle", () -> ModuleManager.create("h_self").add(ModuleSpec.of("a").dependsOn("a")).defineConfig(new ForgeConfigSpec.Builder()));
    expectThrow("unknown dep", () -> ModuleManager.create("h_unk").add(ModuleSpec.of("a").dependsOn("zz")).defineConfig(new ForgeConfigSpec.Builder()));
    expectThrow("key collision", () -> ModuleManager.create("h_key").add(ModuleSpec.of("a.b")).add(ModuleSpec.of("a_b")).defineConfig(new ForgeConfigSpec.Builder()));
    expectThrow("duplicate id", () -> ModuleManager.create("h_dup").add(ModuleSpec.of("a")).add(ModuleSpec.of("a")));
    expectThrow("invalid id", () -> ModuleSpec.of("Not Valid"));
    expectThrow("dup manager", () -> ModuleManager.create("h_main"));
    expectThrow("add after config", () -> m.add(ModuleSpec.of("late")));
    System.out.println("PASS " + pass + " FAIL " + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
