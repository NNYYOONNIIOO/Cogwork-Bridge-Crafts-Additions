package com.cogwork.additions;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;

import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

@ZenRegister
@ZenClass("mods." + Additions.ID + ".TeslaCoil")
public final class CTTeslaCoil {
    private CTTeslaCoil() {}

    @ZenMethod
    public static void addRecipe(IItemStack output, IIngredient input, int energy) {
        addRecipe(output, input, energy, Settings.coilRecipeRate);
    }

    @ZenMethod
    public static void addRecipe(IItemStack output, IIngredient input, int energy, int rate) {
        CTRecipes.add(Recipes.charges, output, input, energy, rate);
    }

    @ZenMethod
    public static void removeRecipe(IIngredient output) {
        removeByOutput(output);
    }

    @ZenMethod
    public static void removeByOutput(IIngredient output) {
        CTRecipes.removeByOutput(Recipes.charges, output);
    }

    @ZenMethod
    public static void removeByInput(IIngredient input) {
        CTRecipes.removeByInput(Recipes.charges, input);
    }

    @ZenMethod
    public static void removeAll() {
        CTRecipes.removeAll(Recipes.charges);
    }
}
