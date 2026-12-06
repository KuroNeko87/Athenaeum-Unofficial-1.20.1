/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.integration.crafttweaker;

import com.blamejared.crafttweaker.api.CraftTweakerAPI;
import com.blamejared.crafttweaker.api.annotation.ZenRegister;
import com.kuroneko87.athenaeum.api.stage.Stages;
import net.minecraft.resources.ResourceLocation;
import org.openzen.zencode.java.ZenCodeType;

/**
 * {@code mods.athenaeum.StageRequirements}: script overrides of {@code data/<ns>/athenaeum/stage_requirements/}. A script
 * value beats the datapack file; removing the line and running {@code /reload} restores the file's state.
 *
 * <pre>
 * import mods.athenaeum.StageRequirements;
 * import mods.athenaeum.StageRequirement;
 * StageRequirements.setRequirement("examplemod:drying_rack", StageRequirement.any(["farmer", "smith"]));
 * </pre>
 */
@ZenRegister
@ZenCodeType.Name("mods.athenaeum.StageRequirements")
public final class ZenStageRequirements {

  /** Named {@code setRequirement} because {@code set} is a ZenCode keyword (run 20261205-181216). */
  @ZenCodeType.Method
  public static void setRequirement(String id, ZenStageRequirement requirement) {

    set(new ResourceLocation(id), requirement, "CraftTweaker");
  }

  /** For consumers' own script methods (for example a device's {@code setGameStages}); {@code source} names the call in logs. */
  public static void set(ResourceLocation id, ZenStageRequirement requirement, String source) {

    CraftTweakerAPI.apply(new ScriptAction("Setting stage requirement " + id + " to " + requirement.asString(),
        () -> Stages.REQUIREMENTS.scripts().set(id, requirement.requirement(), source)));
  }

  /** Switches the requirement off for this load (same as a {@code {"disabled": true}} file). */
  @ZenCodeType.Method
  public static void disable(String id) {

    ResourceLocation key = new ResourceLocation(id);
    CraftTweakerAPI.apply(new ScriptAction("Disabling stage requirement " + key,
        () -> Stages.REQUIREMENTS.scripts().disable(key, "CraftTweaker")));
  }

  /** Drops this script's earlier overrides of {@code id}, so the datapack state applies again. */
  @ZenCodeType.Method
  public static void revert(String id) {

    ResourceLocation key = new ResourceLocation(id);
    CraftTweakerAPI.apply(new ScriptAction("Reverting stage requirement " + key,
        () -> Stages.REQUIREMENTS.scripts().revert(key, "CraftTweaker")));
  }

  private ZenStageRequirements() {
  }
}
