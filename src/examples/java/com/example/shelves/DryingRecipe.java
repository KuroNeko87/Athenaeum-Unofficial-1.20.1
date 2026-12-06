/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Example code for docs/DEVELOPER_GUIDE.md; compiled by the build, never distributed. See NOTICE.
 */
package com.example.shelves;

import com.google.gson.JsonObject;
import com.kuroneko87.athenaeum.api.recipe.RecipeJson;
import net.minecraft.core.NonNullList;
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

/** {@code {"type": "exampleshelves:drying", "ingredient": {...}, "result": {...}, "time": 200}} */
public record DryingRecipe(ResourceLocation id, Ingredient ingredient, ItemStack result, int durationTicks) implements Recipe<Container> {

  @Override public boolean matches(Container container, Level level) { return this.ingredient.test(container.getItem(0)); }
  @Override public ItemStack assemble(Container container, RegistryAccess access) { return this.result.copy(); }
  @Override public boolean canCraftInDimensions(int width, int height) { return true; }
  @Override public ItemStack getResultItem(RegistryAccess access) { return this.result; }
  @Override public NonNullList<Ingredient> getIngredients() { return NonNullList.of(Ingredient.EMPTY, this.ingredient); }
  @Override public ResourceLocation getId() { return this.id; }
  @Override public RecipeSerializer<?> getSerializer() { return ExampleShelves.DRYING_SERIALIZER.get(); }
  @Override public RecipeType<?> getType() { return ExampleShelves.DRYING.get(); }

  // region:recipe-json
  public static final class Serializer implements RecipeSerializer<DryingRecipe> {

    /** RecipeJson reports every problem with the recipe id, the field and the offending value. */
    @Override
    public DryingRecipe fromJson(ResourceLocation id, JsonObject json) {

      return new DryingRecipe(id, RecipeJson.ingredient(id, json, "ingredient"), RecipeJson.itemResult(id, json, "result"),
          RecipeJson.intAtLeast(id, json, "time", 1));
    }
    // endregion:recipe-json

    @Override
    public DryingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {

      return new DryingRecipe(id, Ingredient.fromNetwork(buf), buf.readItem(), buf.readVarInt());
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, DryingRecipe recipe) {

      recipe.ingredient.toNetwork(buf);
      buf.writeItem(recipe.result);
      buf.writeVarInt(recipe.durationTicks);
    }
  }
}
