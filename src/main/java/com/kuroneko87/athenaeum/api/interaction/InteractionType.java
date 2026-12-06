/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.interaction;

/**
 * What triggered an interaction (1.12 {@code IInteraction.EnumType}). New types are added only when a consumer needs
 * them (D-A28): zones that list their types explicitly are unaffected by additions.
 */
public enum InteractionType {

  /** Right click ({@code Block#use}); 1.12 {@code MouseClick}. */
  USE,

  /** Sneak + mouse wheel forward; 1.12 {@code MouseWheelUp}. Always the main hand. */
  SCROLL_UP,

  /** Sneak + mouse wheel backward; 1.12 {@code MouseWheelDown}. Always the main hand. */
  SCROLL_DOWN;

  /** @return whether this is a scroll (sneak + wheel) rather than a right click; scrolls always use the main hand */
  public boolean isScroll() {

    return this != USE;
  }
}
