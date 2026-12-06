package com.kuroneko87.athenaeum.testmod.lifecycle;

import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Which scripting mods a lifecycle run uses. Selected with {@code gradlew ... -Pathenaeum.lifecycle=<name>}
 * (Athenaeum docs/RECIPE_LIFECYCLE_TESTS.md), passed to the game as {@code -Dathenaeum.lifecycle.scenario}.
 * Expectations are always derived from the mods that are <em>actually</em> loaded; the declared scenario is
 * only cross-checked so a misconfigured run fails loudly instead of silently testing the wrong thing.
 */
public enum LifecycleScenario {
  NONE(false, false),
  CRAFTTWEAKER(true, false),
  KUBEJS(false, true),
  BOTH(true, true);

  public static final String PROPERTY = "athenaeum.lifecycle.scenario";

  public final boolean craftTweaker;
  public final boolean kubeJs;

  LifecycleScenario(boolean craftTweaker, boolean kubeJs) {

    this.craftTweaker = craftTweaker;
    this.kubeJs = kubeJs;
  }

  /**
   * @return the scenario declared on the command line, or {@code null} for ordinary dev runs
   */
  @Nullable
  public static LifecycleScenario declared() {

    String value = System.getProperty(PROPERTY);
    return value == null || value.isBlank() ? null : valueOf(value.trim().toUpperCase(Locale.ROOT));
  }

  /**
   * @return the scenario matching the scripting mods that are actually loaded
   */
  public static LifecycleScenario installed() {

    boolean ct = ModList.get().isLoaded("crafttweaker");
    boolean kjs = ModList.get().isLoaded("kubejs");
    return ct ? (kjs ? BOTH : CRAFTTWEAKER) : (kjs ? KUBEJS : NONE);
  }
}
