package com.cogwork.additions;

import static com.cogwork.additions.Additions.*;

import com.cogwork.cogworkbridge.content.processing.RecipeControl;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.*;

import net.minecraft.init.*;
import net.minecraft.item.*;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fml.common.registry.*;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.OreIngredient;

import java.util.*;

/** Identifiers: # = Forge ore dictionary, + = addition, @ = Cogwork Bridge. */
final class Recipes {
    static final MachineRecipes rolling = new MachineRecipes();
    static final MachineRecipes charges = new MachineRecipes();

    static MachineRecipes.Recipe charge(ItemStack in) {
        return charges.find(in);
    }

    static ItemStack roll(ItemStack input) {
        MachineRecipes.Recipe recipe = rolling.find(input);
        return recipe == null ? ItemStack.EMPTY : recipe.output.copy();
    }

    private static String rl(String id) {
        return Additions.id(id).toString();
    }

    static ItemStack get(String spec) {
        if (spec.startsWith("+")) return stack(spec.substring(1));
        if (spec.startsWith("@")) spec = "create:" + spec.substring(1);
        else if (!spec.contains(":")) spec = "minecraft:" + spec;
        return UpstreamProcessingRecipes.resolve(spec);
    }

    private static ItemStack count(String spec, int count) {
        ItemStack s = get(spec);
        if (!s.isEmpty()) s.setCount(count);
        return s;
    }

    private static void addExample(List<ItemStack> examples, ItemStack stack) {
        if (stack.isEmpty()) return;
        for (ItemStack other : examples)
            if (ItemStack.areItemsEqual(other, stack)
                    && ItemStack.areItemStackTagsEqual(other, stack)) return;
        examples.add(RecipeControl.oneUnit(stack));
    }

    // The bridge displays examples but must still match ore entries added after FML init.
    private static List<ItemStack> options(String key) {
        List<ItemStack> examples = new ArrayList<>();
        List<ItemStack> fixed = new ArrayList<>();
        List<String> ores = new ArrayList<>();
        for (String name : key.split("\\|")) {
            if (name.startsWith("#")) {
                String ore = name.substring(1);
                ores.add(ore);
                for (ItemStack s : OreDictionary.getOres(ore, false)) addExample(examples, s);
                continue;
            }
            boolean wildcard = name.startsWith("*");
            ItemStack s = get(wildcard ? name.substring(1) : name);
            if (!s.isEmpty()) {
                if (wildcard) s.setItemDamage(OreDictionary.WILDCARD_VALUE);
                fixed.add(s);
                addExample(examples, s);
            }
        }
        if (ores.isEmpty()) return fixed;
        return new RecipeControl.Choices(
                examples,
                input -> {
                    if (RecipeControl.matches(fixed, input)) return true;
                    for (String ore : ores)
                        if (RecipeControl.matches(OreDictionary.getOres(ore, false), input))
                            return true;
                    return false;
                });
    }

    private static Ingredient anyOf(Ingredient... inputs) {
        // An item can be registered as both rodX and stickX. Give JEI one copy per variant.
        return new CompoundIngredient(Arrays.asList(inputs)) {
            @Override
            public ItemStack[] getMatchingStacks() {
                List<ItemStack> examples = new ArrayList<>();
                for (Ingredient child : getChildren())
                    for (ItemStack stack : child.getMatchingStacks()) addExample(examples, stack);
                return examples.toArray(new ItemStack[0]);
            }
        };
    }

    private static void charge(String in, String out, int cost, int rate) {
        ItemStack a = get(in), b = get(out);
        if (!a.isEmpty() && !b.isEmpty()) charges.add(Ingredient.fromStacks(a), b, cost, rate);
    }

    private static void mech(String result, boolean mirror, String rows, String... keys) {
        String[] pattern = rows.split("/", -1);
        Map<Character, List<ItemStack>> map = new HashMap<>();
        map.put(' ', Collections.emptyList());
        for (String k : keys) {
            List<ItemStack> opts = options(k.substring(1));
            if (opts.isEmpty()) {
                log.warn("Skipping mechanical recipe {}: missing {}", result, k.substring(1));
                return;
            }
            map.put(k.charAt(0), opts);
        }
        List<List<ItemStack>> grid = new ArrayList<>();
        for (String row : pattern)
            for (char ch : row.toCharArray()) grid.add(Objects.requireNonNull(map.get(ch), result));
        UpstreamProcessingRecipes.add(
                new MechanicalRecipe(
                        rl("mechanical_crafting/" + result),
                        pattern[0].length(),
                        pattern.length,
                        grid,
                        stack(result),
                        mirror));
    }

    private static FluidStack fluid(String name, int mb) {
        return FluidRegistry.getFluidStack(name, mb);
    }

