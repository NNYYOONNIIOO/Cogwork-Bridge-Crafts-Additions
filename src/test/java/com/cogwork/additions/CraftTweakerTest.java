package com.cogwork.additions;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.cogworkbridge.registry.AllItems;

import crafttweaker.CraftTweakerAPI;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.api.oredict.IOreDictEntry;
import crafttweaker.mc1120.brackets.BracketHandlerItem;
import crafttweaker.mc1120.brackets.BracketHandlerOre;
import crafttweaker.zenscript.CrtStoringErrorLogger;
import crafttweaker.zenscript.GlobalRegistry;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.junit.jupiter.api.*;

import stanhebben.zenscript.ZenModule;

import java.util.*;

/** Use the actual 1.12 CraftTweaker compiler, bracket handlers and action queue. */
class CraftTweakerTest {
    @BeforeAll
    static void register() throws ClassNotFoundException {
        RegistryTest.register();
        // No FML launch transformer in JUnit: the unrelated creative-tab scan reads
        // a field normally opened by crafttweaker_at.cfg. Skip only that scan.
        CreativeTabs[] tabs = CreativeTabs.CREATIVE_TAB_ARRAY.clone();
        try {
            Arrays.fill(CreativeTabs.CREATIVE_TAB_ARRAY, null);
            Class.forName(CraftTweakerMC.class.getName());
        } finally {
            System.arraycopy(tabs, 0, CreativeTabs.CREATIVE_TAB_ARRAY, 0, tabs.length);
        }
        for (Class<?> api :
                Arrays.asList(
                        IIngredient.class,
                        IItemStack.class,
                        IOreDictEntry.class,
                        BracketHandlerItem.class,
                        BracketHandlerOre.class,
                        CTRollingMill.class,
                        CTTeslaCoil.class)) {
            assertTrue(api.isAnnotationPresent(ZenRegister.class), api.getName());
            CraftTweakerAPI.registerClass(api);
        }
        // Only the name -> item map is needed; skip building the creative tab for every mod.
        for (ResourceLocation name : ForgeRegistries.ITEMS.getKeys())
            BracketHandlerItem.getItemNames()
                    .put(name.toString(), ForgeRegistries.ITEMS.getValue(name));
    }

    @AfterEach
    void defaults() {
        Recipes.machines();
    }

    private static IItemStack item(Item item) {
        return CraftTweakerMC.getIItemStack(new ItemStack(item));
    }

    @Test
    void scriptCompilesAndChangesBothMachines() throws Exception {
        String script =
                String.join(
                        "\n",
                        "import mods.cogwork_bridge_crafts_additions.TeslaCoil;",
                        "import mods.cogwork_bridge_crafts_additions.RollingMill;",
                        "TeslaCoil.removeByInput(<ore:ingotGold>);",
                        "TeslaCoil.addRecipe(<cogwork_bridge_crafts_additions:electrum_ingot>,"
                                + " <ore:ingotGold>, 18000, 360);",
                        "RollingMill.removeByOutput(<cogwork_bridge_crafts_additions:copper_wire>);",
                        "RollingMill.addRecipe(<cogwork_bridge_crafts_additions:copper_wire> * 3,"
                                + " <ore:plateCopper>);");
        CrtStoringErrorLogger logger = (CrtStoringErrorLogger) GlobalRegistry.getErrors();
        ZenModule compiled =
                ZenModule.compileScriptString(
                        script,
                        "cogwork_additions.zs",
                        GlobalRegistry.getEnvironment(),
                        getClass().getClassLoader());
        assertTrue(logger.getErrors().isEmpty(), logger.getErrors().toString());
        Runnable run = compiled.getMain();
        assertNotNull(run);
        run.run();
        MachineRecipes.Recipe recipe = Recipes.charge(new ItemStack(Items.GOLD_INGOT));
        assertEquals(18000, recipe.cost);
        assertSame(recipe, Recipes.charge(RegistryTest.other("ingotGold")));
        assertEquals(360, recipe.rate);
        assertSame(Additions.ITEMS.get("electrum_ingot"), recipe.output.getItem());
        DriveTile mill = new DriveTile(Kind.ROLLING_MILL);
        assertTrue(mill.feedMill(new ItemStack(AllItems.COPPER_SHEET, 2), false));
        for (int i = 0; i < Settings.millTicks; i++) mill.rollAt(16);
        assertEquals(1, mill.mill.getStackInSlot(0).getCount());
        ItemStack wires = mill.mill.extractItem(1, 64, false);
        assertSame(Additions.ITEMS.get("copper_wire"), wires.getItem());
        assertEquals(3, wires.getCount());
    }

