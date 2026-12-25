package com.cogwork.additions;

import java.util.Locale;

enum WireType {
    COPPER(256, 0x9e532b),
    GOLD(1024, 0xdbaa36),
    ELECTRUM(8196, 0xd69f69),
    FESTIVE(256, 0x28701a);
    final int rate, color;

    WireType(int rate, int color) {
        this.rate = rate;
        this.color = color;
    }

    String spool() {
        return name().toLowerCase(Locale.ROOT) + "_spool";
    }

    String wire() {
        return this == FESTIVE ? "copper_wire" : name().toLowerCase(Locale.ROOT) + "_wire";
    }
}
