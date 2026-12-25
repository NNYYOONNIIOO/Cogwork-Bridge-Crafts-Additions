package com.cogwork.additions;

import static com.cogwork.additions.Additions.*;

import com.cogwork.cogworkbridge.registry.AllBlocks;

import mezz.jei.api.*;
import mezz.jei.api.gui.*;
import mezz.jei.api.ingredients.*;
import mezz.jei.api.recipe.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.*;

import java.util.*;

/** Discovered by JEI only. The common mod and the normal client never load JEI classes. */
@JEIPlugin
public final class JeiPlugin implements IModPlugin {
    private static final String[] CATEGORIES = {"rolling", "charging", "burning"};
    private static final String TEXT = ID + ".jei.";

    private static String uid(String category) {
        return ID + "." + category;
    }

    private static ItemStack machine(String category) {
        switch (category) {
            case "rolling":
                return stack("rolling_mill");
            case "charging":
                return stack("tesla_coil");
            case "burning":
                return new ItemStack(AllBlocks.BLAZE_BURNER);
            default:
                throw new IllegalArgumentException(category);
        }
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration reg) {
        IGuiHelper gui = reg.getJeiHelpers().getGuiHelper();
        for (String category : CATEGORIES) reg.addRecipeCategories(new Category(gui, category));
    }

    @Override
    public void register(IModRegistry reg) {
        // Crafting, furnace, mechanical crafting and processing recipes are already
        // indexed by vanilla JEI and Bridge. Only supply the additional processes.
        for (String category : CATEGORIES) reg.addRecipeCatalyst(machine(category), uid(category));
        reg.addRecipeCatalyst(stack("diamond_grit_sandpaper"), "cogworkbridge.sandpaper_polishing");

        List<Page> rolls = new ArrayList<>();
        Recipes.rolling.forEachVisible(
                (inputs, recipe) -> rolls.add(Page.roll(inputs, recipe.output)));
        reg.addRecipes(rolls, uid("rolling"));

        List<Page> charges = new ArrayList<>();
        Recipes.charges.forEachVisible(
                (inputs, recipe) ->
                        charges.add(
                                Page.charge(
                                        inputs,
                                        recipe.output,
                                        recipe.cost,
                                        Math.min(recipe.rate, Settings.coilRecipeRate))));
        // Generic FE charging is not a conversion. Don't advertise it for an overridden input.
        if (Recipes.charge(stack("capacitor")) == null) {
            charges.add(
                    Page.charge(
                            Collections.singletonList(stack("capacitor")),
                            Materials.Capacitor.chargedStack(),
                            Settings.capacitor,
                            Math.min(Settings.capRate, Settings.coilRate)));
        }
        reg.addRecipes(charges, uid("charging"));

        List<Page> fuels = new ArrayList<>();
        for (Fluid fluid : FluidRegistry.getRegisteredFluids().values()) {
            int ticks = Burner.duration(fluid.getName());
            if (ticks > 0) fuels.add(Page.fuel(fluid, ticks));
        }
        reg.addRecipes(fuels, uid("burning"));

        info(reg, "drive", "electric_motor", "alternator");
        info(reg, "servo", "servo_motor");
        info(
                reg,
                "wiring",
                "connector",
                "large_connector",
                "small_light_connector",
                "copper_spool",
                "gold_spool",
                "electrum_spool",
                "festive_spool");
        info(reg, "rotors", "rotor", "stator", "motor_terminal", "generator_terminal");
        info(reg, "coil", "tesla_coil", "capacitor");
        info(reg, "burner", "straw", "seed_oil_bucket", "bioethanol_bucket");
    }

    private static void info(IModRegistry reg, String page, String... names) {
        List<ItemStack> examples = new ArrayList<>();
        for (String name : names) examples.add(stack(name));
        reg.addIngredientInfo(examples, VanillaTypes.ITEM, TEXT + "info." + page);
    }

    private static final class Page implements IRecipeWrapper {
        final List<List<ItemStack>> inputs;
        final ItemStack output;
        final FluidStack fluid;
        final String label;
        final Object[] values;

        private Page(
                List<List<ItemStack>> inputs,
                ItemStack output,
                FluidStack fluid,
                String label,
                Object... values) {
            this.inputs = inputs;
            this.output = output.copy();
            this.fluid = fluid;
            this.label = label;
            this.values = values;
        }

        static Page roll(List<ItemStack> alternatives, ItemStack out) {
            return new Page(
                    Collections.singletonList(alternatives), out, null, "roll", Settings.millTicks);
        }

