package com.cogwork.additions;

import com.cogwork.cogworkbridge.content.fluids.FluidPipeTileEntity;
import com.cogwork.cogworkbridge.content.fluids.FluidValveBlock;
import com.cogwork.cogworkbridge.content.fluids.FluidValveTileEntity;
import com.cogwork.cogworkbridge.content.fluids.SmartFluidPipeTileEntity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.*;

import java.util.*;

/** Loaded Cogwork pipe routes, with a retained buffer and one paid outlet budget per tick. */
public final class Pump extends BaseTile implements Control.Adjustable {
    int rpm = 32, lastCost;
    private long paidAt = Long.MIN_VALUE;
    private int remaining;
    private final FluidTank buffer =
            new FluidTank(1000) {
                @Override
                protected void onContentsChanged() {
                    markDirty();
                }
            };

    public Pump() {
        configure(Settings.pumpSize, Settings.pumpIn, 0);
    }

    final IFluidHandler inlet = new PortHandler(false), outlet = new PortHandler(true);

    private final class PortHandler implements IFluidHandler {
        final boolean output;

        PortHandler(boolean out) {
            output = out;
        }

        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[] {
                new FluidTankProperties(buffer.getFluid(), buffer.getCapacity(), !output, output)
            };
        }

        public int fill(FluidStack f, boolean act) {
            return output || f == null || f.amount <= 0 ? 0 : buffer.fill(f, act);
        }

        public FluidStack drain(int n, boolean act) {
            if (!output || n <= 0 || buffer.getFluidAmount() <= 0) return null;
            int allowed = budget(act);
            if (allowed <= 0) return null;
            FluidStack result = buffer.drain(Math.min(allowed, n), act);
            if (act && result != null) remaining -= result.amount;
            return result;
        }

