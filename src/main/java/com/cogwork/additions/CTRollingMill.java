package com.cogwork.additions;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;

import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods." + Additions.ID + ".RollingMill")
public final class CTRollingMill {
    private CTRollingMill() {}

    @ZenMethod
    public static void addRecipe(IItemStack output, IIngredient input) {
        CTRecipes.add(Recipes.rolling, output, input, 0, 0);
    }

    @ZenMethod
    public static void removeRecipe(IIngredient output) {
        removeByOutput(output);
    }

    @ZenMethod
    public static void removeByOutput(IIngredient output) {
        CTRecipes.removeByOutput(Recipes.rolling, output);
    }

    @ZenMethod
    public static void removeByInput(IIngredient input) {
        CTRecipes.removeByInput(Recipes.rolling, input);
    }

    @ZenMethod
    public static void removeAll() {
        CTRecipes.removeAll(Recipes.rolling);
    }
}
