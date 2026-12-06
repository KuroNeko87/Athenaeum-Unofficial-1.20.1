package com.kuroneko87.athenaeum.testmod.lifecycle;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.SortedMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Recipe-lifecycle GameTests (D-A14 verification). Run once per scenario; see docs/RECIPE_LIFECYCLE_TESTS.md.
 * Expectations follow the scripting mods that are actually loaded; the declared scenario is cross-checked.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LifecycleGameTests {

  private static final String T = "empty";

  @GameTest(template = T, batch = "lifecycle")
  public static void lifecycleScenarioMatchesInstalledMods(GameTestHelper helper) {

    LifecycleScenario declared = LifecycleScenario.declared();
    LifecycleScenario installed = LifecycleScenario.installed();
    AthenaeumTestMod.LOGGER.info("[lifecycle] declared scenario: {}, installed scripting mods: {}", declared, installed);

    if (declared != null && declared != installed) {
      helper.fail("run declared scenario " + declared + " but the installed scripting mods correspond to " + installed);
    }
    helper.succeed();
  }

  @GameTest(template = T, batch = "lifecycle")
  public static void lifecycleDerivedRecipesMirrorFinalState(GameTestHelper helper) {

    MinecraftServer server = helper.getLevel().getServer();
    assertChecks(server);
    helper.succeed();
  }

  @GameTest(template = T, batch = "lifecycle")
  public static void lifecycleFailingProcessorIsRolledBack(GameTestHelper helper) {

    MinecraftServer server = helper.getLevel().getServer();
    ResourceLocation probe = new ResourceLocation(AthenaeumTestMod.MOD_ID, AthenaeumTestMod.ROLLBACK_PROBE_PATH);
    helper.assertTrue(AthenaeumTestMod.rollbackProbeRuns > 0, "rollback probe processor never ran");
    helper.assertFalse(server.getRecipeManager().byKey(probe).isPresent(),
        "recipe added by a processor that then threw must have been rolled back: " + probe);
    helper.succeed();
  }

  /**
   * Datapack reload round trip (equivalent to {@code /reload}, which also re-runs CraftTweaker and KubeJS server
   * scripts): enable the extra pack, check, disable it again, check, and compare with the starting fingerprint.
   */
  @GameTest(template = T, batch = "lifecycle_reload", timeoutTicks = 6000)
  public static void lifecycleReloadRecomputesDerivedRecipes(GameTestHelper helper) {

    MinecraftServer server = helper.getLevel().getServer();

    if (LifecyclePacks.isExtraPackEnabled(server)) {
      helper.fail("the extra pack must be disabled when the test starts");
    }
    SortedMap<String, String> before = LifecycleChecks.fingerprint(server.getRecipeManager().getRecipes());
    AtomicReference<CompletableFuture<Void>> reload = new AtomicReference<>();

    helper.startSequence()
        .thenExecute(() -> reload.set(LifecyclePacks.reloadWithExtraPack(server, true)))
        .thenWaitUntil(() -> awaitReload(reload.get()))
        .thenExecute(() -> {
          helper.assertTrue(LifecyclePacks.isExtraPackEnabled(server), "extra pack not enabled after reload");
          assertChecks(server);
        })
        .thenExecute(() -> reload.set(LifecyclePacks.reloadWithExtraPack(server, false)))
        .thenWaitUntil(() -> awaitReload(reload.get()))
        .thenExecute(() -> {
          helper.assertFalse(LifecyclePacks.isExtraPackEnabled(server), "extra pack still enabled after reload");
          assertChecks(server);
          SortedMap<String, String> after = LifecycleChecks.fingerprint(server.getRecipeManager().getRecipes());

          if (!after.equals(before)) {
            throw new GameTestAssertException("recipe state after a reload round trip differs from the start: before="
                + before.size() + " entries, after=" + after.size() + " entries; first difference: " + firstDifference(before, after));
          }
        })
        .thenSucceed();
  }

  static void assertChecks(MinecraftServer server) {

    List<String> data = com.kuroneko87.athenaeum.testmod.data.DataRegistryFixtures.check(server, LifecyclePacks.isExtraPackEnabled(server));

    if (!data.isEmpty()) {
      data.forEach(p -> AthenaeumTestMod.LOGGER.error("[data registry] {}", p));
      throw new GameTestAssertException(data.size() + " data registry problem(s), first: " + data.get(0));
    }
    List<String> inheritance = com.kuroneko87.athenaeum.testmod.inherit.InheritanceFixtures.check(server); // A5.3

    if (!inheritance.isEmpty()) {
      inheritance.forEach(p -> AthenaeumTestMod.LOGGER.error("[inheritance] {}", p));
      throw new GameTestAssertException(inheritance.size() + " inheritance problem(s), first: " + inheritance.get(0));
    }
    LifecycleScenario installed = LifecycleScenario.installed();
    List<String> problems = LifecycleChecks.check(server.getRecipeManager().getRecipes(), server.registryAccess(),
        installed.craftTweaker, installed.kubeJs, LifecyclePacks.isExtraPackEnabled(server));

    if (!problems.isEmpty()) {
      problems.forEach(p -> AthenaeumTestMod.LOGGER.error("[lifecycle] {}", p));
      throw new GameTestAssertException(problems.size() + " recipe lifecycle problem(s), first: " + problems.get(0));
    }
  }

  private static void awaitReload(CompletableFuture<Void> future) {

    if (future == null || !future.isDone()) {
      throw new GameTestAssertException("waiting for data reload");
    }
    if (future.isCompletedExceptionally()) {
      // join() rethrows the cause wrapped in CompletionException
      future.join();
    }
  }

  private static String firstDifference(SortedMap<String, String> a, SortedMap<String, String> b) {

    for (String key : a.keySet()) {
      if (!b.containsKey(key)) {
        return "missing " + key;
      }
      if (!a.get(key).equals(b.get(key))) {
        return key + ": " + a.get(key) + " -> " + b.get(key);
      }
    }
    for (String key : b.keySet()) {
      if (!a.containsKey(key)) {
        return "new " + key;
      }
    }
    return "none";
  }

  private LifecycleGameTests() {
  }
}
