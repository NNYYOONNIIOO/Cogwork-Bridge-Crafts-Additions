package com.cogwork.additions;

import static com.cogwork.additions.Additions.*;

import static mezz.jei.api.recipe.IFocus.Mode.*;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.cogworkbridge.compat.jei.MechanicalCraftingJEI;
import com.cogwork.cogworkbridge.registry.AllBlocks;
import com.cogwork.cogworkbridge.registry.AllItems;

import mezz.jei.Internal;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.*;
import mezz.jei.gui.GuiHelper;
import mezz.jei.gui.recipes.RecipeLayout;
import mezz.jei.gui.textures.*;
import mezz.jei.ingredients.*;
import mezz.jei.plugins.vanilla.ingredients.fluid.*;
import mezz.jei.plugins.vanilla.ingredients.item.*;
import mezz.jei.recipes.RecipeRegistry;
import mezz.jei.runtime.*;
import mezz.jei.startup.*;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.fluids.*;

import org.junit.jupiter.api.*;

import java.util.*;

/** Real JEI ingredient helpers, focus index and recipe layouts; no screen or OpenGL calls. */
class JeiIntegrationTest {
    private static final Set<String> info = new HashSet<>();
    private static final Map<String, ItemStack> machines = new HashMap<>();
    private static RecipeRegistry index;

    @BeforeAll
    static void init() throws ReflectiveOperationException {
        RegistryTest.register();
        StackHelper stacks = new StackHelper(new SubtypeRegistry());
        Internal.setStackHelper(stacks);
        ModIngredientRegistration types = new ModIngredientRegistration();
        types.register(
                VanillaTypes.ITEM,
                Collections.emptyList(),
                new ItemStackHelper(stacks),
                new ItemStackRenderer());
        types.register(
                VanillaTypes.FLUID,
                Collections.emptyList(),
                new FluidStackHelper(),
                new FluidStackRenderer());
        IngredientBlacklistInternal blacklist = new IngredientBlacklistInternal();
        IngredientRegistry ingredients =
                types.createIngredientRegistry(ForgeModIdHelper.getInstance(), blacklist);
        Internal.setIngredientRegistry(ingredients);
        GuiHelper gui = new GuiHelper(ingredients, new Textures(new JeiTextureMap("textures")));
        JeiHelpers helpers = new JeiHelpers(gui, ingredients, blacklist, stacks);
        Internal.setHelpers(helpers);
        index = buildIndex(machines);
        // Only install the filter for layout visibility. JEI's public setter also
        // subscribes to world events, which require the FML launch transformer.
        java.lang.reflect.Field field = Internal.class.getDeclaredField("ingredientFilter");
        field.setAccessible(true);
        field.set(null, new IngredientFilter(blacklist));
    }

    private static RecipeRegistry buildIndex(Map<String, ItemStack> catalysts) {
        JeiHelpers helpers = Internal.getHelpers();
        IngredientRegistry ingredients = Internal.getIngredientRegistry();
        ModRegistry reg =
                new ModRegistry(helpers, ingredients) {
                    // Info page wrapping alone requires Minecraft's live font renderer.
                    @Override
                    public <T> void addIngredientInfo(
                            List<T> examples, IIngredientType<T> type, String... keys) {
                        assertSame(VanillaTypes.ITEM, type);
                        assertFalse(examples.isEmpty());
                        for (T sample : examples) assertFalse(((ItemStack) sample).isEmpty());
                        Collections.addAll(info, keys);
                    }

                    @Override
                    public void addRecipeCatalyst(Object catalyst, String... uids) {
                        super.addRecipeCatalyst(catalyst, uids);
                        for (String uid : uids) catalysts.put(uid, (ItemStack) catalyst);
                    }
                };
        JeiPlugin plugin = new JeiPlugin();
        MechanicalCraftingJEI.categories(reg);
        plugin.registerCategories(reg);
        MechanicalCraftingJEI.register(reg);
        plugin.register(reg);
        return reg.createRecipeRegistry(ingredients);
    }

    @SuppressWarnings("unchecked")
    private static IRecipeCategory<IRecipeWrapper> category(String name) {
        IRecipeCategory<IRecipeWrapper> category =
                index.getRecipeCategory(name.contains(".") ? name : ID + "." + name);
        assertNotNull(category, name);
        return category;
    }

    private static <T> List<IRecipeWrapper> lookup(String name, IFocus.Mode mode, T value) {
        List<IRecipeWrapper> results =
                index.getRecipeWrappers(category(name), index.createFocus(mode, value));
        assertFalse(results.isEmpty(), name + " " + mode + ": " + value);
        return results;
    }

