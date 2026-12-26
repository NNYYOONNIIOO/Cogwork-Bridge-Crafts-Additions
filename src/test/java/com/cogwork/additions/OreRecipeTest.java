package com.cogwork.additions;

import static com.cogwork.additions.Additions.stack;
import static com.cogwork.additions.RegistryTest.other;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.cogworkbridge.content.processing.RecipeControl;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.*;
import com.cogwork.cogworkbridge.registry.AllItems;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.*;

import java.util.*;

class OreRecipeTest {
    @BeforeAll
    static void init() {
        RegistryTest.register();
    }

    private static InventoryCrafting grid(int width, int height, ItemStack... slots) {
        Container container =
                new Container() {
                    @Override
                    public boolean canInteractWith(EntityPlayer player) {
                        return true;
                    }
                };
        InventoryCrafting grid = new InventoryCrafting(container, width, height);
        for (int i = 0; i < slots.length; i++) grid.setInventorySlotContents(i, slots[i].copy());
        return grid;
    }

    private static IRecipe recipe(String id) throws Exception {
        return RegistryTest.readRecipe(AssetsTest.root.resolve("recipes/" + id + ".json"));
    }

    private static void craft(String id, String output, int count, ItemStack... slots)
            throws Exception {
        InventoryCrafting grid = grid(3, 3, slots);
        IRecipe recipe = recipe(id);
        assertTrue(recipe.matches(grid, null), id);
        ItemStack result = recipe.getCraftingResult(grid);
        assertTrue(ItemStack.areItemsEqual(stack(output), result), id);
        assertEquals(count, result.getCount(), id);
    }

    @Test
    void electrumPacksAcrossModsAndUnpacksNineAtATime() throws Exception {
        for (boolean block : new boolean[] {true, false}) {
            String id = block ? "electrum_block" : "electrum_ingot_from_nugget";
            ItemStack[] slots = new ItemStack[9];
            Arrays.fill(slots, other(block ? "ingotElectrum" : "nuggetElectrum"));
            slots[4] = stack(block ? "electrum_ingot" : "electrum_nugget");
            craft(id, block ? "electrum_block" : "electrum_ingot", 1, slots);
            slots[4] = other(block ? "ingotGold" : "nuggetGold");
            assertFalse(recipe(id).matches(grid(3, 3, slots), null));
        }
        craft("electrum_ingot_from_electrum_block", "electrum_ingot", 9, other("blockElectrum"));
        craft("electrum_nugget", "electrum_nugget", 9, other("ingotElectrum"));
    }

    @Test
    void connectorsAcceptBothRodConventionsWithoutConfusingMetals() throws Exception {
        ItemStack alloy = new ItemStack(AllItems.ANDESITE_ALLOY),
                slime = new ItemStack(Items.SLIME_BALL);
        for (String ore :
                Arrays.asList(
                        "stickGold",
                        "rodGold",
                        "stickElectrum",
                        "rodElectrum",
                        "rodLargeConnector"))
            craft(
                    "large_connector",
                    "large_connector",
                    2,
                    other(ore),
                    alloy,
                    other("ingotAndesiteAlloy"),
                    slime);
        assertFalse(
                recipe("large_connector")
                        .matches(grid(3, 3, other("stickCopper"), alloy, alloy, slime), null));
        craft("connector", "connector", 3, other("stickCopper"), alloy, slime);
        ItemStack iron = new ItemStack(AllItems.IRON_SHEET);
        craft(
                "spool",
                "spool",
                24,
                iron,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                other("stickIron"),
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                iron);
    }

    @Test
    void componentsUseForeignWirePowderPaperAndRedstoneTorches() throws Exception {
        ItemStack wire = other("wireElectrum"), blank = ItemStack.EMPTY;
        craft(
                "electrum_spool",
                "electrum_spool",
                1,
                blank,
                wire,
                blank,
                wire,
                stack("spool"),
                wire,
                blank,
                wire);
        craft(
                "electrum_amulet",
                "electrum_amulet",
                1,
                blank,
                wire,
                wire,
                other("ingotElectrum"),
                stack("zinc_sheet"),
                wire,
                stack("diamond_grit"),
                stack("electrum_ingot"),
                blank);
        craft(
                "diamond_grit_sandpaper",
                "diamond_grit_sandpaper",
                1,
                other("paper"),
                stack("diamond_grit"));
        for (ItemStack torch :
                Arrays.asList(other("torchRedstone"), new ItemStack(Blocks.REDSTONE_TORCH)))
            craft(
                    "capacitor_1",
                    "capacitor",
                    1,
                    stack("zinc_sheet"),
                    blank,
                    blank,
                    new ItemStack(AllItems.COPPER_SHEET),
                    blank,
                    blank,
                    torch);
    }

    private static void gold(String ore, String shape, int cost) {
        MachineRecipes.Recipe rule = Recipes.charge(other(ore));
        assertNotNull(rule, ore);
        assertTrue(ItemStack.areItemStacksEqual(stack("electrum_" + shape), rule.output), ore);
        assertEquals(cost, rule.cost, ore);
        assertEquals(360, rule.rate, ore);
    }

