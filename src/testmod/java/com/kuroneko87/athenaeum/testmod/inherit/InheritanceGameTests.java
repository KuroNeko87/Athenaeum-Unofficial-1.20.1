/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inherit;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * A5.3 GameTests: the inheritance engine on the loaded server state ({@link InheritanceFixtures} has the fixture map).
 * The same checks also run inside every lifecycle check, i.e. after reloads and with CraftTweaker / KubeJS installed.
 * The malformed switch fixture logs one expected ERROR per load.
 */
@GameTestHolder(AthenaeumTestMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class InheritanceGameTests {

  private static final String T = "empty";

  @GameTest(template = T)
  public static void inheritanceOrderAndTransitive(GameTestHelper helper) {

    pass(helper, InheritanceFixtures.checkOrderAndTransitive(helper.getLevel().getServer()));
  }

  @GameTest(template = T)
  public static void inheritanceExplicitWinsAndCollisions(GameTestHelper helper) {

    pass(helper, InheritanceFixtures.checkExplicitAndCollisions(helper.getLevel().getServer()));
  }

  @GameTest(template = T)
  public static void inheritanceExclusionsAndFlags(GameTestHelper helper) {

    pass(helper, InheritanceFixtures.checkExclusionsAndFlags(helper.getLevel().getServer()));
  }

  @GameTest(template = T)
  public static void inheritanceSwitchesAndCycles(GameTestHelper helper) {

    pass(helper, InheritanceFixtures.checkSwitchesAndCycles(helper.getLevel().getServer()));
  }

  @GameTest(template = T)
  public static void inheritanceScriptBindings(GameTestHelper helper) {

    pass(helper, InheritanceFixtures.checkScriptBindings());
  }

  private static void pass(GameTestHelper helper, List<String> problems) {

    if (!problems.isEmpty()) {
      problems.forEach(p -> AthenaeumTestMod.LOGGER.error("[inheritance] {}", p));
      throw new GameTestAssertException(problems.size() + " inheritance problem(s), first: " + problems.get(0));
    }
    helper.succeed();
  }

  private InheritanceGameTests() {
  }
}
