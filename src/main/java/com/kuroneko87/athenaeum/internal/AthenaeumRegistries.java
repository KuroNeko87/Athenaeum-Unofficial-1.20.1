/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.internal;

import org.jetbrains.annotations.ApiStatus;

import com.kuroneko87.athenaeum.Athenaeum;
import com.kuroneko87.athenaeum.internal.module.ModuleEnabledCondition;
import com.kuroneko87.athenaeum.internal.module.ModuleEnabledLootCondition;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * Athenaeum's own registry objects: data conditions shared by every consuming mod.
 */
@ApiStatus.Internal
public final class AthenaeumRegistries {

  private static final DeferredRegister<LootItemConditionType> LOOT_CONDITIONS =
      DeferredRegister.create(Registries.LOOT_CONDITION_TYPE, Athenaeum.MOD_ID);

  public static final RegistryObject<LootItemConditionType> MODULE_ENABLED_LOOT_CONDITION =
      LOOT_CONDITIONS.register("module_enabled", () -> new LootItemConditionType(new ModuleEnabledLootCondition.Serializer()));

  public static void register(IEventBus modBus) {

    LOOT_CONDITIONS.register(modBus);
    modBus.addListener(AthenaeumRegistries::onRegister);
  }

  private static void onRegister(RegisterEvent event) {

    // Forge 1.20.1 recipe/data conditions are registered through CraftingHelper; doing it during the
    // recipe-serializer registry event guarantees it happens once, before any datapack is read.
    if (event.getRegistryKey().equals(Registries.RECIPE_SERIALIZER)) {
      CraftingHelper.register(ModuleEnabledCondition.Serializer.INSTANCE);
    }
  }

  private AthenaeumRegistries() {
  }
}