        static Page charge(List<ItemStack> inputs, ItemStack out, int cost, int rate) {
            return new Page(
                    Collections.singletonList(inputs),
                    out,
                    null,
                    "cost",
                    cost,
                    Math.min(rate, Math.min(cost, Settings.coilSize)));
        }

        static Page fuel(Fluid f, int ticks) {
            FluidStack fluid = new FluidStack(f, Fluid.BUCKET_VOLUME);
            List<List<ItemStack>> inputs = new ArrayList<>();
            inputs.add(Collections.singletonList(stack("straw")));
            // Also index the actual bucket so U works from the item list. Pipe-only
            // fuels must keep their fluid entry even if they have no container.
            ItemStack bucket =
                    Liquids.liquids.containsKey(f.getName())
                            ? stack(f.getName() + "_bucket")
                            : FluidUtil.getFilledBucket(fluid.copy());
            if (!bucket.isEmpty()) inputs.add(Collections.singletonList(bucket));
            return new Page(inputs, ItemStack.EMPTY, fluid, "time", ticks);
        }

        @Override
        public void getIngredients(IIngredients ing) {
            ing.setInputLists(VanillaTypes.ITEM, inputs);
            if (!output.isEmpty()) ing.setOutput(VanillaTypes.ITEM, output);
            if (fluid != null) ing.setInput(VanillaTypes.FLUID, fluid);
        }

        @Override
        public void drawInfo(Minecraft mc, int width, int height, int mx, int my) {
            String text = I18n.format(TEXT + label, values);
            if (fluid != null) {
                String heat = Burner.high(fluid.getFluid().getName()) ? "hot" : "warm";
                text = I18n.format(TEXT + heat) + "   " + text;
            }
            int y = 32;
            for (String line : mc.fontRenderer.listFormattedStringToWidth(text, width - 4)) {
                mc.fontRenderer.drawString(
                        line, (width - mc.fontRenderer.getStringWidth(line)) / 2, y, 0x424242);
                y += mc.fontRenderer.FONT_HEIGHT + 1;
            }
        }
    }

    private static final class Category implements IRecipeCategory<Page> {
        final String category;
        final IDrawable background, slot, icon, track, arrow;

        Category(IGuiHelper gui, String key) {
            category = key;
            background = gui.createBlankDrawable(166, 54);
            slot = gui.getSlotDrawable();
            icon = gui.createDrawableIngredient(machine(key));
            ResourceLocation furnace =
                    new ResourceLocation("minecraft", "textures/gui/container/furnace.png");
            track = gui.createDrawable(furnace, 79, 34, 24, 17);
            arrow =
                    gui.drawableBuilder(furnace, 176, 14, 24, 17)
                            .buildAnimated(40, IDrawableAnimated.StartDirection.LEFT, false);
        }

        @Override
        public String getUid() {
            return uid(category);
        }

        @Override
        public String getTitle() {
            return I18n.format(TEXT + category);
        }

        @Override
        public String getModName() {
            return "Cogwork Bridge Crafts & Additions";
        }

        @Override
        public IDrawable getBackground() {
            return background;
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        private void drawArrow(Minecraft mc, int x) {
            track.draw(mc, x, 9);
            arrow.draw(mc, x, 9);
        }

        @Override
        public void drawExtras(Minecraft mc) {
            if (category.equals("burning")) {
                slot.draw(mc, 61, 8);
                drawArrow(mc, 96);
                icon.draw(mc, 139, 9);
            } else {
                drawArrow(mc, 39);
                icon.draw(mc, 75, 9);
                drawArrow(mc, 103);
            }
        }

        private void item(IGuiItemStackGroup items, int index, boolean input, int x) {
            items.init(index, input, x, 8);
            items.setBackground(index, slot);
        }

        @Override
        public void setRecipe(IRecipeLayout layout, Page page, IIngredients ing) {
            IGuiItemStackGroup items = layout.getItemStacks();
            if (page.fluid == null) {
                item(items, 0, true, 9);
                item(items, 1, false, 139);
            } else {
                boolean bucket = page.inputs.size() > 1;
                item(items, 0, true, bucket ? 9 : 35);
                if (bucket) item(items, 1, true, 35);
                items.addTooltipCallback(
                        (slotIndex, input, ingredient, tip) ->
                                tip.add(
                                        I18n.format(
                                                TEXT
                                                        + (slotIndex == 0
                                                                ? "straw_hint"
                                                                : "bucket_hint"))));
                IGuiFluidStackGroup tanks = layout.getFluidStacks();
                tanks.init(0, true, 62, 9, 16, 16, Fluid.BUCKET_VOLUME, true, null);
                tanks.set(ing);
            }
            items.set(ing);
        }
    }
}
