package com.cogwork.additions;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.registry.*;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.ModelBlockDefinition;
import net.minecraft.client.renderer.block.statemap.DefaultStateMapper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.JsonContext;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.*;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

class RegistryTest {
    // FFD's sound initializer needs the live Forge class transformer. Only
    // exercise registry lookup for its four inputs; do not run that initializer.
    static Item input(String path) {
        Item i = new Item().setRegistryName("farmers_future_delight", path);
        ForgeRegistries.ITEMS.register(i);
        return i;
    }

    static Item copper, bamboo;
    private static boolean registered;

    // One foreign item with many variants catches accidental item-only matches.
    private static Item material;
    private static final List<String> ORES =
            Arrays.asList(
                    "blockElectrum",
                    "ingotElectrum",
                    "nuggetElectrum",
                    "plateElectrum",
                    "wireElectrum",
                    "rodElectrum",
                    "stickElectrum",
                    "blockGold",
                    "ingotGold",
                    "nuggetGold",
                    "plateGold",
                    "rodGold",
                    "stickGold",
                    "wireGold",
                    "stickIron",
                    "stickCopper",
                    "rodLargeConnector",
                    "ingotAndesiteAlloy",
                    "blockIndustrialIron",
                    "torchRedstone",
                    "ingotSilver",
                    "ingotSteel",
                    "rodSteel",
                    "paper",
                    "sugarcane",
                    "cropBamboo",
                    "gemDiamond",
                    "stickWood",
                    "seedWheat",
                    "cropWheat",
                    "egg",
                    "dustSugar",
                    "foodDough");

    static ItemStack other(String ore) {
        int meta = ORES.indexOf(ore);
        assertTrue(meta >= 0, ore);
        return new ItemStack(material, 1, meta);
    }