    @Test
    void removingOneVariantPreservesOtherMembersOfTheSameOre() {
        CTTeslaCoil.removeByInput(item(Items.GOLD_INGOT));
        assertNull(Recipes.charge(new ItemStack(Items.GOLD_INGOT)));
        assertEquals(36000, Recipes.charge(RegistryTest.other("ingotGold")).cost);
        CTRollingMill.removeByInput(
                CraftTweakerMC.getIItemStack(RegistryTest.other("plateElectrum")));
        assertTrue(Recipes.roll(RegistryTest.other("plateElectrum")).isEmpty());
        assertEquals(2, Recipes.roll(Additions.stack("electrum_sheet")).getCount());
        assertEquals(2, Recipes.roll(RegistryTest.other("ingotElectrum")).getCount());
    }

    @Test
    void earlyActionsRunOnceAfterDefaultsInScriptOrder() {
        MachineRecipes book = new MachineRecipes();
        Ingredient input = Ingredient.fromItems(Items.GOLD_INGOT);
        book.edit(b -> b.removeByInput(input));
        book.edit(b -> b.add(input, new ItemStack(Items.DIAMOND), 100, 10));
        book.add(input, new ItemStack(Items.EMERALD), 500, 20);
        book.finishRegistration();
        assertSame(Items.DIAMOND, book.find(new ItemStack(Items.GOLD_INGOT)).output.getItem());
        book.edit(b -> b.removeByOutput(Ingredient.fromItems(Items.DIAMOND)));
        book.finishRegistration();
        assertNull(book.find(new ItemStack(Items.GOLD_INGOT)));
    }

    @Test
    void removeOneVariantAndReplaceItWithoutAStalePage() {
        CTRollingMill.removeByInput(item(Items.PAPER));
        assertTrue(Recipes.roll(new ItemStack(Items.PAPER)).isEmpty());
        assertSame(
                Additions.ITEMS.get("straw"), Recipes.roll(new ItemStack(Items.REEDS)).getItem());
        CTRollingMill.addRecipe(item(Items.STRING), item(Items.PAPER));
        List<Item> visible = new ArrayList<>();
        Recipes.rolling.forEachVisible(
                (inputs, recipe) -> {
                    for (ItemStack stack : inputs)
                        if (stack.getItem() == Items.PAPER) visible.add(recipe.output.getItem());
                });
        assertEquals(Collections.singletonList(Items.STRING), visible);
        CTRollingMill.removeRecipe(item(Items.STRING));
        assertTrue(Recipes.roll(new ItemStack(Items.PAPER)).isEmpty());
        CTRollingMill.removeAll();
        assertTrue(Recipes.roll(new ItemStack(Items.REEDS)).isEmpty());
        assertNotNull(Recipes.charge(new ItemStack(Items.GOLD_NUGGET)));
    }

