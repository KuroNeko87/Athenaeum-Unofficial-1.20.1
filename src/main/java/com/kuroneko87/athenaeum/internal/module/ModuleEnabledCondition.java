/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.module;

import org.jetbrains.annotations.ApiStatus;

import com.google.gson.JsonObject;
import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.api.module.ModuleManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;

/**
 * Forge recipe / data condition: {@code {"type": "athenaeum:module_enabled", "mod": "<modid>", "module": "<module id>"}}.
 * <p>
 * Replaces the 1.12 per-mod {@code modules_enabled} recipe condition factory (Pyrotech's
 * {@code ModPyrotechConfig.ConditionConfig}) with one generic condition parameterised by mod id.
 * Unknown mods or modules evaluate to {@code false} (and are logged), so a datapack referencing a
 * missing mod never loads content by accident.
 */
@ApiStatus.Internal
public record ModuleEnabledCondition(String mod, String module) implements ICondition {

  public static final ResourceLocation ID = com.kuroneko87.athenaeum.api.module.ModuleConditions.ID;

  @Override
  public ResourceLocation getID() {

    return ID;
  }

  @Override
  public boolean test(IContext context) {

    if (ModuleManager.get(this.mod).map(m -> m.module(this.module) == null).orElse(true)) {
      Athenaeum.LOGGER.warn("Condition {} references unknown module '{}:{}' - evaluating to false", ID, this.mod, this.module);
      return false;
    }
    return ModuleManager.isEnabled(this.mod, this.module);
  }

  @Override
  public String toString() {

    return "module_enabled(\"" + this.mod + ":" + this.module + "\")";
  }

  public static final class Serializer implements IConditionSerializer<ModuleEnabledCondition> {

    public static final Serializer INSTANCE = new Serializer();

    private Serializer() {
    }

    @Override
    public void write(JsonObject json, ModuleEnabledCondition value) {

      json.addProperty("mod", value.mod());
      json.addProperty("module", value.module());
    }

    @Override
    public ModuleEnabledCondition read(JsonObject json) {

      return new ModuleEnabledCondition(GsonHelper.getAsString(json, "mod"), GsonHelper.getAsString(json, "module"));
    }

    @Override
    public ResourceLocation getID() {

      return ID;
    }
  }
}