    @BeforeAll
    static synchronized void register() {
        if (registered) return; // Also used by the headless JEI and shaft tests.
        LogicTest.init();
        Additions.log = org.apache.logging.log4j.LogManager.getLogger("RegistryTest");
        AllBlocks.init();
        // No FML discovery in JUnit. The bridge now asks Loader about Baubles during item init.
        net.minecraftforge.fml.common.Loader loader =
                net.minecraftforge.fml.common.Loader.instance();
        try {
            java.lang.reflect.Field mods = loader.getClass().getDeclaredField("namedMods");
            mods.setAccessible(true);
            Object previous = mods.get(loader);
            if (previous == null) mods.set(loader, java.util.Collections.emptyMap());
            try {
                AllItems.init();
            } finally {
                mods.set(loader, previous);
            }
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
        BlockFamily.onRegisterBlocks(
                new RegistryEvent.Register<Block>(
                        new ResourceLocation("minecraft:blocks"), ForgeRegistries.BLOCKS));
        RegistryEvent.Register<Item> items =
                new RegistryEvent.Register<>(
                        new ResourceLocation("minecraft:items"), ForgeRegistries.ITEMS);
        BlockFamily.onRegisterItems(items);
        // Register only the inputs we use: the bridge's full handler also reads
        // the running launcher's optional crushed-ore configuration.
        for (Item i :
                new Item[] {
                    AllItems.ANDESITE_ALLOY,
                    AllItems.ELECTRON_TUBE,
                    AllItems.BRASS_SHEET,
                    AllItems.IRON_SHEET,
                    AllItems.COPPER_SHEET,
                    AllItems.GOLDEN_SHEET,
                    AllItems.ZINC_INGOT,
                    AllItems.BRASS_INGOT,
                    AllItems.DOUGH,
                    AllItems.CINDER_FLOUR
                }) ForgeRegistries.ITEMS.register(i);
        OreDictionary.registerOre("plateIron", AllItems.IRON_SHEET);
        OreDictionary.registerOre("plateCopper", AllItems.COPPER_SHEET);
        OreDictionary.registerOre("plateBrass", AllItems.BRASS_SHEET);
        OreDictionary.registerOre("plateGold", AllItems.GOLDEN_SHEET);
        OreDictionary.registerOre("ingotZinc", AllItems.ZINC_INGOT);
        OreDictionary.registerOre("ingotBrass", AllItems.BRASS_INGOT);
        input("dried_kelp");
        input("honeycomb");
        copper = input("copper_ingot");
        bamboo = input("bamboo");
        OreDictionary.registerOre("ingotCopper", copper);
        com.cogwork.cogworkbridge.content.fluids.ProcessingFluids.register();
        com.cogwork.cogworkbridge.content.fluids.MilkFluid.register();
        Additions.blocks(
                new RegistryEvent.Register<Block>(
                        new ResourceLocation("minecraft:blocks"), ForgeRegistries.BLOCKS));
        Additions.items(
                new RegistryEvent.Register<Item>(
                        new ResourceLocation("minecraft:items"), ForgeRegistries.ITEMS));
        material = new Item().setHasSubtypes(true).setRegistryName("testmod", "material");
        ForgeRegistries.ITEMS.register(material);
        for (String ore : ORES) OreDictionary.registerOre(ore, other(ore));
        CraftingHelper.init();
        Recipes.processing();
        registered = true;
    }

    @Test
    void mechanicalAssemblyAndBasinRegistration() {
        assertEquals(
                7,
                UpstreamProcessingRecipes.mechanicalCrafting().stream()
                        .filter(r -> r.id().startsWith(Additions.ID + ":"))
                        .count());
        assertEquals(
                3,
                UpstreamProcessingRecipes.compacting().stream()
                        .filter(r -> r.id().startsWith(Additions.ID + ":"))
                        .count());
        assertTrue(
                UpstreamProcessingRecipes.mixing().stream()
                        .anyMatch(
                                r ->
                                        r.id().endsWith("/bioethanol")
                                                && r.fluidOutput().amount == 125));
        assertTrue(
                UpstreamProcessingRecipes.mixing().stream()
                        .anyMatch(
                                r -> r.id().endsWith("/biomass_from_honeycomb") && r.heat() == 1));
    }

    @Test
    void productionPaths() {
        assertTrue(
                ItemStack.areItemsEqual(
                        Additions.stack("copper_rod"), Recipes.roll(new ItemStack(copper))));
        assertEquals(2, Recipes.roll(new ItemStack(AllItems.COPPER_SHEET)).getCount());
        assertTrue(
                ItemStack.areItemsEqual(
                        Additions.stack("straw"), Recipes.roll(new ItemStack(bamboo))));
        assertSame(
                Additions.ITEMS.get("zinc_sheet"),
                UpstreamProcessingRecipes.find("pressing", new ItemStack(AllItems.ZINC_INGOT))
                        .outputs()
                        .get(0)
                        .stack()
                        .getItem());
        assertEquals(
                36000, Recipes.charge(new ItemStack(net.minecraft.init.Items.GOLD_INGOT)).cost);
        assertTrue(
                UpstreamProcessingRecipes.all("filling").stream()
                        .anyMatch(
                                r ->
                                        r.matches(Additions.stack("cake_base_baked"))
                                                && r.fluid().amount == 500));
    }

    @Test
    void namesAndModels() {
        assertEquals(23, Additions.BLOCKS.size());
        assertEquals(52, Additions.ITEMS.size());
        Additions.ITEMS.forEach(
                (k, i) -> {
                    assertEquals(Additions.id(k), i.getRegistryName());
                    assertTrue(
                            Files.exists(AssetsTest.root.resolve("models/item/" + k + ".json")), k);
                });
    }

    @Test
    void everyBlockStateHasItsVariant() throws Exception {
        for (Kind k : Kind.values()) {
            Block b = Additions.BLOCKS.get(k.key());
            try (Reader in =
                    Files.newBufferedReader(
                            AssetsTest.root.resolve("blockstates/" + k.key() + ".json"))) {
                ModelBlockDefinition d =
                        ModelBlockDefinition.parseFromReader(in, Additions.id(k.key()));
                new DefaultStateMapper()
                        .putStateModelLocations(b)
                        .forEach(
                                (s, loc) ->
                                        assertTrue(d.hasVariant(loc.getVariant()), loc.toString()));
            }
        }
    }

    @Test
    void eachRegisteredItemHasALocalizedName() throws Exception {
        java.util.Map<String, String> en = ResourcesTest.lang("en_us");
        for (Item item : Additions.ITEMS.values()) {
            String key = item.getTranslationKey(new ItemStack(item)) + ".name";
            assertTrue(en.containsKey(key), key);
        }
    }

    @Test
    void eachRegisteredItemHasInstructions() throws Exception {
        java.util.Map<String, String> en = ResourcesTest.lang("en_us");
        for (String id : Additions.ITEMS.keySet()) {
            String key = Additions.ID + ".tip." + (id.endsWith("_spool") ? "wire" : id);
            assertTrue(en.containsKey(key), key);
        }
    }

    @Test
    void orientationFitsMetadata() {
        for (Block b : Additions.BLOCKS.values())
            for (IBlockState s : b.getBlockState().getValidStates()) {
                int meta = b.getMetaFromState(s);
                assertTrue(meta >= 0 && meta <= 15);
                assertEquals(meta, b.getMetaFromState(b.getStateFromMeta(meta)));
            }
    }

    static IRecipe readRecipe(Path file) throws Exception {
        try (Reader reader = Files.newBufferedReader(file)) {
            return CraftingHelper.getRecipe(
                    new com.google.gson.JsonParser().parse(reader).getAsJsonObject(),
                    new JsonContext(Additions.ID));
        }
    }

    @Test
    void forgeCraftingRecipes() throws Exception {
        int count = 0;
        try (java.nio.file.DirectoryStream<Path> files =
                Files.newDirectoryStream(AssetsTest.root.resolve("recipes"), "*.json")) {
            for (Path file : files) {
                IRecipe recipe = readRecipe(file);
                assertFalse(recipe.getRecipeOutput().isEmpty(), file.toString());
                for (Ingredient i : recipe.getIngredients()) {
                    if (i != Ingredient.EMPTY)
                        assertNotEquals(0, i.getMatchingStacks().length, file.toString());
                }
                count++;
            }
        }
        assertEquals(26, count);
    }

    @Test
    void capacitorDoesNotMultiplyCharge() {
        ItemStack one = Additions.stack("capacitor");
        Materials.Capacitor.Cell p = new Materials.Capacitor.Cell(one);
        one.setCount(4);
        assertEquals(0, p.receiveEnergy(1000, false));
        one.setCount(1);
        assertEquals(500, p.receiveEnergy(5000, false));
        assertEquals(1, one.getMaxStackSize());
        ItemStack restored = new ItemStack(one.serializeNBT());
        assertEquals(500, Materials.Capacitor.energy(restored));
        assertEquals(500, p.extractEnergy(5000, false));
        assertEquals(16, one.getMaxStackSize());
        assertFalse(one.hasTagCompound());
    }

    @Test
    void fillingConsumesOnlyTheRequestedFluid() {
        java.util.List<UpstreamProcessingRecipes.Recipe> fill =
                UpstreamProcessingRecipes.all("filling");
        assertEquals(
                3,
                fill.stream().filter(r -> r.matches(Additions.stack("cake_base_baked"))).count());
        assertTrue(
                fill.stream()
                        .anyMatch(
                                r ->
                                        r.matches(Additions.stack("cake_base_baked"))
                                                && r.fluid().amount == 1000
                                                && r.fluid().getFluid().getName().equals("milk")));
    }

    @Test
    void facingAndShaftPorts() {
        for (Kind k :
                new Kind[] {
                    Kind.ALTERNATOR,
                    Kind.ELECTRIC_MOTOR,
                    Kind.ROTOR,
                    Kind.ROLLING_MILL,
                    Kind.MOTOR_TERMINAL,
                    Kind.GENERATOR_TERMINAL
                }) {
            Device b = (Device) Additions.BLOCKS.get(k.key());
            for (net.minecraft.util.EnumFacing face : net.minecraft.util.EnumFacing.VALUES) {
                IBlockState s = b.getDefaultState().withProperty(Device.FACE, face);
                for (net.minecraft.util.EnumFacing side : net.minecraft.util.EnumFacing.VALUES)
                    assertEquals(
                            k == Kind.ELECTRIC_MOTOR
                                    ? face == side
                                    : face.getAxis() == side.getAxis(),
                            b.canConnectShaftTowards(null, null, s, side));
            }
        }
    }

    @Test
    void rollingMillResumesWithItsInventoryAndProgress() {
        DriveTile mill = new DriveTile(Kind.ROLLING_MILL);
        ItemStack sheet = new ItemStack(AllItems.COPPER_SHEET, 2);
        assertTrue(mill.mill.insertItem(0, sheet, false).isEmpty());
        assertTrue(mill.mill.extractItem(0, 2, false).isEmpty());
        for (int i = 0; i < 119; i++) mill.rollAt(16);
        DriveTile restored = new DriveTile();
        restored.readFromNBT(mill.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        assertEquals(Kind.ROLLING_MILL, restored.kind);
        restored.rollAt(0);
        assertTrue(restored.mill.getStackInSlot(1).isEmpty());
        restored.rollAt(-16);
        assertEquals(1, restored.mill.getStackInSlot(0).getCount());
        ItemStack result = restored.mill.extractItem(1, 64, false);
        assertEquals(2, result.getCount());
        assertSame(Additions.ITEMS.get("copper_wire"), result.getItem());
        restored.mill.setStackInSlot(1, new ItemStack(Additions.ITEMS.get("copper_wire"), 63));
        for (int i = 0; i < 130; i++) restored.rollAt(256);
        assertEquals(1, restored.mill.getStackInSlot(0).getCount());
        assertEquals(63, restored.mill.getStackInSlot(1).getCount());
    }

    @Test
    void coilChargesExactlyOnceAcrossSaveAndReload() {
        Coil coil = new Coil();
        coil.power.load(40000);
        assertTrue(
                coil.slot
                        .insertItem(0, new ItemStack(net.minecraft.init.Items.GOLD_INGOT), false)
                        .isEmpty());
        for (int i = 0; i < 45; i++)
            coil.charge(
                    net.minecraft.util.math.BlockPos.ORIGIN, net.minecraft.util.EnumFacing.DOWN);
        assertEquals(40000 - 45 * 360, coil.power.getEnergyStored());
        assertTrue(coil.slot.extractItem(0, 1, true).isEmpty());
        Coil resumed = new Coil();
        resumed.readFromNBT(coil.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        for (int i = 45; i < 100; i++)
            resumed.charge(
                    net.minecraft.util.math.BlockPos.ORIGIN, net.minecraft.util.EnumFacing.DOWN);
        assertEquals(4000, resumed.power.getEnergyStored());
        assertSame(
                Additions.ITEMS.get("electrum_ingot"),
                resumed.slot.extractItem(0, 1, false).getItem());
        assertTrue(resumed.slot.getStackInSlot(0).isEmpty());
    }

    @Test
    void handFeedingMillDoesNotAliasPlayerStack() {
        DriveTile mill = new DriveTile(Kind.ROLLING_MILL);
        ItemStack input = new ItemStack(AllItems.COPPER_SHEET, 58);
        assertTrue(mill.feedMill(input, false));
        assertTrue(input.isEmpty());
        assertEquals(58, mill.mill.getStackInSlot(0).getCount());
        ItemStack more = new ItemStack(AllItems.COPPER_SHEET, 10);
        assertTrue(mill.feedMill(more, false));
        assertEquals(4, more.getCount());
        assertEquals(64, mill.mill.getStackInSlot(0).getCount());
        assertFalse(mill.feedMill(more, false));
        assertEquals(4, more.getCount());
        DriveTile creative = new DriveTile(Kind.ROLLING_MILL);
        assertTrue(creative.feedMill(more, true));
        assertEquals(4, more.getCount());
        assertNotSame(more, creative.mill.getStackInSlot(0));
    }
}