    @Test
    void coilRecognizesAllGoldFormsAtOriginalRates() {
        gold("blockGold", "block", 324000);
        gold("ingotGold", "ingot", 36000);
        gold("nuggetGold", "nugget", 4000);
        gold("rodGold", "rod", 18000);
        gold("stickGold", "rod", 18000);
        gold("plateGold", "sheet", 36000);
        gold("wireGold", "wire", 18000);
        assertNull(Recipes.charge(other("ingotElectrum")));
        assertNull(Recipes.charge(other("stickCopper")));
    }

    @Test
    void rollingUsesOreInputsButReturnsConcreteOutputs() {
        for (String type : Arrays.asList("ingotElectrum", "plateElectrum", "ingotSteel")) {
            ItemStack out = Recipes.roll(other(type));
            ItemStack expected =
                    type.equals("ingotSteel")
                            ? other("rodSteel")
                            : stack(
                                    type.equals("ingotElectrum")
                                            ? "electrum_rod"
                                            : "electrum_wire");
            assertTrue(ItemStack.areItemsEqual(expected, out), type);
            assertEquals(2, out.getCount());
        }
        for (String type : Arrays.asList("paper", "sugarcane", "cropBamboo"))
            assertTrue(
                    ItemStack.areItemStacksEqual(stack("straw"), Recipes.roll(other(type))), type);
        assertTrue(Recipes.roll(other("nuggetElectrum")).isEmpty());
    }

    @Test
    void mechanicalCraftingUsesStickAliasesAndAlloyWithoutDuplicatingExamples() {
        for (String id : Arrays.asList("alternator", "electric_motor")) {
            MechanicalRecipe r =
                    UpstreamProcessingRecipes.mechanicalCrafting().stream()
                            .filter(x -> x.id().equals(Additions.ID + ":mechanical_crafting/" + id))
                            .findFirst()
                            .get();
            InventoryCrafting grid = grid(r.width(), r.height());
            for (int i = 0; i < r.ingredients().size(); i++) {
                List<ItemStack> slot = r.ingredients().get(i);
                if (slot.isEmpty()) continue;
                ItemStack input = slot.get(0);
                if (i == 2) input = other("ingotAndesiteAlloy");
                if (i == 12) {
                    assertEquals(
                            1,
                            slot.stream()
                                    .filter(s -> ItemStack.areItemsEqual(s, stack("iron_rod")))
                                    .count());
                    input = other("stickIron");
                }
                grid.setInventorySlotContents(i, input.copy());
            }
            assertTrue(ItemStack.areItemStacksEqual(stack(id), r.craftResults(grid).get(0)));
            grid.setInventorySlotContents(12, other("stickWood"));
            assertTrue(r.craftResults(grid).isEmpty());
        }
    }

    @Test
    void crushingAndPressingAcceptRegisteredVariantsIncludingLaterRegistrations() {
        Recipe crush = UpstreamProcessingRecipes.find("crushing", other("gemDiamond"));
        assertSame(stack("diamond_grit").getItem(), crush.outputs().get(0).stack().getItem());
        Recipe press = UpstreamProcessingRecipes.find("pressing", other("ingotElectrum"));
        assertSame(stack("electrum_sheet").getItem(), press.outputs().get(0).stack().getItem());
        ItemStack late = new ItemStack(other("ingotElectrum").getItem(), 1, 1000);
        assertFalse(press.matches(late));
        OreDictionary.registerOre("ingotElectrum", late);
        assertTrue(press.matches(late));
        assertSame(stack("electrum_rod").getItem(), Recipes.roll(late).getItem());
    }

    private static void basin(List<MixingRecipe> recipes, String suffix, String... ores) {
        MixingRecipe r =
                recipes.stream()
                        .filter(
                                x ->
                                        x.id().startsWith(Additions.ID + ":")
                                                && x.id().endsWith("/" + suffix))
                        .findFirst()
                        .get();
        assertEquals(ores.length, r.items().size());
        for (int i = 0; i < ores.length; i++)
            assertTrue(RecipeControl.matches(r.items().get(i), other(ores[i])), ores[i]);
    }

    @Test
    void basinSupportsMetalFoodAndPlantVariants() {
        basin(UpstreamProcessingRecipes.mixing(), "electrum", "ingotGold", "ingotSilver");
        basin(UpstreamProcessingRecipes.mixing(), "biomass_from_crops", "cropWheat", "cropWheat");
        basin(
                UpstreamProcessingRecipes.mixing(),
                "biomass_from_sticks",
                Collections.nCopies(8, "stickWood").toArray(new String[0]));
        basin(
                UpstreamProcessingRecipes.compacting(),
                "cake_base",
                "egg",
                "dustSugar",
                "dustSugar",
                "foodDough");
        basin(UpstreamProcessingRecipes.compacting(), "seed_oil", "seedWheat");
    }
}
