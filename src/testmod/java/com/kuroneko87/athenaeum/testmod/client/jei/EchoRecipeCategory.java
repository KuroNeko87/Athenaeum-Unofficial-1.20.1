package com.kuroneko87.athenaeum.testmod.client.jei;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.EchoRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * JEI category for the test mod's echo recipes (derived and explicit).
 */
public final class EchoRecipeCategory implements IRecipeCategory<EchoRecipe> {

  public static final RecipeType<EchoRecipe> TYPE = RecipeType.create(AthenaeumTestMod.MOD_ID, "echo", EchoRecipe.class);

  private final IDrawable icon;

  public EchoRecipeCategory(IGuiHelper guiHelper) {

    this.icon = guiHelper.createDrawableItemStack(new ItemStack(Items.CAMPFIRE));
  }

  @Override
  public RecipeType<EchoRecipe> getRecipeType() {

    return TYPE;
  }

  @Override
  public Component getTitle() {

    return Component.literal("Athenaeum echo (test)");
  }

  @Override
  public int getWidth() {

    return 82;
  }

  @Override
  public int getHeight() {

    return 20;
  }

  @Override
  public IDrawable getIcon() {

    return this.icon;
  }

  @Override
  public void setRecipe(IRecipeLayoutBuilder builder, EchoRecipe recipe, IFocusGroup focuses) {

    builder.addSlot(RecipeIngredientRole.INPUT, 1, 2).addIngredients(recipe.input());
    builder.addSlot(RecipeIngredientRole.OUTPUT, 61, 2).addItemStack(recipe.result());
  }
}