    private static void process(
            String type, String in, String result, int time, FluidStack liquid) {
        List<ItemStack> input = options(in);
        ItemStack out = get(result);
        if (input.isEmpty() || out.isEmpty() || (type.equals("filling") && liquid == null)) {
            log.warn("Skipped {} -> {} (missing ingredient)", in, result);
            return;
        }
        UpstreamProcessingRecipes.add(
                new Recipe(
                        type,
                        input,
                        Collections.emptyList(),
                        Collections.singletonList(new Output(out, 1f)),
                        time,
                        false,
                        liquid,
                        rl(type + "/" + out.getItem().getRegistryName().getPath()),
                        null));
    }

    private static void basin(
            String key,
            boolean compact,
            int heat,
            ItemStack out,
            FluidStack liquidOut,
            FluidStack liquidIn,
            String... input) {
        List<List<ItemStack>> items = new ArrayList<>();
        for (String spec : input) {
            List<ItemStack> opts = options(spec);
            if (opts.isEmpty()) return;
            items.add(opts);
        }
        if (out.isEmpty() && liquidOut == null) return;
        String type = compact ? "compacting" : "mixing";
        UpstreamProcessingRecipes.add(
                type,
                new MixingRecipe(
                        rl(type + "/" + key),
                        items,
                        liquidIn == null
                                ? Collections.emptyList()
                                : Collections.singletonList(liquidIn),
                        out,
                        liquidOut,
                        heat));
    }

    private static void biomass(String source, String spec, int n) {
        String[] inputs = new String[n];
        Arrays.fill(inputs, spec);
        basin(
                "biomass_from_" + source,
                false,
                1,
                stack("biomass"),
                null,
                fluid("seed_oil", 100),
                inputs);
    }

    static void machines() {
        rolling.clear();
        charges.clear();
        for (String metal : new String[] {"copper", "iron", "gold", "electrum", "brass"}) {
            String m = Character.toUpperCase(metal.charAt(0)) + metal.substring(1);
            rolling.add(new OreIngredient("ingot" + m), count("+" + metal + "_rod", 2), 0, 0);
            if (!metal.equals("brass"))
                rolling.add(new OreIngredient("plate" + m), count("+" + metal + "_wire", 2), 0, 0);
        }
        for (String key :
                new String[] {
                    "ingotAluminum", "ingotSteel", "plateLead", "plateSteel", "plateAluminum"
                }) {
            if (OreDictionary.getOres(key, false).isEmpty()) continue;
            String metal = key.substring(5);
            String outputs =
                    key.startsWith("ingot") ? "#stick" + metal + "|#rod" + metal : "#wire" + metal;
            for (ItemStack variant : options(outputs)) {
                if (variant.getItemDamage() == OreDictionary.WILDCARD_VALUE
                        || variant.getMaxStackSize() < 2) continue;
                ItemStack out = variant.copy();
                out.setCount(2);
                rolling.add(new OreIngredient(key), out, 0, 0);
                break;
            }
        }
        rolling.add(
                anyOf(
                        new OreIngredient("paper"),
                        new OreIngredient("sugarcane"),
                        new OreIngredient("bamboo"),
                        new OreIngredient("cropBamboo"),
                        Ingredient.fromStacks(get("farmers_future_delight:bamboo"))),
                stack("straw"),
                0,
                0);
        charges.add(new OreIngredient("blockGold"), stack("electrum_block"), 324000, 360);
        charges.add(new OreIngredient("ingotGold"), stack("electrum_ingot"), 36000, 360);
        charges.add(new OreIngredient("nuggetGold"), stack("electrum_nugget"), 4000, 360);
        charges.add(
                anyOf(new OreIngredient("rodGold"), new OreIngredient("stickGold")),
                stack("electrum_rod"),
                18000,
                360);
        charges.add(new OreIngredient("plateGold"), stack("electrum_sheet"), 36000, 360);
        charges.add(new OreIngredient("wireGold"), stack("electrum_wire"), 18000, 360);
        for (String domain : new String[] {"farmers_future_delight", "minecraft"}) {
            net.minecraft.enchantment.Enchantment channeling =
                    ForgeRegistries.ENCHANTMENTS.getValue(
                            new ResourceLocation(domain, "channeling"));
            if (channeling != null) {
                charges.add(
                        Ingredient.fromItems(Items.BOOK),
                        ItemEnchantedBook.getEnchantedItemStack(
                                new net.minecraft.enchantment.EnchantmentData(channeling, 1)),
                        1000000,
                        360);
                break;
            }
        }
        for (String base :
                new String[] {
                    "@copper_shingles",
                    "@copper_shingle_slab",
                    "@copper_shingle_stairs",
                    "@copper_tiles",
                    "@copper_tile_slab",
                    "@copper_tile_stairs",
                    "copper",
                    "cut_copper",
                    "cut_copper_slab",
                    "cut_copper_stairs",
                    "copper_door",
                    "copper_trapdoor",
                    "copper_grate",
                    "copper_bulb",
                    "chiseled_copper"
                }) {
            String prefix = base.startsWith("@") ? "@" : "",
                    suffix = base.substring(prefix.length());
            String out = base.equals("copper") ? "copper_block" : base;
            for (String stage : new String[] {"exposed_", "weathered_", "oxidized_"}) {
                String in = prefix + stage + suffix;
                charge(in, out, 4000, 200);
                out = in;
            }
        }
        rolling.finishRegistration();
        charges.finishRegistration();
    }

