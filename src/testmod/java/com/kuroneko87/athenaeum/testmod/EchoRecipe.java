package com.kuroneko87.athenaeum.testmod;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * Minimal single-input recipe type used to validate recipe conditions and recipe post-processing.
 *
 * @param derived {@code true} when created by the test post-processor (never from JSON), so tests can tell
 *                derived recipes from explicit ones that share the {@code derived/} id prefix
 */
public record EchoRecipe(ResourceLocation id, Ingredient input, ItemStack result, boolean derived) implements Recipe<Container> {

  @Override
  public boolean matches(Container container, Level level) {

    return !container.isEmpty() && this.input.test(container.getItem(0));
  }

  @Override
  public ItemStack assemble(Container container, RegistryAccess registryAccess) {

    return this.result.copy();
  }

  @Override
  public boolean canCraftInDimensions(int width, int height) {

    return true;
  }

  @Override
  public ItemStack getResultItem(RegistryAccess registryAccess) {

    return this.result;
  }

  @Override
  public ResourceLocation getId() {

    return this.id;
  }

  @Override
  public RecipeSerializer<?> getSerializer() {

    return AthenaeumTestMod.ECHO_SERIALIZER.get();
  }

  @Override
  public RecipeType<?> getType() {

    return AthenaeumTestMod.ECHO_TYPE.get();
  }

  public static final class Serializer implements RecipeSerializer<EchoRecipe> {

    @Override
    public EchoRecipe fromJson(ResourceLocation id, JsonObject json) {

      Ingredient input = Ingredient.fromJson(GsonHelper.getAsJsonObject(json, "input"));
      ItemStack result = ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result"));
      return new EchoRecipe(id, input, result, false);
    }

    @Override
    public EchoRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {

      return new EchoRecipe(id, Ingredient.fromNetwork(buffer), buffer.readItem(), buffer.readBoolean());
    }

    @Override
    public void toNetwork(FriendlyByteBuf buffer, EchoRecipe recipe) {

      recipe.input().toNetwork(buffer);
      buffer.writeItem(recipe.result());
      buffer.writeBoolean(recipe.derived());
    }
  }
}
