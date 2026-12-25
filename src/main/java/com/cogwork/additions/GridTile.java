package com.cogwork.additions;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.*;

/** Wires exist at both endpoints, never load chunks and never own energy. */
public final class GridTile extends BaseTile {
    static final class Link {
        final BlockPos to;
        final WireType wire;
        final int local, remote;
        final UUID id;
        private long last = Long.MIN_VALUE;
        private int used;

        Link(BlockPos to, WireType wire, int local, int remote, UUID id) {
            this.to = to;
            this.wire = wire;
            this.local = local;
            this.remote = remote;
            this.id = id;
        }

        int remaining(long now) {
            if (last != now) {
                last = now;
                used = 0;
            }
            return wire.rate - used;
        }

        void spend(long now, int n) {
            remaining(now);
            used += n;
        }
    }

    final Map<BlockPos, Link> links = new LinkedHashMap<>();
    Kind kind;
    int mode, gauge;
    final Bank bank = new Bank(this);
    private long processed = Long.MIN_VALUE;
    private static final IEnergyStorage CREATIVE =
            new IEnergyStorage() {
                public int getMaxEnergyStored() {
                    return Integer.MAX_VALUE;
                }

                public int getEnergyStored() {
                    return Integer.MAX_VALUE;
                }

                public boolean canReceive() {
                    return false;
                }

                public boolean canExtract() {
                    return true;
                }

                public int receiveEnergy(int n, boolean test) {
                    return 0;
                }

                public int extractEnergy(int n, boolean test) {
                    return Math.max(0, n);
                }
            };

    public GridTile() {
        this(Kind.CREATIVE_ENERGY);
    }

    GridTile(Kind k) {
        setup(k);
    }

    private void setup(Kind k) {
        kind = k;
        if (k.connector()) configure(Settings.connectorSize, k.rate(), k.rate());
        if (k == Kind.MODULAR_ACCUMULATOR)
            configure(Settings.bankSize, Settings.bankRate, Settings.bankRate);
        if (k == Kind.PORTABLE_ENERGY_INTERFACE)
            configure(80000, Settings.interfaceRate, Settings.interfaceRate);
    }

    static GridTile node(World w, BlockPos p) {
        if (!w.isBlockLoaded(p)) return null;
        TileEntity t = w.getTileEntity(p);
        return t instanceof GridTile && !t.isInvalid() && ((GridTile) t).kind.node()
                ? (GridTile) t
                : null;
    }

    int portAt(float x, float z) {
        if (kind != Kind.REDSTONE_RELAY) return 0;
        return Device.Relay.terminal(facing(), onWall(), x, z);
    }

    boolean onWall() {
        net.minecraft.block.state.IBlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof Device.Relay && state.getValue(Device.Relay.WALL);
    }

    private boolean room(int port) {
        int count = 0;
        for (Link l : links.values()) if (l.local == port) count++;
        return count < kind.slots() && (port == 0 || port == 1 && kind == Kind.REDSTONE_RELAY);
    }

    String connect(GridTile other, int a, int b, WireType wire) {
        if (other == this
                || !kind.node()
                || !other.kind.node()
                || world != other.world
                || wire == null) return "unavailable";
        if (links.containsKey(other.pos) || other.links.containsKey(pos)) return "already";
        int length = Math.min(kind.length(), other.kind.length());
        if (pos.distanceSq(other.pos) > length * length) return "tooFar";
        if (!room(a) || !other.room(b)) return "full";
        UUID uid = UUID.randomUUID();
        links.put(other.pos, new Link(other.pos, wire, a, b, uid));
        other.links.put(pos, new Link(pos, wire, b, a, uid));
        sync();
        other.sync();
        return "linked";
    }

    WireType unlink(GridTile other) {
        Link l = links.get(other.pos), back = other.links.get(pos);
        if (l == null || back == null || !l.id.equals(back.id)) return null;
        links.remove(other.pos);
        other.links.remove(pos);
        sync();
        other.sync();
        return l.wire;
    }

    void disconnectAll() {
        if (links.isEmpty()) return;
        WireCuts cuts = WireCuts.get(world);
        for (Link l : new ArrayList<>(links.values())) {
            if (cuts != null && cuts.consume(l.id)) continue;
            GridTile other = node(world, l.to);
            if (other != null) {
                if (unlink(other) == null) continue;
            } else {
                if (world.isBlockLoaded(l.to) || cuts == null) continue;
                cuts.defer(l.id);
            }
            ItemStack wire = Additions.stack(l.wire.wire());
            wire.setCount(4);
            Block.spawnAsEntity(world, pos, wire);
        }
        links.clear();
    }

    private void prune() {
        if (links.isEmpty()) return;
        WireCuts cuts = WireCuts.get(world);
        if (links.values()
                .removeIf(
                        l -> {
                            if (cuts != null && cuts.consume(l.id)) return true;
                            if (!world.isBlockLoaded(l.to)) return false;
                            GridTile other = node(world, l.to);
                            Link back = other == null ? null : other.links.get(pos);
                            return back == null || !back.id.equals(l.id);
                        })) sync();
    }

    void detect() {
        IEnergyStorage target = energy(neighbour(this, facing().getOpposite()), facing());
        mode = target == null ? 0 : target.canExtract() ? 1 : target.canReceive() ? 2 : 0;
        sync();
    }

    @Override
    IEnergyStorage port(EnumFacing f) {
        if (kind == Kind.CREATIVE_ENERGY) return CREATIVE;
        if (kind == Kind.MODULAR_ACCUMULATOR) return bank;
        if (kind.connector())
            return mode == 0
                            || f != null
                                    && (!Settings.passivePorts
                                            || world != null && f != facing().getOpposite())
                    ? null
                    : connectorPort;
        return power;
    }

