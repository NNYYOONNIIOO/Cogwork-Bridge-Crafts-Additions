package com.cogwork.additions;

import net.minecraftforge.common.config.Configuration;

import java.io.File;

final class Settings {
    static int fullRate = 480,
            stress = 16384,
            minMotor = 8,
            millTicks = 120,
            rotorStress = 16384,
            maxRotors = 16;
    static int pumpRate = 120,
            bankSize = 2000000,
            bankRate = 5000,
            coilRate = 5000,
            coilRecipeRate = 2000;
    static int capacitor = 5000, capRate = 500, gritUses = 1024, wireDamage = 2, amuletRate = 2;
    static double efficiency = .75, terminalEfficiency = .9, terminalCost = .9;
    static boolean sounds = true, amuletShock = true, passivePorts = true;
    static int motorSize = 5000,
            motorIn = 5000,
            generatorSize = 5000,
            generatorOut = 5000,
            pumpSize = 5000,
            pumpIn = 5000;
    static int motorTerminalSize = 40000,
            motorTerminalIn = 20000,
            generatorTerminalSize = 40000,
            generatorTerminalOut = 20000;
    static int millStress = 8, connectorSize = 80000, lightCost = 1, interfaceRate = 5000;
    static int coilSize = 40000,
            coilIn = 10000,
            zapCost = 1000,
            zapRange = 3,
            zapMob = 3,
            zapPlayer = 2,
            zapDelay = 20;
    static int tankSize = 1000;

    private static int energy(Configuration c, String name, int value) {
        return c.getInt(name, "storage", value, 1, 100000000, "FE or FE/t");
    }

    static void load(File file) {
        Configuration c = new Configuration(file);
        c.load();
        fullRate = c.getInt("fe_at_max_rpm", "conversion", 480, 1, 100000, "FE/t at 256 RPM");
        stress = c.getInt("max_stress", "conversion", 16384, 1, 1048576, "SU at 256 RPM");
        minMotor = c.getInt("motor_min_consumption", "conversion", 8, 1, 5000, "");
        efficiency = c.get("conversion", "generator_efficiency", .75, "", 0.01, 1.0).getDouble();
        rotorStress = c.getInt("rotor_stress", "conversion", 16384, 1, 1048576, "");
        maxRotors = c.getInt("rotor_assembly_max_rotors", "conversion", 16, 1, 64, "");
        terminalEfficiency =
                c.get("conversion", "generator_terminal_efficiency", .9, "", .01, 1.).getDouble();
        terminalCost =
                c.get("conversion", "motor_terminal_consumption_ratio", .9, "", .01, 100.)
                        .getDouble();
        pumpRate = c.getInt("pump_fe_at_max_rpm", "machines", 120, 1, 5000, "");
        millTicks = c.getInt("rolling_mill_processing_duration", "machines", 120, 1, 1000000, "");
        bankSize = c.getInt("accumulator_capacity", "machines", 2000000, 1, 47000000, "");
        bankRate = c.getInt("accumulator_max_io", "machines", 5000, 1, 1000000, "");
        coilRate = c.getInt("tesla_coil_charge_rate", "machines", 5000, 1, 40000, "");
        coilRecipeRate = c.getInt("tesla_coil_recipe_charge_rate", "machines", 2000, 1, 40000, "");
        capacitor = c.getInt("capacitor_capacity", "items", 5000, 1, 100000000, "");
        capRate = c.getInt("capacitor_charge_rate", "items", 500, 1, 1000000, "");
        gritUses = c.getInt("diamond_grit_sandpaper_uses", "items", 1024, 3, 32000, "");
        wireDamage = c.getInt("barbed_wire_damage", "items", 2, 0, 100, "");
        amuletRate = c.getInt("electrum_amulet_charge_rate", "items", 2, 0, 100000, "");
        sounds = c.getBoolean("audio_enabled", "general", true, "");
        amuletShock = c.getBoolean("amulet_effect_enabled", "items", true, "");
        passivePorts =
                c.getBoolean(
                        "connector_allow_passive_io",
                        "wires",
                        true,
                        "Expose FE to the attached block as well as actively transferring it.");
        motorSize = energy(c, "motor_capacity", 5000);
        motorIn = energy(c, "motor_max_input", 5000);
        generatorSize = energy(c, "generator_capacity", 5000);
        generatorOut = energy(c, "generator_max_output", 5000);
        motorTerminalSize = energy(c, "motor_terminal_capacity", 40000);
        motorTerminalIn = energy(c, "motor_terminal_max_input", 20000);
        generatorTerminalSize = energy(c, "generator_terminal_capacity", 40000);
        generatorTerminalOut = energy(c, "generator_terminal_max_output", 20000);
        pumpSize = energy(c, "pump_capacity", 5000);
        pumpIn = energy(c, "pump_max_input", 5000);
        millStress = c.getInt("rolling_mill_stress", "machines", 8, 0, 1024, "SU per RPM");
        connectorSize = energy(c, "connector_network_internal_buffer", 80000);
        lightCost = c.getInt("small_light_connector_consumption", "wires", 1, 0, 1000, "FE/t");
        interfaceRate = energy(c, "pei_max_io", 5000);
        coilSize = energy(c, "tesla_coil_capacity", 40000);
        coilIn = energy(c, "tesla_coil_max_input", 10000);
        zapCost = energy(c, "tesla_coil_hurt_energy_required", 1000);
        zapRange = c.getInt("tesla_coil_hurt_range", "machines", 3, 0, 16, "Blocks");
        zapMob = c.getInt("tesla_coil_hurt_mob", "machines", 3, 0, 1000, "");
        zapPlayer = c.getInt("tesla_coil_hurt_player", "machines", 2, 0, 1000, "");
        zapDelay = c.getInt("tesla_coil_fire_cooldown", "machines", 20, 1, 1200, "Ticks");
        tankSize =
                c.getInt(
                        "liquid_blaze_burner_max_liquid_capacity",
                        "machines",
                        1000,
                        100,
                        1000000,
                        "mB, consumed in 100 mB increments");
        if (c.hasChanged()) c.save();
    }
}
