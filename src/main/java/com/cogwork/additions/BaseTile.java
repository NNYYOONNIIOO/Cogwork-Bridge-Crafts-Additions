package com.cogwork.additions;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.*;

abstract class BaseTile extends TileEntity implements ITickable {
    @Override
    public boolean shouldRefresh(
            net.minecraft.world.World w, BlockPos at, IBlockState old, IBlockState next) {
        return old.getBlock() != next.getBlock();
    }

    Power power;
    boolean lit;
    private int oldRatio = -1;

    long time() {
        return world == null ? 0 : world.getTotalWorldTime();
    }

    EnumFacing facing() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof Device ? s.getValue(Device.FACE) : EnumFacing.NORTH;
    }

    void configure(int size, int in, int out) {
        power = new Power(size, in, out, this::time, this::markDirty);
    }

    static TileEntity neighbour(TileEntity tile, EnumFacing side) {
        BlockPos p = tile.getPos().offset(side);
        return tile.getWorld().isBlockLoaded(p) ? tile.getWorld().getTileEntity(p) : null;
    }

    static IEnergyStorage energy(TileEntity tile, EnumFacing side) {
        if (tile == null || tile.isInvalid()) return null;
        return tile.getCapability(CapabilityEnergy.ENERGY, side);
    }

    static void push(TileEntity t, IEnergyStorage src, int rate) {
        if (src.getEnergyStored() <= 0) return;
        int first = (int) (t.getWorld().getTotalWorldTime() % 6);
        for (int i = 0; i < 6 && rate > 0; i++) {
            EnumFacing f = EnumFacing.byIndex((i + first) % 6);
            TileEntity next = neighbour(t, f);
            rate -= Power.send(src, energy(next, f.getOpposite()), rate);
        }
    }

    void sync() {
        markDirty();
        if (world != null && !world.isRemote) {
            IBlockState s = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, s, s, 2);
        }
    }

    void light(boolean value) {
        if (lit != value) {
            lit = value;
            sync();
            world.checkLight(pos);
        }
    }

    void comparator(int ratio) {
        if (oldRatio != ratio) {
            oldRatio = ratio;
            world.updateComparatorOutputLevel(pos, getBlockType());
        }
    }

    IEnergyStorage port(EnumFacing side) {
        return power;
    }

    @Override
    public boolean hasCapability(Capability<?> cap, EnumFacing side) {
        return cap == CapabilityEnergy.ENERGY ? port(side) != null : super.hasCapability(cap, side);
    }

    @Override
    public <T> T getCapability(Capability<T> cap, EnumFacing side) {
        return cap == CapabilityEnergy.ENERGY
                ? CapabilityEnergy.ENERGY.cast(port(side))
                : super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound n) {
        super.writeToNBT(n);
        if (power != null) n.setInteger("FE", power.getEnergyStored());
        n.setBoolean("Lit", lit);
        return n;
    }

    @Override
    public void readFromNBT(NBTTagCompound n) {
        super.readFromNBT(n);
        if (power != null) power.load(n.getInteger("FE"));
        lit = n.getBoolean("Lit");
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        boolean was = lit;
        handleUpdateTag(pkt.getNbtCompound());
        world.markBlockRangeForRenderUpdate(pos, pos);
        if (was != lit) world.checkLight(pos);
    }
}
