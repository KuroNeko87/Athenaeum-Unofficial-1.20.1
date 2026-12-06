package com.kuroneko87.athenaeum.testmod.client.jei;

import com.kuroneko87.athenaeum.testmod.AthenaeumTestMod;
import com.kuroneko87.athenaeum.testmod.EchoRecipe;
import com.kuroneko87.athenaeum.testmod.client.LifecycleClientDriver;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Shows echo recipes in JEI and hands JEI's view to {@link LifecycleClientDriver} (JEI visibility check).
 * Only discovered when JEI is installed; nothing else in the test mod references JEI.
 */
@JeiPlugin
public final class AthenaeumTestJeiPlugin implements IModPlugin {

  @Override
  public ResourceLocation getPluginUid() {

    return new ResourceLocation(AthenaeumTestMod.MOD_ID, "jei");
  }

  @Override
  public void registerCategories(IRecipeCategoryRegistration registration) {

    registration.addRecipeCategories(new EchoRecipeCategory(registration.getJeiHelpers().getGuiHelper()));
  }

  @Override
  public void registerRecipes(IRecipeRegistration registration) {

    Minecraft mc = Minecraft.getInstance();

    if (mc.getConnection() == null) {
      return;
    }
    List<EchoRecipe> echoes = mc.getConnection().getRecipeManager().getAllRecipesFor(AthenaeumTestMod.ECHO_TYPE.get());
    registration.addRecipes(EchoRecipeCategory.TYPE, echoes);
  }

  @Override
  public void onRuntimeAvailable(IJeiRuntime runtime) {

    LifecycleClientDriver.onJeiRuntime(() -> visible(runtime));
  }

  private static Set<ResourceLocation> visible(IJeiRuntime runtime) {

    return runtime.getRecipeManager().createRecipeLookup(EchoRecipeCategory.TYPE).get()
        .map(Recipe::getId).collect(Collectors.toCollection(TreeSet::new));
  }
}
