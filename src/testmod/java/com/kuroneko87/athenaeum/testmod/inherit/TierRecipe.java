/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.testmod.inherit;

import com.google.gson.JsonObject;
import com.kuroneko87.athenaeum.api.recipe.RecipeJson;
import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * A5.3 fixture: one recipe class for the six test types {@code athenaeum_testmod:tier_a .. tier_d, cycle_x, cycle_y}
 * (one serializer per type). {@code time} stands for a device duration; {@code inherit} is the per-recipe flag a
 * consumer's serializer reads (Pyrotech D-35); {@code derived} marks recipes made by a rule (never read from JSON).
 */
public record TierRecipe(ResourceLocation id, String tier, Ingredient input, ItemStack result, int time, boolean inherit, boolean derived)
    implements Recipe<Container> {

  public TierRecipe withDerived(ResourceLocation newId, String newTier, int newTime) {

    return new TierRecipe(newId, newTier, this.input, this.result.copy(), newTime, true, true);
  }

  @Override
  public boolean matches(Container container, Level level) {

    return !container.isEmpty() && this.input.test(container.getItem(0));
  }

  @Override
  public ItemStack assemble(Container container, RegistryAccess access) {

    return this.result.copy();
  }

  @Override
  public boolean canCraftInDimensions(int width, int height) {

    return true;
  }

  @Override
  public ItemStack getResultItem(RegistryAccess access) {

    return this.result;
  }

  @Override
  public ResourceLocation getId() {

    return this.id;
  }

  @Override
  public boolean isSpecial() {

    return true;
  }

  @Override
  public RecipeSerializer<?> getSerializer() {

    return AthenaeumTestMod.TIER_SERIALIZERS.get(this.tier).get();
  }

  @Override
  public RecipeType<?> getType() {

    return AthenaeumTestMod.TIER_TYPES.get(this.tier).get();
  }

  public static final class Serializer implements RecipeSerializer<TierRecipe> {

    private final String tier;

    public Serializer(String tier) {

      this.tier = tier;
    }

    @Override
    public TierRecipe fromJson(ResourceLocation id, JsonObject json) {

      return new TierRecipe(id, this.tier, RecipeJson.ingredient(id, json, "input"), RecipeJson.itemResult(id, json, "result"),
          RecipeJson.intAtLeast(id, json, "time", 1), RecipeJson.bool(id, json, "inherit", true), false);
    }

    @Override
    public TierRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {

      return new TierRecipe(id, this.tier, Ingredient.fromNetwork(buffer), buffer.readItem(), buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean());
    }

    @Override
    public void toNetwork(FriendlyByteBuf buffer, TierRecipe recipe) {

      recipe.input.toNetwork(buffer);
      buffer.writeItem(recipe.result);
      buffer.writeVarInt(recipe.time);
      buffer.writeBoolean(recipe.inherit);
      buffer.writeBoolean(recipe.derived);
    }
  }
}
