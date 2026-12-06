/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.render;

import net.minecraft.world.item.ItemStack;

/**
 * Where a slot draws a given item (1.12 {@code IInteractionItemStack#getTransform}, which could depend on the item).
 * Called by client renderers every frame: return prebuilt {@link Transform}s, do not build new ones per call.
 */
@FunctionalInterface
public interface DisplayTransform {

  /**
   * @param stack the displayed stack (do not modify)
   * @return the transform to draw it with; never {@code null}
   */
  Transform transform(ItemStack stack);

  /** @return a display transform that ignores the item */
  static DisplayTransform constant(Transform transform) {

    return stack -> transform;
  }
}
