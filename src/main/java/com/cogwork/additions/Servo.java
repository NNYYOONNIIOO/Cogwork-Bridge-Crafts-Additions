package com.cogwork.additions;

import com.cogwork.cogworkbridge.content.contraptions.bearing.*;
import com.cogwork.cogworkbridge.content.contraptions.bearing.MechanicalBearingTileEntity.RotationMode;
import com.cogwork.cogworkbridge.kinetic.Rotation;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;

public final class Servo extends MechanicalBearingBlock {
    @Override
    public boolean canConnectRedstone(
            IBlockState s, net.minecraft.world.IBlockAccess w, BlockPos p, EnumFacing side) {
        return true;
    }

    @Override
    public TileEntity createNewTileEntity(World w, int meta) {
        return new Tile();
    }

    @Override
    public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing f) {
        return false;
    }

    @Override
    public EnumFacing getShaftFacing(World w, BlockPos p, IBlockState s) {
        return null;
    }

    @Override
    public boolean onBlockActivated(
            World w,
            BlockPos p,
            IBlockState s,
            EntityPlayer user,
            EnumHand h,
            EnumFacing side,
            float x,
            float y,
            float z) {
        TileEntity tile = w.getTileEntity(p);
        if (!(tile instanceof Tile)) return false;
        Tile t = (Tile) tile;
        ItemStack held = user.getHeldItem(h);
        if (!held.isEmpty()) {
            return held.getItem() == Additions.ITEMS.get("capacitor")
                    && (w.isRemote || Device.battery(user, held, t.fe));
        }
        // Bridge owns the side configuration panel. Sneaking is not a second mode selector.
        if (user.isSneaking() || !user.canPlayerEdit(p, side, held)) return false;
        if (!w.isRemote) {
            t.toggleAssembly();
            Device.energyInfo(user, t.fe, t.rpm);
        }
        return true;
    }

    static float target(int plus, int minus, int max, int min) {
        int n = plus - minus;
        return n * (n >= 0 ? max : min) / 15f;
    }

    static float velocity(float angle, float target, int rpm) {
        float d = MathHelper.wrapDegrees(target - angle);
        if (Math.abs(d) < .001f) return 0;
        return Math.copySign(Math.min(rpm, Math.abs(d) / .3f), d);
    }

    static boolean releaseAt(RotationMode mode, float angle, float target, int max, int min) {
        if (Math.abs(MathHelper.wrapDegrees(target - angle)) >= .1f) return false;
        float d = MathHelper.wrapDegrees(angle);
        if (mode == RotationMode.ROTATE_PLACE_RETURNED) return Math.abs(d) < .1f;
        return mode == RotationMode.ROTATE_PLACE
                && (Math.abs(MathHelper.wrapDegrees(d - max)) < .1f
                        || Math.abs(MathHelper.wrapDegrees(d + min)) < .1f);
    }

    public static final class Tile extends MechanicalBearingTileEntity
            implements Control.Adjustable {
        private final Power fe =
                new Power(
                        Settings.motorSize,
                        Settings.motorIn,
                        0,
                        () -> world == null ? 0 : world.getTotalWorldTime(),
                        this::markDirty);
        int rpm = 32, min = 90, max = 90;
        private int lastSignal = Integer.MIN_VALUE;
        private float targetAngle;
        int lastCost;

        void toggleAssembly() {
            if (isAssembled()) super.requestDisassemble();
            else requestAssemble();
        }

        // The parent calls this on *any* stop, including intermediate redstone angles
        // and FE loss. A servo only places at its configured limit or at home.
        @Override
        public void requestDisassemble() {
            if (isAssembled()
                    && releaseAt(getRotationMode(), getRenderAngle(0), targetAngle, max, min))
                super.requestDisassemble();
        }

        private EnumFacing top() {
            return getFacing().getAxis().isVertical() ? EnumFacing.NORTH : EnumFacing.UP;
        }

        // The bearing also requests a kinetic snapshot for angle limiting. Keep the
        // internal drive as an isolated source so that lookup cannot zero its RPM.
        @Override
        public boolean isSource() {
            return getSpeed() != 0;
        }

        @Override
        protected Rotation computeSourceRotation() {
            return rotation;
        }

        @Override
        public float getStressCapacity() {
            return Settings.stress / 256f;
        }

        @Override
        protected boolean canStartAssembly() {
            return fe.getEnergyStored() >= Power.cost(rpm);
        }

        @Override
        public float getStressImpact() {
            return 0;
        }

        @Override
        protected void tickKinetics() {
            EnumFacing up = top();
            int a = world.getRedstonePower(pos.offset(up), up),
                    b = world.getRedstonePower(pos.offset(up.getOpposite()), up.getOpposite());
            targetAngle = target(a, b, max, min);
            float speed = 0;
            lastCost = 0;
            if (isAssembled()) {
                speed = velocity(getRenderAngle(0), targetAngle, rpm);
                int cost = Power.cost(rpm) / (speed == 0 ? 10 : 1);
                if (cost > 0 && fe.pay(cost)) lastCost = cost;
                else if (cost > 0) speed = 0;
                if (speed == 0) requestDisassemble();
            } else if (a - b != lastSignal && a != b && canStartAssembly()) requestAssemble();
            // A redstone edge that arrived before power can still start the motor later.
            if (isAssembled() || a == b || canStartAssembly()) lastSignal = a - b;
            if (speed != getSpeed()) {
                rotation = Rotation.of(getAxis(), speed);
                markDirty();
                sync();
            }
        }

        @Override
        public void adjust(EntityPlayer user, EnumFacing side, int delta) {
            if (delta != 0 && side == top()) max = MathHelper.clamp(max + delta, 0, 180);
            else if (delta != 0 && side == top().getOpposite())
                min = MathHelper.clamp(min + delta, 0, 180);
            else rpm = Control.step(rpm, delta, false);
            Device.message(user, "servo", rpm, min, max);
            markDirty();
            sync();
        }

        @Override
        public boolean hasCapability(Capability<?> c, EnumFacing f) {
            return c == CapabilityEnergy.ENERGY || super.hasCapability(c, f);
        }

        @Override
        public <T> T getCapability(Capability<T> c, EnumFacing f) {
            return c == CapabilityEnergy.ENERGY
                    ? CapabilityEnergy.ENERGY.cast(fe)
                    : super.getCapability(c, f);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound n) {
            super.writeToNBT(n);
            n.setInteger("FE", fe.getEnergyStored());
            n.setInteger("RPM", rpm);
            n.removeTag("Placement");
            n.setInteger("LastSignal", lastSignal);
            n.setInteger("LimitA", max);
            n.setInteger("LimitB", min);
            return n;
        }

        @Override
        public void readFromNBT(NBTTagCompound n) {
            // 0.1.0/0.1.1 saved a separate placement index and forced the bearing
            // to NEVER. Convert once; new saves and sync packets use only RotationMode.
            if (n.hasKey("Placement", 99)) {
                RotationMode[] legacy = {
                    RotationMode.ROTATE_NEVER_PLACE,
                    RotationMode.ROTATE_PLACE,
                    RotationMode.ROTATE_PLACE_RETURNED
                };
                n = n.copy();
                n.setString(
                        "RotationMode",
                        legacy[MathHelper.clamp(n.getInteger("Placement"), 0, 2)].name());
            }
            super.readFromNBT(n);
            fe.load(n.getInteger("FE"));
            rpm = MathHelper.clamp(n.getInteger("RPM"), 0, 256);
            lastSignal = n.hasKey("LastSignal") ? n.getInteger("LastSignal") : Integer.MIN_VALUE;
            min = MathHelper.clamp(n.getInteger("LimitB"), 0, 180);
            max = MathHelper.clamp(n.getInteger("LimitA"), 0, 180);
        }
    }
}
