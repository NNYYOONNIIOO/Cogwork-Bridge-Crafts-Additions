package com.cogwork.additions;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Ordered, single-input conversions. Both machine slots and JEI use the same lookup. */
final class MachineRecipes {
    static final class Recipe {
        final Ingredient input;
        final ItemStack output;
        final int cost, rate;

        private Recipe(Ingredient input, ItemStack output, int cost, int rate) {
            this.input = input;
            this.output = output.copy();
            this.cost = cost;
            this.rate = rate;
        }
    }

    private final List<Recipe> rules = new ArrayList<>();
    // CraftTweaker normally runs in Register<IRecipe>, before FML init installs our defaults.
    private List<Consumer<MachineRecipes>> pending = new ArrayList<>();

    void edit(Consumer<MachineRecipes> change) {
        if (pending != null) pending.add(change);
        else change.accept(this);
    }

    void finishRegistration() {
        if (pending == null) return;
        for (Consumer<MachineRecipes> change : pending) change.accept(this);
        pending = null;
    }

    void add(Ingredient input, ItemStack output, int cost, int rate) {
        rules.add(new Recipe(input, output, cost, rate));
    }

    void removeByInput(Ingredient input) {
        // Mask only matching variants of earlier rules, not the rest of an ore group.
        // A later add can intentionally provide a replacement for this input.
        rules.add(new Recipe(input, ItemStack.EMPTY, 0, 0));
    }

    void removeByOutput(Ingredient output) {
        rules.removeIf(r -> !r.output.isEmpty() && output.apply(r.output));
    }

    void clear() {
        rules.clear();
    }

    Recipe find(ItemStack input) {
        if (input.isEmpty()) return null;
        for (int i = rules.size() - 1; i >= 0; --i) {
            Recipe rule = rules.get(i);
            if (rule.input.apply(input)) return rule.output.isEmpty() ? null : rule;
        }
        return null;
    }

    void forEachVisible(BiConsumer<List<ItemStack>, Recipe> visitor) {
        for (Recipe rule : rules) {
            if (rule.output.isEmpty()) continue;
            List<ItemStack> examples = new ArrayList<>();
            for (ItemStack example : rule.input.getMatchingStacks()) {
                if (example.isEmpty()) continue;
                ItemStack one = example.copy();
                one.setCount(1);
                if (find(one) == rule) examples.add(one);
            }
            if (!examples.isEmpty()) visitor.accept(examples, rule);
        }
    }
}
