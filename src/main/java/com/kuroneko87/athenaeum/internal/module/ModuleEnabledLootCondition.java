/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal.module;

import org.jetbrains.annotations.ApiStatus;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.kuroneko87.athenaeum.api.module.ModuleManager;
import com.kuroneko87.athenaeum.internal.AthenaeumRegistries;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

/**
 * Loot condition (loot tables and global loot modifiers):
 * {@code {"condition": "athenaeum:module_enabled", "mod": "<modid>", "module": "<module id>"}}.
 */
@ApiStatus.Internal
public record ModuleEnabledLootCondition(String mod, String module) implements LootItemCondition {

  @Override
  public LootItemConditionType getType() {

    return AthenaeumRegistries.MODULE_ENABLED_LOOT_CONDITION.get();
  }

  @Override
  public boolean test(LootContext context) {

    return ModuleManager.isEnabled(this.mod, this.module);
  }

  public static final class Serializer implements net.minecraft.world.level.storage.loot.Serializer<ModuleEnabledLootCondition> {

    @Override
    public void serialize(JsonObject json, ModuleEnabledLootCondition value, JsonSerializationContext context) {

      json.addProperty("mod", value.mod());
      json.addProperty("module", value.module());
    }

    @Override
    public ModuleEnabledLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {

      return new ModuleEnabledLootCondition(GsonHelper.getAsString(json, "mod"), GsonHelper.getAsString(json, "module"));
    }
  }
}