        public FluidStack drain(FluidStack f, boolean act) {
            return f != null && f.isFluidEqual(buffer.getFluid()) ? drain(f.amount, act) : null;
        }
    }

    @Override
    public boolean hasCapability(Capability<?> c, EnumFacing side) {
        if (c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)
            return side != null && side.getAxis() == facing().getAxis();
        return super.hasCapability(c, side);
    }

    @Override
    public <T> T getCapability(Capability<T> c, EnumFacing side) {
        if (c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)
            return hasCapability(c, side)
                    ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(
                            side == facing() ? outlet : inlet)
                    : null;
        return super.getCapability(c, side);
    }

    // A neighbouring pump can query us before update(). Simulation never pays for a tick.
    private int budget(boolean commit) {
        if (rpm <= 0 || (world != null && (world.isRemote || world.isBlockPowered(pos)))) return 0;
        if (paidAt == time()) return remaining;
        int cost = Math.max(1, Math.round(Settings.pumpRate * Math.max(rpm, 32) / 256f));
        int rate = Math.max(1, rpm / 2);
        if (!commit) return power.getEnergyStored() >= cost ? rate : 0;
        if (!power.pay(cost)) return 0;
        paidAt = time();
        lastCost = cost;
        remaining = rate;
        return rate;
    }

    static final class Port {
        final BlockPos at;
        final EnumFacing from;
        final int depth;
        final Port previous;
        final SmartFluidPipeTileEntity filter;

        Port(BlockPos at, EnumFacing from, Port previous, SmartFluidPipeTileEntity filter) {
            this.at = at;
            this.from = from;
            this.previous = previous;
            this.filter = filter;
            depth = previous == null ? 1 : previous.depth + 1;
        }

        boolean allows(FluidStack fluid) {
            if (fluid == null || fluid.amount <= 0) return false;
            for (Port p = this; p != null; p = p.previous)
                if (p.filter != null && !p.filter.allows(fluid)) return false;
            return true;
        }

        Port step(EnumFacing side, SmartFluidPipeTileEntity filter) {
            return new Port(at.offset(side), side.getOpposite(), this, filter);
        }
    }

    private void route(EnumFacing dir, boolean out, int amount) {
        ArrayDeque<Port> q = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        seen.add(pos);
        q.add(new Port(pos.offset(dir), dir.getOpposite(), null, null));
        while (!q.isEmpty() && seen.size() <= 256 && amount > 0) {
            Port port = q.removeFirst();
            if (!seen.add(port.at) || !world.isBlockLoaded(port.at)) continue;
            TileEntity tile = world.getTileEntity(port.at);
            if (tile instanceof FluidPipeTileEntity) {
                FluidPipeTileEntity pipe = (FluidPipeTileEntity) tile;
                if (port.depth > 16 || !pipe.hasConnection(port.from)) continue;
                SmartFluidPipeTileEntity filter =
                        pipe instanceof SmartFluidPipeTileEntity
                                ? (SmartFluidPipeTileEntity) pipe
                                : null;
                if (filter != null
                        && buffer.getFluid() != null
                        && !filter.allows(buffer.getFluid())) continue;
                for (EnumFacing side : EnumFacing.VALUES)
                    if (side != port.from && pipe.hasConnection(side))
                        q.add(port.step(side, filter));
            } else if (tile instanceof FluidValveTileEntity) {
                if (port.depth <= 16
                        && ((FluidValveTileEntity) tile).isOpen()
                        && FluidValveBlock.getPipeAxis(world.getBlockState(port.at))
                                == port.from.getAxis())
                    q.add(port.step(port.from.getOpposite(), null));
            } else if (tile != null) {
                IFluidHandler endpoint =
                        tile.getCapability(
                                CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, port.from);
                if (endpoint == null || endpoint == inlet || endpoint == outlet) continue;
                IFluidHandler source = out ? outlet : endpoint;
                FluidStack wanted = source.drain(amount, false);
                if (!port.allows(wanted)) continue;
                FluidStack moved =
                        FluidUtil.tryFluidTransfer(out ? endpoint : inlet, source, wanted, true);
                if (moved != null) amount -= moved.amount;
            } else if (!out
                    && buffer.getFluidAmount() == 0
                    && world.getBlockState(port.at).getMaterial().isLiquid()) {
                // World source blocks are indivisible; hold the balance in the tank until paid out.
                IFluidHandler source = FluidUtil.getFluidHandler(world, port.at, port.from);
                if (source != null && port.allows(source.drain(1000, false)))
                    FluidUtil.tryFluidTransfer(inlet, source, 1000, true);
                if (buffer.getFluidAmount() > 0) return;
            }
        }
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) return;
        if (time() % 10 == 0) comparator(Device.ratio(power));
        if (paidAt != time()) lastCost = 0;
        int rate = budget(true);
        boolean active = paidAt == time();
        if (lit != active) {
            lit = active;
            sync();
        }
        if (rate == 0) return;
        if (buffer.getFluidAmount() < 1000) route(facing().getOpposite(), false, rate);
        if (buffer.getFluidAmount() > 0) route(facing(), true, rate);
    }

    @Override
    public void adjust(EntityPlayer p, EnumFacing side, int delta) {
        rpm = Control.step(rpm, delta, false);
        sync();
        if (delta != 0) Device.message(p, "speed", rpm);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound n) {
        super.writeToNBT(n);
        n.setInteger("RPM", rpm);
        n.setTag("Transit", buffer.writeToNBT(new NBTTagCompound()));
        return n;
    }

    @Override
    public void readFromNBT(NBTTagCompound n) {
        super.readFromNBT(n);
        rpm = MathHelper.clamp(n.getInteger("RPM"), 0, 256);
        buffer.readFromNBT(n.getCompoundTag("Transit"));
        if (buffer.getFluid() != null) {
            if (buffer.getFluidAmount() <= 0) buffer.setFluid(null);
            else buffer.getFluid().amount = Math.min(buffer.getCapacity(), buffer.getFluidAmount());
        }
        paidAt = Long.MIN_VALUE;
        remaining = lastCost = 0;
    }
}
