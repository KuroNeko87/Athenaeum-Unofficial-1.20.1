/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.module;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.internal.module.ModuleEnabledCondition;
import com.kuroneko87.athenaeum.internal.module.ModuleEnabledLootCondition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.crafting.conditions.ICondition;

/**
 * Factories for the {@code athenaeum:module_enabled} data conditions, for use in data generation
 * (e.g. {@code ConditionalRecipe.builder().addCondition(ModuleConditions.recipe("examplemod", "tech.basic"))})
 * and in code that builds loot tables or global loot modifiers.
 *
 * <h2>JSON forms (stable data format)</h2>
 * <pre>
 * recipe:  {"type": "athenaeum:module_enabled", "mod": "examplemod", "module": "tech.basic"}
 * loot:    {"condition": "athenaeum:module_enabled", "mod": "examplemod", "module": "tech.basic"}
 * </pre>
 * Both evaluate {@link ModuleManager#isEnabled(String, String)}; an unknown mod or module evaluates to
 * {@code false} (and is logged for recipes). Side: common; evaluated on the logical server.
 */
public final class ModuleConditions {

  /**
   * Id of both the recipe condition and the loot condition type.
   */
  public static final ResourceLocation ID = new ResourceLocation(Athenaeum.MOD_ID, "module_enabled");

  /**
   * @return a Forge recipe condition that holds while the module is effectively enabled
   */
  public static ICondition recipe(String modId, String moduleId) {

    return new ModuleEnabledCondition(modId, moduleId);
  }

  /**
   * @return a loot condition builder that holds while the module is effectively enabled
   */
  public static LootItemCondition.Builder loot(String modId, String moduleId) {

    return () -> new ModuleEnabledLootCondition(modId, moduleId);
  }

  private ModuleConditions() {
  }
}
