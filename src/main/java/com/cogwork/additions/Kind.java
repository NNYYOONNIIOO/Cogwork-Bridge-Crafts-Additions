package com.cogwork.additions;

import java.util.Locale;

enum Kind {
    ELECTRIC_MOTOR,
    ALTERNATOR,
    ROLLING_MILL,
    ELECTRIC_PUMP,
    SERVO_MOTOR,
    ROTOR,
    STATOR,
    GENERATOR_TERMINAL,
    MOTOR_TERMINAL,
    CREATIVE_ENERGY,
    CONNECTOR,
    LARGE_CONNECTOR,
    SMALL_LIGHT_CONNECTOR,
    REDSTONE_RELAY,
    MODULAR_ACCUMULATOR,
    PORTABLE_ENERGY_INTERFACE,
    TESLA_COIL,
    DIGITAL_ADAPTER,
    ELECTRUM_BLOCK,
    BIOMASS_PELLET_BLOCK,
    CHOCOLATE_CAKE,
    HONEY_CAKE,
    BARBED_WIRE;

    String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    boolean terminal() {
        return this == GENERATOR_TERMINAL || this == MOTOR_TERMINAL;
    }

    boolean motor() {
        return this == ELECTRIC_MOTOR || this == MOTOR_TERMINAL;
    }

    boolean generator() {
        return this == ALTERNATOR || this == GENERATOR_TERMINAL;
    }

    boolean kinetic() {
        return motor() || generator() || this == ROLLING_MILL || this == ROTOR;
    }

    boolean connector() {
        return this == CONNECTOR || this == SMALL_LIGHT_CONNECTOR || this == LARGE_CONNECTOR;
    }

    boolean node() {
        return connector() || this == REDSTONE_RELAY;
    }

    boolean horizontal() {
        return this == ROLLING_MILL || this == REDSTONE_RELAY;
    }

    int length() {
        return this == LARGE_CONNECTOR ? 32 : 16;
    }

    int rate() {
        return this == LARGE_CONNECTOR ? 5000 : 1000;
    }

    int slots() {
        return this == LARGE_CONNECTOR ? 6 : 4;
    }
}
