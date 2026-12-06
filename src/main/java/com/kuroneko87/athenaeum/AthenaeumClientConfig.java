/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum;

import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.ApiStatus;

/**
 * Athenaeum's CLIENT config ({@code config/athenaeum-client.toml}): presentation only, never gameplay. Holds no
 * client classes, so it can be registered on both sides; only clients load it.
 */
@ApiStatus.Internal
public final class AthenaeumClientConfig {

  public static final ForgeConfigSpec SPEC;
  private static final ForgeConfigSpec.BooleanValue SHOW_ZONE_OUTLINES;
  private static final ForgeConfigSpec.BooleanValue ALWAYS_SHOW_QUANTITIES;
  private static final ForgeConfigSpec.BooleanValue SHOW_ALL_ZONE_BOUNDS;
  private static final ForgeConfigSpec.EnumValue<GhostStyle> GHOST_STYLE;

  /** How the held-item ghost is blended (D-A34). */
  public enum GhostStyle { ADDITIVE, TRANSLUCENT }

  static {
    ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
    builder.push("interaction");
    SHOW_ZONE_OUTLINES = builder
        .comment("Outline the interaction zone under the crosshair (the slot or area a right click would use) instead of",
            "the whole block. Off: devices show the normal block outline.",
            "Default: true")
        .define("show_zone_outlines", true);
    ALWAYS_SHOW_QUANTITIES = builder
        .comment("Show item quantities on devices you look at without sneaking (1.12 ALWAYS_SHOW_QUANTITIES).", "Default: false")
        .define("always_show_quantities", false);
    SHOW_ALL_ZONE_BOUNDS = builder
        .comment("Debug: outline every interaction zone the crosshair ray crosses, in green (1.12 SHOW_INTERACTION_BOUNDS).", "Default: false")
        .define("show_all_zone_bounds", false);
    GHOST_STYLE = builder
        .comment("How the preview of a held or stored item is drawn: ADDITIVE (glow, as in 1.12) or TRANSLUCENT",
            "(plain transparency; try it if a shader pack draws the glow wrongly).", "Default: ADDITIVE")
        .defineEnum("ghost_style", GhostStyle.ADDITIVE);
    builder.pop();
    SPEC = builder.build();
  }

  public static boolean showZoneOutlines() {

    try {
      return SHOW_ZONE_OUTLINES.get();

    } catch (IllegalStateException notLoaded) {
      return true;
    }
  }

  public static boolean alwaysShowQuantities() {

    try {
      return ALWAYS_SHOW_QUANTITIES.get();

    } catch (IllegalStateException notLoaded) {
      return false;
    }
  }

  public static boolean showAllZoneBounds() {

    try {
      return SHOW_ALL_ZONE_BOUNDS.get();

    } catch (IllegalStateException notLoaded) {
      return false;
    }
  }

  public static GhostStyle ghostStyle() {

    try {
      return GHOST_STYLE.get();

    } catch (IllegalStateException notLoaded) {
      return GhostStyle.ADDITIVE;
    }
  }

  private AthenaeumClientConfig() {
  }
}
