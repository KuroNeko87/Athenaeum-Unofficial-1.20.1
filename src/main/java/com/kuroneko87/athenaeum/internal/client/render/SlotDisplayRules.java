/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.client.render;

/**
 * The 1.12 display decisions for item slots, as pure functions (checked by {@code RenderHarness}).
 */
public final class SlotDisplayRules {

  public enum Ghost { NONE, HELD_ITEM, STORED_ITEM }

  /**
   * 1.12 {@code InteractionRenderer_ItemStack#renderAdditivePass}: an empty slot shows the held item if the slot accepts
   * it; a filled slot is highlighted when the hand is empty or the player sneaks.
   */
  public static Ghost ghost(boolean slotEmpty, boolean heldEmpty, boolean heldValid, boolean sneaking) {

    if (slotEmpty) {
      return !heldEmpty && heldValid ? Ghost.HELD_ITEM : Ghost.NONE;
    }
    return heldEmpty || sneaking ? Ghost.STORED_ITEM : Ghost.NONE;
  }

  /** 1.12 {@code TESRInteractable} + {@code renderItemCount}: quantities while sneaking or with the option, above 1. */
  public static boolean showQuantity(boolean sneaking, boolean alwaysShow, int count) {

    return (sneaking || alwaysShow) && count > 1;
  }

  private SlotDisplayRules() {
  }
}