    private static Ingredients get(IRecipeWrapper recipe) {
        Ingredients ing = new Ingredients();
        recipe.getIngredients(ing);
        return ing;
    }

    @Test
    void machinesAndUsageGuidesAreRegistered() throws Exception {
        for (String name : Arrays.asList("rolling", "charging", "burning")) {
            IRecipeCategory<IRecipeWrapper> category = category(name);
            assertNotNull(category.getIcon());
            ItemStack machine = machines.get(category.getUid());
            assertFalse(machine.isEmpty());
            assertEquals(
                    Collections.singletonList(machine), index.getRecipeCatalysts(category, true));
            assertEquals(
                    index.getRecipeWrappers(category).size(), lookup(name, INPUT, machine).size());
        }
        assertSame(stack("rolling_mill").getItem(), machines.get(ID + ".rolling").getItem());
        assertSame(stack("tesla_coil").getItem(), machines.get(ID + ".charging").getItem());
        assertSame(
                new ItemStack(AllBlocks.BLAZE_BURNER).getItem(),
                machines.get(ID + ".burning").getItem());
        assertSame(
                stack("diamond_grit_sandpaper").getItem(),
                machines.get("cogworkbridge.sandpaper_polishing").getItem());
        assertEquals(6, info.size());
        assertTrue(info.contains(ID + ".jei.info.servo"));
        for (String lang : Arrays.asList("en_us", "zh_cn"))
            assertTrue(ResourcesTest.lang(lang).keySet().containsAll(info));
    }

    @Test
    void rollingMatchesTheMillAndIsSearchableBothWays() {
        assertEquals(1, lookup("rolling", OUTPUT, stack("copper_wire")).size());
        assertEquals(1, lookup("rolling", INPUT, new ItemStack(AllItems.COPPER_SHEET)).size());
        assertEquals(1, lookup("rolling", INPUT, new ItemStack(RegistryTest.bamboo)).size());
        for (IRecipeWrapper page : index.getRecipeWrappers(category("rolling"))) {
            Ingredients ing = get(page);
            List<ItemStack> inputs = ing.getInputs(VanillaTypes.ITEM).get(0);
            assertFalse(inputs.isEmpty());
            for (ItemStack in : inputs)
                assertTrue(
                        ItemStack.areItemStacksEqual(
                                Recipes.roll(in), ing.getOutputs(VanillaTypes.ITEM).get(0).get(0)),
                        in.toString());
        }
    }

    @Test
    void coilIndexesMetalConversionsAndChargedCapacitor() {
        List<ItemStack> outputs = new ArrayList<>();
        Recipes.charges.forEachVisible((inputs, recipe) -> outputs.add(recipe.output));
        assertEquals(outputs.size() + 1, index.getRecipeWrappers(category("charging")).size());
        assertEquals(
                lookup("charging", INPUT, new ItemStack(Items.GOLD_INGOT)),
                lookup("charging", OUTPUT, stack("electrum_ingot")));
        Ingredients page = get(lookup("charging", INPUT, stack("capacitor")).get(0));
        assertEquals(
                0, Materials.Capacitor.energy(page.getInputs(VanillaTypes.ITEM).get(0).get(0)));
        assertEquals(
                Settings.capacitor,
                Materials.Capacitor.energy(page.getOutputs(VanillaTypes.ITEM).get(0).get(0)));
    }

    @Test
    void alternativeMetalsShareTheSamePageAndDuplicateAliasesAppearOnlyOnce() {
        List<IRecipeWrapper> rods = lookup("charging", OUTPUT, stack("electrum_rod"));
        assertEquals(1, rods.size());
        for (String ore : Arrays.asList("rodGold", "stickGold"))
            assertEquals(rods, lookup("charging", INPUT, RegistryTest.other(ore)));
        List<ItemStack> inputs = get(rods.get(0)).getInputs(VanillaTypes.ITEM).get(0);
        assertEquals(
                1,
                inputs.stream().filter(s -> ItemStack.areItemsEqual(s, stack("gold_rod"))).count());
        assertEquals(
                lookup("charging", OUTPUT, stack("electrum_ingot")),
                lookup("charging", INPUT, RegistryTest.other("ingotGold")));
        assertEquals(
                lookup("rolling", OUTPUT, stack("electrum_wire")),
                lookup("rolling", INPUT, RegistryTest.other("plateElectrum")));
    }

