/*
 * Athenaeum Unofficial - Minecraft 1.20.1 Forge port of codetaylor's Athenaeum (Apache-2.0).
 * Modified from the original by KuroNeko87. See NOTICE.
 */
package com.kuroneko87.athenaeum.api.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.CraftingHelper;

/**
 * Readers for recipe serializers whose errors name the recipe, the field and the offending value (D-A39), e.g.
 * {@code Recipe examplemod:x: field 'time': expected an integer >= 0, got -5}. Datapacks, CraftTweaker
 * ({@code addJsonRecipe} and typed methods that build JSON) and KubeJS ({@code event.custom}) all reach the serializer,
 * so every path gets the same validation and the same messages.
 */
public final class RecipeJson {

  /** A required ingredient (item, tag, array, or any Forge custom ingredient type). Empty ingredients are rejected. */
  public static Ingredient ingredient(ResourceLocation recipe, JsonObject json, String field) {

    JsonElement value = required(recipe, json, field);

    try {
      return Ingredient.fromJson(value, false);

    } catch (RuntimeException e) {
      throw error(recipe, field, value, e.getMessage());
    }
  }

  /** A required item result: {@code {"item": ..., "count": n, "nbt": ...}} (NBT as object or string). */
  public static ItemStack itemResult(ResourceLocation recipe, JsonObject json, String field) {

    JsonElement value = required(recipe, json, field);

    if (!value.isJsonObject()) {
      throw error(recipe, field, value, "expected an object with \"item\"");
    }
    try {
      ItemStack stack = CraftingHelper.getItemStack(value.getAsJsonObject(), true, false);

      if (stack.isEmpty()) {
        throw error(recipe, field, value, "the result is empty");
      }
      return stack;

    } catch (JsonParseException e) {
      throw e.getMessage() != null && e.getMessage().startsWith("Recipe ") ? e : error(recipe, field, value, e.getMessage());

    } catch (RuntimeException e) {
      throw error(recipe, field, value, e.getMessage());
    }
  }

  /** A required integer of at least {@code min}. */
  public static int intAtLeast(ResourceLocation recipe, JsonObject json, String field, int min) {

    return checkedInt(recipe, field, required(recipe, json, field), min);
  }

  /** An optional integer of at least {@code min}; {@code fallback} when absent. */
  public static int intAtLeast(ResourceLocation recipe, JsonObject json, String field, int min, int fallback) {

    return json.has(field) ? checkedInt(recipe, field, json.get(field), min) : fallback;
  }

  /** An optional boolean; {@code fallback} when absent. */
  public static boolean bool(ResourceLocation recipe, JsonObject json, String field, boolean fallback) {

    if (!json.has(field)) {
      return fallback;
    }
    JsonElement value = json.get(field);

    if (value instanceof JsonPrimitive primitive && primitive.isBoolean()) {
      return primitive.getAsBoolean();
    }
    throw error(recipe, field, value, "expected true or false");
  }

  /**
   * Builds the uniform error the other helpers throw, naming the recipe, the field and the offending value (cut at
   * 200 characters), so custom serializers can report problems the same way.
   *
   * @return the exception to throw
   */
  public static JsonParseException error(ResourceLocation recipe, String field, JsonElement value, String problem) {

    String text = String.valueOf(value);
    return new JsonParseException("Recipe " + recipe + ": field '" + field + "': " + problem + ", got "
        + (text.length() > 200 ? text.substring(0, 200) + "..." : text));
  }

  private static JsonElement required(ResourceLocation recipe, JsonObject json, String field) {

    if (!json.has(field) || json.get(field).isJsonNull()) {
      throw new JsonParseException("Recipe " + recipe + ": missing field '" + field + "'");
    }
    return json.get(field);
  }

  private static int checkedInt(ResourceLocation recipe, String field, JsonElement value, int min) {

    if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
      throw error(recipe, field, value, "expected an integer >= " + min);
    }
    double number = primitive.getAsDouble();

    if (number != Math.rint(number) || number < min || number > Integer.MAX_VALUE) {
      throw error(recipe, field, value, "expected an integer >= " + min);
    }
    return (int) number;
  }

  private RecipeJson() {
  }
}
