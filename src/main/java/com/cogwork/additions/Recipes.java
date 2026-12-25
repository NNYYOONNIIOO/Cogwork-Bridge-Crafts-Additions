package com.cogwork.additions;

import static com.cogwork.additions.Additions.*;

import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes;
import com.cogwork.cogworkbridge.content.processing.UpstreamProcessingRecipes.*;

import net.minecraft.init.*;
import net.minecraft.item.*;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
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

    static List<ItemStack> options(String key) {
        List<ItemStack> choices = new ArrayList<>();
        if (key == null) return choices;
        for (String name : key.split("\\|")) {
            if (name.startsWith("#")) {
                choices.addAll(OreDictionary.getOres(name.substring(1), false));
                continue;
            }
            ItemStack s = get(name.replace("*", ""));
            if (!s.isEmpty()) {
                if (name.startsWith("*")) s.setItemDamage(OreDictionary.WILDCARD_VALUE);
                choices.add(s);
            }
        }
        return choices;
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
            List<ItemStack> outputs =
                    options((key.startsWith("ingot") ? "#stick" : "#wire") + key.substring(5));
            if (!outputs.isEmpty() && !options("#" + key).isEmpty()) {
                ItemStack out = outputs.get(0).copy();
                out.setCount(2);
                rolling.add(new OreIngredient(key), out, 0, 0);
            }
        }
        rolling.add(
                Ingredient.fromStacks(
                        options("paper|reeds|farmers_future_delight:bamboo")
                                .toArray(new ItemStack[0])),
                stack("straw"),
                0,
                0);
        charge("gold_block", "+electrum_block", 324000, 360);
        charge("gold_ingot", "+electrum_ingot", 36000, 360);
        charge("gold_nugget", "+electrum_nugget", 4000, 360);
        charge("+gold_rod", "+electrum_rod", 18000, 360);
        charge("@golden_sheet", "+electrum_sheet", 36000, 360);
        charge("+gold_wire", "+electrum_wire", 18000, 360);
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
                "A@andesite_alloy",
                "I#plateIron",
                "R#rodIron",
                "S+copper_spool");
        mech(
                "electric_motor",
                true,
                "  A  / BSB /BSRSB/ BCB ",
                "A@andesite_alloy",
                "B#plateBrass",
                "R#rodIron",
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
                "I@industrial_iron_block",
                "S+copper_spool");
        mech(
                "tesla_coil",
                true,
                "SSS/ A /CBC/PEP",
                "A@andesite_alloy",
                "B@brass_casing",
                "C+capacitor",
                "E@electron_tube",
                "P#plateBrass",
                "S+copper_spool");
        process("pressing", "#ingotZinc", "+zinc_sheet", 0, null);
        process("pressing", "#ingotElectrum", "+electrum_sheet", 0, null);
        process("crushing", "diamond", "+diamond_grit", 300, null);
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
                "#listAllseed|wheat_seeds|pumpkin_seeds|melon_seeds|beetroot_seeds");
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
                "egg|#egg",
                "sugar",
                "sugar",
                "@dough");
        basin(
                "bioethanol",
                false,
                0,
                ItemStack.EMPTY,
                fluid("bioethanol", 125),
                null,
                "sugar",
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
        biomass("crops", "#listAllcrop|wheat|beetroot|potato|carrot|pumpkin|melon", 2);
        biomass("flowers", "*red_flower|yellow_flower|*double_plant", 2);
        biomass("honeycomb", "#honeycomb|farmers_future_delight:honeycomb", 1);
        biomass("leaves", "#treeLeaves|*leaves|*leaves2", 3);
        biomass(
                "plant_foods",
                "apple|melon|potato|carrot|beetroot|#listAllfruit|#listAllveggie",
                2);
        biomass("plants", "*tallgrass|vine|reeds|waterlily|cactus|brown_mushroom|red_mushroom", 3);
        biomass("saplings", "#treeSapling|*sapling", 3);
        biomass("sticks", "stick", 8);
        GameRegistry.addSmelting(ITEMS.get("cake_base"), stack("cake_base_baked"), .35f);
    }
}