    @Test
    void editsReplaceInputsAndOutputsInBothJeiIndexes() {
        RecipeRegistry original = index;
        try {
            Recipes.rolling.edit(book -> book.removeByInput(Ingredient.fromItems(Items.PAPER)));
            Recipes.rolling.edit(
                    book ->
                            book.add(
                                    Ingredient.fromItems(Items.PAPER),
                                    new ItemStack(Items.STRING, 3),
                                    0,
                                    0));
            Recipes.charges.edit(
                    book -> book.removeByOutput(Ingredient.fromStacks(stack("electrum_ingot"))));
            Recipes.charges.edit(
                    book ->
                            book.add(
                                    Ingredient.fromItems(Items.COAL),
                                    new ItemStack(Items.DIAMOND),
                                    10000,
                                    120));
            index = buildIndex(new HashMap<>());
            List<IRecipeWrapper> paper = lookup("rolling", INPUT, new ItemStack(Items.PAPER));
            assertEquals(1, paper.size());
            assertEquals(paper, lookup("rolling", OUTPUT, new ItemStack(Items.STRING)));
            assertEquals(
                    3, get(paper.get(0)).getOutputs(VanillaTypes.ITEM).get(0).get(0).getCount());
            assertEquals(
                    lookup("rolling", INPUT, new ItemStack(Items.REEDS)),
                    lookup("rolling", OUTPUT, stack("straw")));
            assertTrue(
                    index.getRecipeWrappers(
                                    category("charging"),
                                    index.createFocus(OUTPUT, stack("electrum_ingot")))
                            .isEmpty());
            assertTrue(
                    index.getRecipeWrappers(
                                    category("charging"),
                                    index.createFocus(INPUT, new ItemStack(Items.GOLD_INGOT)))
                            .isEmpty());
            assertEquals(
                    lookup("charging", INPUT, new ItemStack(Items.COAL)),
                    lookup("charging", OUTPUT, new ItemStack(Items.DIAMOND)));
        } finally {
            index = original;
            Recipes.machines();
        }
    }

    @Test
    void fuelsAreIndexedByStrawBucketAndLiquid() {
        assertTrue(lookup("burning", INPUT, stack("straw")).size() >= 3);
        for (String fluid : Arrays.asList("seed_oil", "bioethanol", "lava")) {
            ItemStack bucket =
                    fluid.equals("lava")
                            ? new ItemStack(Items.LAVA_BUCKET)
                            : stack(fluid + "_bucket");
            List<IRecipeWrapper> pages = lookup("burning", INPUT, bucket);
            assertEquals(1, pages.size());
            assertEquals(pages, lookup("burning", INPUT, FluidRegistry.getFluidStack(fluid, 1000)));
            FluidStack fuel = get(pages.get(0)).getInputs(VanillaTypes.FLUID).get(0).get(0);
            assertEquals(1000, fuel.amount);
            assertEquals(fluid, fuel.getFluid().getName());
        }
    }

    @Test
    void mechanicalRecipesUseBridgeWithoutDuplicates() {
        for (String result :
                Arrays.asList(
                        "electric_motor",
                        "alternator",
                        "motor_terminal",
                        "generator_terminal",
                        "electric_pump",
                        "rotor",
                        "tesla_coil"))
            assertEquals(
                    1,
                    lookup("cogworkbridge.mechanical_crafting", OUTPUT, stack(result)).size(),
                    result);
    }

    @Test
    void layoutsExposeAllIngredientSlots() {
        for (String name : Arrays.asList("rolling", "charging", "burning")) {
            IRecipeCategory<IRecipeWrapper> category = category(name);
            for (IRecipeWrapper page : index.getRecipeWrappers(category)) {
                RecipeLayout layout = RecipeLayout.create(-1, category, page, null, 0, 0);
                assertNotNull(layout, name);
                Ingredients ing = get(page);
                layout.getItemStacks()
                        .getGuiIngredients()
                        .values()
                        .forEach(slot -> assertFalse(slot.getAllIngredients().isEmpty(), name));
                layout.getFluidStacks()
                        .getGuiIngredients()
                        .values()
                        .forEach(slot -> assertFalse(slot.getAllIngredients().isEmpty(), name));
                assertEquals(
                        ing.getInputs(VanillaTypes.ITEM).size()
                                + ing.getOutputs(VanillaTypes.ITEM).size(),
                        layout.getItemStacks().getGuiIngredients().size());
                assertEquals(
                        ing.getInputs(VanillaTypes.FLUID).size(),
                        layout.getFluidStacks().getGuiIngredients().size());
            }
        }
    }
}
