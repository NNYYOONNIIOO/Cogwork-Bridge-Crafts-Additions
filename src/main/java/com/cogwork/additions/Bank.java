package com.cogwork.additions;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.*;

/** Pool the loaded cells, not their persisted energy. Splitting a bank never duplicates FE. */
final class Bank implements IEnergyStorage {
    private final GridTile owner;
    private List<GridTile> cells;
    private long last = Long.MIN_VALUE;

    Bank(GridTile owner) {
        this.owner = owner;
    }

    private List<GridTile> cells() {
        if (cells != null && last == owner.time()) return cells;
        return discover(
                (tile, face) -> tile.getWorld() == null ? null : BaseTile.neighbour(tile, face));
    }

    List<GridTile> discover(
            java.util.function.BiFunction<GridTile, EnumFacing, TileEntity> neighbour) {
        last = owner.time();
        Set<GridTile> found = new LinkedHashSet<>();
        ArrayDeque<GridTile> q = new ArrayDeque<>();
        q.add(owner);
        found.add(owner);
        BlockPos lo = owner.getPos(), hi = lo;
        while (!q.isEmpty()) {
            GridTile t = q.removeFirst();
            for (EnumFacing f : EnumFacing.VALUES) {
                TileEntity tile = neighbour.apply(t, f);
                if (!(tile instanceof GridTile)
                        || tile.isInvalid()
                        || ((GridTile) tile).kind != Kind.MODULAR_ACCUMULATOR
                        || found.contains(tile)) continue;
                BlockPos p = tile.getPos();
                lo =
                        new BlockPos(
                                Math.min(p.getX(), lo.getX()),
                                Math.min(p.getY(), lo.getY()),
                                Math.min(p.getZ(), lo.getZ()));
                hi =
                        new BlockPos(
                                Math.max(p.getX(), hi.getX()),
                                Math.max(p.getY(), hi.getY()),
                                Math.max(p.getZ(), hi.getZ()));
                if (hi.getX() - lo.getX() >= 3
                        || hi.getZ() - lo.getZ() >= 3
                        || hi.getY() - lo.getY() >= 5)
                    return cells = Collections.singletonList(owner);
                found.add((GridTile) tile);
                q.addLast((GridTile) tile);
            }
        }
        List<GridTile> group = new ArrayList<>(found);
        // One connected-component walk for the whole bank, regardless of queried face.
        for (GridTile cell : group) {
            cell.bank.cells = group;
            cell.bank.last = last;
        }
        return group;
    }

    public int getEnergyStored() {
        int n = 0;
        for (GridTile t : cells()) if (!t.isInvalid()) n += t.power.getEnergyStored();
        return n;
    }

    public int getMaxEnergyStored() {
        return cells().size() * Settings.bankSize;
    }

    public boolean canReceive() {
        return true;
    }

    public boolean canExtract() {
        return true;
    }

    public int receiveEnergy(int n, boolean sim) {
        return move(n, sim, true);
    }

    public int extractEnergy(int n, boolean sim) {
        return move(n, sim, false);
    }

    private int move(int n, boolean sim, boolean in) {
        List<GridTile> group = cells();
        int done = 0, budget = Settings.bankRate;
        for (GridTile t : group) budget -= t.power.spent(in);
        n = Math.min(n, budget);
        for (GridTile t : group) {
            if (done >= n) break;
            if (!t.isInvalid())
                done +=
                        in
                                ? t.power.receiveEnergy(n - done, sim)
                                : t.power.extractEnergy(n - done, sim);
        }
        return done;
    }
}
