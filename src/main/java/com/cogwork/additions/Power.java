package com.cogwork.additions;

import net.minecraftforge.energy.IEnergyStorage;

import java.util.function.LongSupplier;

/** A shared per-tick budget across every face. Simulation must never spend it. */
final class Power implements IEnergyStorage {
    final int capacity, input, output;
    private final LongSupplier clock;
    private final Runnable dirty;
    private int value, received, extracted;
    private long tick = Long.MIN_VALUE;

    Power(int capacity, int input, int output, LongSupplier clock, Runnable dirty) {
        this.capacity = capacity;
        this.input = input;
        this.output = output;
        this.clock = clock;
        this.dirty = dirty;
    }

    private void refresh() {
        long now = clock.getAsLong();
        if (tick != now) {
            tick = now;
            received = extracted = 0;
        }
    }

    int spent(boolean in) {
        refresh();
        return in ? received : extracted;
    }

    void load(int stored) {
        value = Math.max(0, Math.min(stored, capacity));
    }

    int modify(int amount) {
        int delta = Math.max(-value, Math.min(capacity - value, amount));
        if (delta != 0) {
            value += delta;
            dirty.run();
        }
        return delta;
    }

    boolean pay(int n) {
        if (n <= 0 || value < n) return false;
        modify(-n);
        return true;
    }

    public int receiveEnergy(int n, boolean simulate) {
        refresh();
        int a = Math.max(0, Math.min(n, Math.min(input - received, capacity - value)));
        if (!simulate) {
            received += a;
            modify(a);
        }
        return a;
    }

    public int extractEnergy(int n, boolean simulate) {
        refresh();
        int a = Math.max(0, Math.min(n, Math.min(output - extracted, value)));
        if (!simulate) {
            extracted += a;
            modify(-a);
        }
        return a;
    }

    public int getEnergyStored() {
        return value;
    }

    public int getMaxEnergyStored() {
        return capacity;
    }

    public boolean canReceive() {
        return input > 0;
    }

    public boolean canExtract() {
        return output > 0;
    }

    static int send(IEnergyStorage from, IEnergyStorage to, int limit) {
        if (from == null
                || to == null
                || from == to
                || limit <= 0
                || !from.canExtract()
                || !to.canReceive()) return 0;
        int max = Math.min(limit, from.extractEnergy(limit, true));
        if (max <= 0) return 0;
        int accepted = Math.min(max, to.receiveEnergy(max, true));
        if (accepted <= 0) return 0;
        int sent = from.extractEnergy(accepted, false);
        int delivered = to.receiveEnergy(sent, false);
        if (delivered < sent && from instanceof Power) ((Power) from).modify(sent - delivered);
        return delivered;
    }

    static int cost(int rpm) {
        return rpm == 0
                ? 0
                : Math.max(
                        Settings.minMotor,
                        (int) (Settings.fullRate * Math.abs((double) rpm) / 256));
    }

    static int generated(float rpm) {
        return (int) (Settings.fullRate * Math.abs((double) rpm) / 256 * Settings.efficiency);
    }

    static int terminal(int stators, float rpm, boolean motor) {
        if (stators <= 0 || rpm == 0) return 0;
        double base =
                Settings.fullRate
                        * (Settings.rotorStress * (double) stators / 8 / Settings.stress)
                        * Math.abs(rpm)
                        / 256;
        return motor
                ? (int) Math.ceil(base * Settings.terminalCost)
                : (int) (base * Settings.terminalEfficiency);
    }
}