    @Test
    void coilPaysExactCostAndHandlesPartialExtractionOfMultiItemOutput() {
        CTTeslaCoil.removeRecipe(item(Additions.ITEMS.get("electrum_ingot")));
        assertNull(Recipes.charge(new ItemStack(Items.GOLD_INGOT)));
        CTTeslaCoil.addRecipe(
                CraftTweakerMC.getIItemStack(new ItemStack(Items.DIAMOND, 3)),
                item(Items.GOLD_INGOT),
                87,
                40);
        Coil coil = new Coil();
        coil.power.load(200);
        assertTrue(coil.slot.insertItem(0, new ItemStack(Items.GOLD_INGOT), false).isEmpty());
        for (int i = 0; i < 2; i++) coil.charge(BlockPos.ORIGIN, EnumFacing.DOWN);
        assertEquals(120, coil.power.getEnergyStored());
        assertTrue(coil.slot.extractItem(0, 64, false).isEmpty());
        coil.charge(BlockPos.ORIGIN, EnumFacing.DOWN);
        assertEquals(113, coil.power.getEnergyStored());
        assertEquals(1, coil.slot.extractItem(0, 1, false).getCount());
        assertFalse(coil.accepts(new ItemStack(Items.GOLD_INGOT)));
        Coil restored = new Coil();
        restored.readFromNBT(coil.writeToNBT(new NBTTagCompound()));
        ItemStack rest = restored.slot.extractItem(0, 64, false);
        assertSame(Items.DIAMOND, rest.getItem());
        assertEquals(2, rest.getCount());
        assertTrue(restored.accepts(new ItemStack(Items.GOLD_INGOT)));
    }

    @Test
    void metadataAndTaggedOutputsArePreservedAndCopied() {
        ItemStack tagged = new ItemStack(Items.DIAMOND);
        tagged.setStackDisplayName("Charged");
        IItemStack coal = item(Items.COAL);
        CTTeslaCoil.removeAll();
        assertNull(Recipes.charge(new ItemStack(Items.GOLD_INGOT)));
        CTTeslaCoil.addRecipe(CraftTweakerMC.getIItemStack(tagged), coal, 1000);
        tagged.setCount(0);
        MachineRecipes.Recipe result = Recipes.charge(new ItemStack(Items.COAL));
        assertEquals(Settings.coilRecipeRate, result.rate);
        assertEquals("Charged", result.output.getDisplayName());
        assertNull(Recipes.charge(new ItemStack(Items.COAL, 1, 1)));
        assertFalse(Recipes.roll(new ItemStack(Items.REEDS)).isEmpty());
    }

    @Test
    void outputSelectorsIgnoreStackSizeAndNbtFiltersOnlyRemoveExactInputs() {
        CTRollingMill.removeByOutput(item(Additions.ITEMS.get("copper_wire")).withAmount(2));
        assertTrue(Recipes.roll(new ItemStack(AllItems.COPPER_SHEET)).isEmpty());
        ItemStack named = new ItemStack(Items.PAPER);
        named.setStackDisplayName("Receipt");
        IItemStack filter = CraftTweakerMC.getIItemStack(named);
        CTRollingMill.removeByInput(filter.withTag(filter.getTag(), true));
        assertTrue(Recipes.roll(named).isEmpty());
        assertFalse(Recipes.roll(new ItemStack(Items.PAPER)).isEmpty());
    }

    @Test
    void invalidCostsAndIllegalStackSizesDoNotInstallRecipes() {
        IItemStack diamond = item(Items.DIAMOND), coal = item(Items.COAL);
        assertThrows(
                IllegalArgumentException.class, () -> CTTeslaCoil.addRecipe(diamond, coal, 0, 10));
        assertThrows(
                IllegalArgumentException.class, () -> CTTeslaCoil.addRecipe(diamond, coal, 10, -1));
        assertThrows(IllegalArgumentException.class, () -> CTRollingMill.addRecipe(null, coal));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        CTRollingMill.addRecipe(
                                diamond,
                                CraftTweakerMC.getIItemStack(new ItemStack(Items.COAL, 2))));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        CTRollingMill.addRecipe(
                                CraftTweakerMC.getIItemStack(new ItemStack(Items.DIAMOND, 65)),
                                coal));
        assertNull(Recipes.charge(new ItemStack(Items.COAL)));
        assertTrue(Recipes.roll(new ItemStack(Items.COAL)).isEmpty());
    }
}