    static void processing() {
        machines();
        mech(
                "alternator",
                true,
                "  A  / ISI /ISRSI/ ISI /  A  ",
                "A#ingotAndesiteAlloy|@andesite_alloy",
                "I#plateIron",
                "R#rodIron|#stickIron",
                "S+copper_spool");
        mech(
                "electric_motor",
                true,
                "  A  / BSB /BSRSB/ BCB ",
                "A#ingotAndesiteAlloy|@andesite_alloy",
                "B#plateBrass",
                "R#rodIron|#stickIron",
                "S+copper_spool",
                "C+capacitor");
        mech(
                "electric_pump",
                true,
                " K /SPS/ K / C ",
                "K#foodDriedKelp|farmers_future_delight:dried_kelp|@dried_kelp",
                "P@mechanical_pump",
                "S+copper_spool",
                "C+capacitor");
        mech(
                "generator_terminal",
                true,
                "ISI/HKH/ISI",
                "H@shaft",
                "I#plateIron",
                "K@andesite_casing",
                "S+copper_spool");
        mech(
                "motor_terminal",
                true,
                "BCB/HKH/BCB",
                "H@shaft",
                "C+capacitor",
                "K@brass_casing",
                "B#plateBrass");
        mech(
                "rotor",
                false,
                " SSS /SSISS/SIHIS/SSISS/ SSS ",
                "H@shaft",
                "I#blockIndustrialIron|@industrial_iron_block",
                "S+copper_spool");
        mech(
                "tesla_coil",
                true,
                "SSS/ A /CBC/PEP",
                "A#ingotAndesiteAlloy|@andesite_alloy",
                "B@brass_casing",
                "C+capacitor",
                "E@electron_tube",
                "P#plateBrass",
                "S+copper_spool");
        process("pressing", "#ingotZinc", "+zinc_sheet", 0, null);
        process("pressing", "#ingotElectrum", "+electrum_sheet", 0, null);
        process("crushing", "#gemDiamond", "+diamond_grit", 300, null);
        process("filling", "bucket", "+seed_oil_bucket", 0, fluid("seed_oil", 1000));
        process("filling", "bucket", "+bioethanol_bucket", 0, fluid("bioethanol", 1000));
        process("filling", "+cake_base_baked", "cake", 0, fluid("milk", 1000));
        process("filling", "+cake_base_baked", "+chocolate_cake", 0, fluid("chocolate", 500));
        process("filling", "+cake_base_baked", "+honey_cake", 0, fluid("honey", 500));
        basin(
                "seed_oil",
                true,
                0,
                ItemStack.EMPTY,
                fluid("seed_oil", 100),
                null,
                "#listAllseed|#seedWheat|#seedPumpkin|#seedMelon|#seedBeetroot"
                        + "|wheat_seeds|pumpkin_seeds|melon_seeds|beetroot_seeds");
        basin(
                "biomass_pellet",
                true,
                0,
                stack("biomass_pellet"),
                fluid("water", 50),
                null,
                "+biomass");
        basin(
                "cake_base",
                true,
                0,
                stack("cake_base"),
                null,
                null,
                "#egg",
                "#dustSugar|sugar",
                "#dustSugar|sugar",
                "#foodDough|@dough");
        basin(
                "bioethanol",
                false,
                0,
                ItemStack.EMPTY,
                fluid("bioethanol", 125),
                null,
                "#dustSugar|sugar",
                "@cinder_flour",
                "+biomass",
                "+biomass");
        basin(
                "electrum",
                false,
                1,
                count("+electrum_ingot", 2),
                null,
                null,
                "#ingotGold",
                "#ingotSilver");
        basin(
                "netherrack",
                false,
                0,
                get("netherrack"),
                null,
                fluid("lava", 25),
                "#cobblestone",
                "@cinder_flour");
        biomass(
                "crops",
                "#listAllcrop|#cropWheat|#cropPotato|#cropCarrot|#cropBeetroot"
                        + "|#cropPumpkin|#cropMelon|beetroot|pumpkin|melon",
                2);
        biomass(
                "flowers",
                "#cogworkBridgeSmallFlower|#flower|*red_flower|yellow_flower|*double_plant",
                2);
        biomass("honeycomb", "#honeycomb|farmers_future_delight:honeycomb", 1);
        biomass("leaves", "#treeLeaves", 3);
        biomass(
                "plant_foods",
                "#listAllfruit|#listAllveggie|#cropApple|#cropMelon|#cropPotato|#cropCarrot"
                        + "|#cropBeetroot|apple|melon|beetroot",
                2);
        biomass(
                "plants",
                "#vine|#sugarcane|#blockCactus|#cropMushroom"
                        + "|*tallgrass|waterlily|brown_mushroom|red_mushroom",
                3);
        biomass("saplings", "#treeSapling", 3);
        biomass("sticks", "#stickWood", 8);
        GameRegistry.addSmelting(ITEMS.get("cake_base"), stack("cake_base_baked"), .35f);
    }
}
