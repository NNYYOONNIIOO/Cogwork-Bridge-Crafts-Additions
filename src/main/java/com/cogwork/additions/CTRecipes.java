package com.cogwork.additions;

import crafttweaker.CraftTweakerAPI;
import crafttweaker.IAction;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.api.oredict.IOreDictEntry;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.oredict.OreDictionary;

import java.util.function.Consumer;

/** Only the two ZenRegister entry points reference this optional adapter. */
final class CTRecipes {
    private CTRecipes() {}

    private static void change(
            MachineRecipes book, String description, Consumer<MachineRecipes> edit) {
        CraftTweakerAPI.apply(
                new IAction() {
                    @Override
                    public void apply() {
                        book.edit(edit);
                    }

                    @Override
                    public String describe() {
                        String machine = book == Recipes.charges ? "Tesla Coil" : "Rolling Mill";
                        return "Cogwork Bridge Crafts & Additions / "
                                + machine
                                + ": "
                                + description;
                    }
                });
    }

    private static Ingredient ingredient(IIngredient value) {
        if (value == null) throw new IllegalArgumentException("Expected an ingredient");
        // Retain CraftTweaker's metadata, NBT and ore matching, not just the first example.
        Ingredient input = CraftTweakerMC.getIngredient(value);
        // An ore entry may be populated later in the same script or during Forge init.
        if (input == Ingredient.EMPTY
                || !(value instanceof IOreDictEntry) && input.getMatchingStacks().length == 0)
            throw new IllegalArgumentException("Ingredient has no matching items: " + value);
        return input;
    }

    static void add(
            MachineRecipes book, IItemStack output, IIngredient input, int energy, int rate) {
        if (book == Recipes.charges && (energy <= 0 || rate <= 0))
            throw new IllegalArgumentException("Tesla Coil requires positive FE and FE/t");
        if (input == null || input.getAmount() != 1)
            throw new IllegalArgumentException("Machine recipes consume exactly one input item");
        ItemStack out = CraftTweakerMC.getItemStack(output);
        if (out.isEmpty()
                || out.getCount() > out.getMaxStackSize()
                || out.getItemDamage() == OreDictionary.WILDCARD_VALUE)
            throw new IllegalArgumentException("Output must be a concrete, non-empty legal stack");
        Ingredient in = ingredient(input);
        change(
                book,
                "add " + input + " -> " + output,
                recipes -> recipes.add(in, out, energy, rate));
    }

    static void removeByInput(MachineRecipes book, IIngredient input) {
        Ingredient match = ingredient(input);
        change(book, "remove input " + input, recipes -> recipes.removeByInput(match));
    }

    static void removeByOutput(MachineRecipes book, IIngredient output) {
        Ingredient match = ingredient(output);
        change(book, "remove output " + output, recipes -> recipes.removeByOutput(match));
    }

    static void removeAll(MachineRecipes book) {
        change(book, "remove all conversions", MachineRecipes::clear);
    }
}