    private final IEnergyStorage connectorPort =
            new IEnergyStorage() {
                public int getEnergyStored() {
                    return power.getEnergyStored();
                }

                public int getMaxEnergyStored() {
                    return power.capacity;
                }

                public boolean canReceive() {
                    return mode == 1;
                }

                public boolean canExtract() {
                    return mode == 2;
                }

                public int receiveEnergy(int n, boolean sim) {
                    return canReceive() ? power.receiveEnergy(n, sim) : 0;
                }

                public int extractEnergy(int n, boolean sim) {
                    return canExtract() ? power.extractEnergy(n, sim) : 0;
                }
            };

    boolean interact(EntityPlayer p, boolean change) {
        if (kind.connector()) {
            if (change) {
                mode = (mode + 1) % 3;
                sync();
            }
            Device.message(p, "mode" + mode, links.size(), kind.slots(), power.getEnergyStored());
        } else if (kind == Kind.REDSTONE_RELAY)
            Device.message(p, lit ? "closed" : "open", links.size());
        else if (kind == Kind.DIGITAL_ADAPTER) Device.message(p, "adapter", signal());
        else Device.energyInfo(p, port(null), 0);
        return true;
    }

    int signal() {
        if (kind == Kind.REDSTONE_RELAY || kind == Kind.PORTABLE_ENERGY_INTERFACE)
            return lit ? 15 : 0;
        if (kind == Kind.DIGITAL_ADAPTER) {
            EnumFacing f = facing().getOpposite();
            TileEntity t = neighbour(this, f);
            return t instanceof GridTile && ((GridTile) t).kind == Kind.DIGITAL_ADAPTER
                    ? 0
                    : Device.ratio(energy(t, f.getOpposite()));
        }
        return Device.ratio(port(null));
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) return;
        long now = time();
        if (kind.node() && (now + pos.hashCode()) % 40 == 0) prune();
        if (kind.connector()) {
            EnumFacing f = facing();
            IEnergyStorage target = energy(neighbour(this, f.getOpposite()), f);
            if (mode == 1 && (!links.isEmpty() || kind == Kind.SMALL_LIGHT_CONNECTOR))
                Power.send(target, power, kind.rate());
            if (mode == 1 && power.getEnergyStored() > 0 && !links.isEmpty() && processed != now) {
                processed = now;
                WireGrid.distribute(this, now);
            }
            if (kind == Kind.SMALL_LIGHT_CONNECTOR)
                light(Settings.lightCost == 0 || power.pay(Settings.lightCost));
            if (mode == 2) Power.send(power, target, kind.rate());
        } else if (kind == Kind.REDSTONE_RELAY) light(world.isBlockPowered(pos));
        else if (kind == Kind.CREATIVE_ENERGY) push(this, CREATIVE, Integer.MAX_VALUE);
        else if (kind == Kind.PORTABLE_ENERGY_INTERFACE) Dock.tick(this);
        else if (kind == Kind.MODULAR_ACCUMULATOR) {
            if (now % 10 == 0 && world.getBlockState(pos.up()).getBlock() != getBlockType()) {
                int next =
                        (int)
                                (100L
                                        * bank.getEnergyStored()
                                        / Math.max(1, bank.getMaxEnergyStored()));
                if (next != gauge) {
                    gauge = next;
                    sync();
                }
            }
            // Match the original accumulator: automatic output on exposed end caps only.
            for (EnumFacing f : EnumFacing.Plane.VERTICAL) {
                TileEntity t = neighbour(this, f);
                if (t instanceof GridTile && ((GridTile) t).kind == Kind.MODULAR_ACCUMULATOR)
                    continue;
                Power.send(bank, energy(t, f.getOpposite()), Settings.bankRate);
            }
        }
        if (now % 5 == 0) comparator(signal());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound n) {
        super.writeToNBT(n);
        n.setString("Device", kind.name());
        n.setInteger("Mode", mode);
        if (kind == Kind.MODULAR_ACCUMULATOR) n.setInteger("Gauge", gauge);
        NBTTagList list = new NBTTagList();
        for (Link l : links.values()) {
            NBTTagCompound t = new NBTTagCompound();
            t.setLong("Offset", l.to.subtract(pos).toLong());
            t.setUniqueId("Id", l.id);
            t.setInteger("A", l.local);
            t.setInteger("B", l.remote);
            t.setInteger("Wire", l.wire.ordinal());
            list.appendTag(t);
        }
        n.setTag("Wires", list);
        return n;
    }

    @Override
    public void readFromNBT(NBTTagCompound n) {
        if (n.hasKey("Device")) setup(Kind.valueOf(n.getString("Device")));
        super.readFromNBT(n);
        gauge = MathHelper.clamp(n.getInteger("Gauge"), 0, 100);
        mode = MathHelper.clamp(n.getInteger("Mode"), 0, 2);
        links.clear();
        NBTTagList list = n.getTagList("Wires", 10);
        for (int i = 0; i < Math.min(8, list.tagCount()); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            BlockPos p = pos.add(BlockPos.fromLong(t.getLong("Offset")));
            int wire = t.getInteger("Wire");
            int local = t.getInteger("A"), remote = t.getInteger("B");
            if (!kind.node()
                    || !room(local)
                    || remote < 0
                    || remote > 1
                    || wire < 0
                    || wire >= WireType.values().length
                    || p.equals(pos)
                    || p.distanceSq(pos) > kind.length() * kind.length()
                    || !t.hasUniqueId("Id")) continue;
            links.put(p, new Link(p, WireType.values()[wire], local, remote, t.getUniqueId("Id")));
        }
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(pos).grow(kind.node() ? kind.length() : 3);
    }
}
