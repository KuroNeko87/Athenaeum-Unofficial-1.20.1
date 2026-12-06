/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.interaction;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.gametest.framework.GameTestHelper;

/** Exposes the A3 test helpers (placement, player, click) to tests in other packages. */
public final class SlotInteractionGameTestsAccess {

  public static SlotTestBlockEntity place(GameTestHelper helper) {

    return SlotInteractionGameTests.place(helper, AthenaeumTestMod.SLOT_TEST_BLOCK.get(), SlotTestBlockEntity.class);
  }

  public static net.minecraft.server.level.ServerPlayer player(GameTestHelper helper) {

    return InteractionGameTests.player(helper);
  }

  public static net.minecraft.world.InteractionResult clickFront(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player,
                                                               net.minecraft.core.Direction facing, double x, double y) {

    return InteractionGameTests.clickFront(helper, player, facing, x, y);
  }

  private SlotInteractionGameTestsAccess() {
  }
}
