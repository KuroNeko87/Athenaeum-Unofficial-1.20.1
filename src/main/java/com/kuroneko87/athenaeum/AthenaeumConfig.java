/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum;

import org.jetbrains.annotations.ApiStatus;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Athenaeum's own COMMON config ({@code config/athenaeum-common.toml}). Library behaviour that
 * consumers rely on is never configurable here; only diagnostics and server-administration switches are
 * ({@code interaction.allow_scroll_interactions}, A3.3: for servers whose protection mod cannot see scroll requests).
 */
@ApiStatus.Internal
public final class AthenaeumConfig {

  public static final ForgeConfigSpec SPEC;
  private static final ForgeConfigSpec.BooleanValue VERBOSE_RECIPE_POST_PROCESSING;
  private static final ForgeConfigSpec.BooleanValue ALLOW_SCROLL_INTERACTIONS;
  private static volatile Boolean scrollOverride;

  static {
    ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
    builder.push("diagnostics");
    VERBOSE_RECIPE_POST_PROCESSING = builder
        .comment("Log how many recipes each recipe post-processor (e.g. recipe inheritance) added or removed on every reload.",
            "Default: false")
        .define("verbose_recipe_post_processing", false);
    builder.pop();
    builder.push("interaction");
    ALLOW_SCROLL_INTERACTIONS = builder
        .comment("Server: accept sneak + mouse-wheel interactions (insert or take one item). Scroll requests are checked",
            "like right clicks (reach, sneaking, spawn protection, obstruction, Athenaeum's InteractionEvent), but they do",
            "not fire Forge's RightClickBlock event, so a protection mod that only listens to that event cannot block them.",
            "Set to false on such servers. Right clicks are unaffected.",
            "Default: true")
        .define("allow_scroll_interactions", true);
    builder.pop();
    SPEC = builder.build();
  }

  public static boolean verboseRecipePostProcessing() {

    try {
      return VERBOSE_RECIPE_POST_PROCESSING.get();

    } catch (IllegalStateException notLoaded) {
      return false;
    }
  }

  public static boolean allowScrollInteractions() {

    Boolean override = scrollOverride;

    if (override != null) {
      return override;
    }
    try {
      return ALLOW_SCROLL_INTERACTIONS.get();

    } catch (IllegalStateException notLoaded) {
      return true;
    }
  }

  /** For GameTests only: switches scroll interactions off and back on (the config file autosaves; tests restore it). */
  /**
   * <b>Tests only.</b> Overrides {@code allow_scroll_interactions} in memory, never on disk; {@code null} removes the
   * override. Setting the config value itself is not safe in tests: Forge autosaves the file and its file watcher can
   * reload an intermediate state, which left {@code false} saved in a run folder (run 20261205-024630, L-none-server).
   */
  public static void overrideAllowScrollInteractionsForTests(Boolean allow) {

    scrollOverride = allow;
  }

  private AthenaeumConfig() {
  }
}
