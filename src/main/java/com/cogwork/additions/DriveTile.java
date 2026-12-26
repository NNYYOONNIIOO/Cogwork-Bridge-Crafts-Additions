package com.cogwork.additions;

import com.cogwork.cogworkbridge.kinetic.KineticTileEntity;
import com.cogwork.cogworkbridge.kinetic.Rotation;

import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.*;
import net.minecraftforge.items.*;

import java.util.*;

public final class DriveTile extends KineticTileEntity implements Control.Adjustable {
    Kind kind;
    private Power power;
    private int rpm = 32, progress, stators;
    private boolean running;
    private long syncTime;
    final ItemStackHandler mill =
            new ItemStackHandler(2) {
                @Override
                protected void onContentsChanged(int slot) {
                    if (slot == 0 && getStackInSlot(0).isEmpty()) progress = 0;
                    markDirty();
                    needsSync = true;
                }

                @Override
                public boolean isItemValid(int slot, ItemStack stack) {
                    return slot == 0 && Recipes.rolling.find(stack) != null;
                }

                @Override
                public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                    return isItemValid(slot, stack)
                            ? super.insertItem(slot, stack, simulate)
                            : stack;
                }

                @Override
                public ItemStack extractItem(int slot, int amount, boolean simulate) {
                    return slot == 1 ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
                }
            };

    public DriveTile() {
        this(Kind.ROTOR);
    }

    DriveTile(Kind k) {
        configure(k);
    }

    private void configure(Kind k) {
        kind = k;
        int capacity =
                k.motor()
                        ? (k.terminal() ? Settings.motorTerminalSize : Settings.motorSize)
                        : (k.terminal() ? Settings.generatorTerminalSize : Settings.generatorSize);
        int input = k.motor() ? (k.terminal() ? Settings.motorTerminalIn : Settings.motorIn) : 0;
        int output =
                k.generator()
                        ? (k.terminal() ? Settings.generatorTerminalOut : Settings.generatorOut)
                        : 0;
        power =
                k.motor() || k.generator()
                        ? new Power(
                                capacity,
                                input,
                                output,
                                () -> world == null ? 0 : world.getTotalWorldTime(),
                                this::markDirty)
                        : null;
    }

    private EnumFacing face() {
        if (world == null) return EnumFacing.UP;
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof Device ? s.getValue(Device.FACE) : EnumFacing.UP;
    }

    @Override
    public boolean isSource() {
        return kind.motor() && running;
    }

    @Override
    protected Rotation computeSourceRotation() {
        int direction = kind.terminal() ? 1 : face().getAxisDirection().getOffset();
        return isSource() ? Rotation.of(getAxis(), rpm * direction) : Rotation.NONE;
    }

    @Override
    public float getStressImpact() {
        if (kind == Kind.ROLLING_MILL) return Settings.millStress;
        if (kind == Kind.ALTERNATOR) return Settings.stress / 256f;
        if (kind == Kind.GENERATOR_TERMINAL) return Settings.rotorStress * stators / 2048f;
        return 0;
    }

    @Override
    public float getStressCapacity() {
        if (!isSource()) return 0;
        return kind.terminal() ? Settings.rotorStress * stators / 2048f : Settings.stress / 256f;
    }

    private int scan() {
        int count = 0, rotors = 0;
        EnumFacing.Axis axis = getAxis();
        for (EnumFacing.AxisDirection sign : EnumFacing.AxisDirection.values()) {
            EnumFacing dir = EnumFacing.getFacingFromAxis(sign, axis);
            for (int i = 1; i <= Settings.maxRotors + 1; i++) {
                BlockPos r = pos.offset(dir, i);
                if (!world.isBlockLoaded(r)) break;
                IBlockState s = world.getBlockState(r);
                if (!(s.getBlock() instanceof Device) || s.getValue(Device.FACE).getAxis() != axis)
                    break;
                Kind k = ((Device) s.getBlock()).kind;
                if (k.terminal() && i > 1) return 0;
                if (k != Kind.ROTOR) break;
                if (++rotors > Settings.maxRotors) return 0;
                for (int j = 0; j < 8; j++) {
                    BlockPos p = r.add(Special.Stator.offset(axis, j));
                    if (!world.isBlockLoaded(p)) continue;
                    IBlockState part = world.getBlockState(p);
                    if (part.getBlock() instanceof Special.Stator
                            && part.getValue(Special.Stator.AXIS) == axis
                            && Special.Stator.index(world, p, axis) == j) count++;
                }
            }
        }
        return count;
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(pos).grow(kind == Kind.ROTOR ? 1 : 0);
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) return;
        if (kind.terminal()) {
            int next = scan();
            if (stators != next) {
                stators = next;
                markDirty();
                needsSync = true;
            }
        }
        if (kind.motor()) tickMotor(world.isBlockPowered(pos));
        super.update();
        if (isInvalid()) return;
        if (kind.generator()) {
            power.modify(
                    kind.terminal()
                            ? Power.terminal(stators, getSpeed(), false)
                            : Power.generated(getSpeed()));
            BaseTile.push(this, power, power.output);
        } else if (kind == Kind.ROLLING_MILL) roll();
        if (power != null && world.getTotalWorldTime() >= syncTime) {
            syncTime = world.getTotalWorldTime() + 20;
            world.updateComparatorOutputLevel(pos, getBlockType());
        }
        if (Settings.sounds && running && world.getTotalWorldTime() % 40 == 0)
            world.playSound(
                    null,
                    pos,
                    Additions.SOUNDS.get("electric_motor_buzz"),
                    net.minecraft.util.SoundCategory.BLOCKS,
                    .15f,
                    1);
    }

    void tickMotor(boolean redstone) {
        int cost = kind.terminal() ? Power.terminal(stators, rpm, true) : Power.cost(rpm);
        boolean on =
                !redstone
                        && cost > 0
                        && (running || power.getEnergyStored() > 2L * cost)
                        && power.pay(cost);
        if (on != running) {
            running = on;
            needsSync = true;
            markDirty();
        }
    }

    void inspect(Inspection msg) {
        if (kind.terminal()) msg.stators = stators;
        if (kind == Kind.ROLLING_MILL) msg.progress = 100 * progress / Settings.millTicks;
        if (kind.motor() && running)
            msg.rate = -(kind.terminal() ? Power.terminal(stators, rpm, true) : Power.cost(rpm));
        if (kind.generator())
            msg.rate =
                    kind.terminal()
                            ? Power.terminal(stators, getSpeed(), false)
                            : Power.generated(getSpeed());
    }

    int displaySpeed() {
        return kind.motor() ? rpm : Math.round(getSpeed());
    }

    @Override
    public void adjust(EntityPlayer player, EnumFacing side, int delta) {
        if (!kind.motor()) return;
        setTargetSpeed(Control.step(rpm, delta, true));
        if (delta != 0) Device.message(player, "speed", rpm);
    }

    void setTargetSpeed(int target) {
        if (!kind.motor() || target == rpm || target < -256 || target > 256) return;
        rpm = target;
        markDirty();
        sync();
    }

    void collect(EntityItem e) {
        if (e.isDead || e.getItem().isEmpty()) return;
        ItemStack rest = mill.insertItem(0, e.getItem(), false);
        if (rest.isEmpty()) e.setDead();
        else if (rest.getCount() != e.getItem().getCount()) e.setItem(rest);
    }

    boolean feedMill(ItemStack held, boolean creative) {
        // Forge 1.12 can retain the exact instance on a full insertion into an empty slot.
        // The player's hand must remain a distinct stack when we shrink it below.
        ItemStack rest = mill.insertItem(0, held.copy(), false);
        int accepted = held.getCount() - rest.getCount();
        if (accepted <= 0) return false;
        if (!creative) held.shrink(accepted);
        return true;
    }

    boolean interact(EntityPlayer player, ItemStack held) {
        if (!held.isEmpty()) return feedMill(held, player.isCreative());
        int slot = !mill.getStackInSlot(1).isEmpty() ? 1 : 0;
        ItemStack taken = mill.getStackInSlot(slot);
        if (taken.isEmpty()) {
            Device.message(player, "speed", displaySpeed());
            return true;
        }
        mill.setStackInSlot(slot, ItemStack.EMPTY);
        ItemHandlerHelper.giveItemToPlayer(player, taken);
        return true;
    }

    void drop() {
        if (kind == Kind.ROLLING_MILL)
            for (int i = 0; i < 2; i++) Block.spawnAsEntity(world, pos, mill.getStackInSlot(i));
    }

    private void roll() {
        if (world.getTotalWorldTime() % 8 == 0 && mill.getStackInSlot(0).isEmpty())
            for (EntityItem e :
                    world.getEntitiesWithinAABB(
                            EntityItem.class, new AxisAlignedBB(pos.up()).expand(0, -.25, 0)))
                collect(e);
        rollAt(getSpeed());
    }

    void rollAt(float speed) {
        if (speed == 0) return;
        ItemStack in = mill.getStackInSlot(0),
                out = mill.getStackInSlot(1),
                result = Recipes.roll(in);
        if (result.isEmpty()
                || (!out.isEmpty()
                        && (!ItemHandlerHelper.canItemStacksStack(out, result)
                                || out.getCount() + result.getCount() > out.getMaxStackSize())))
            return;
        progress += MathHelper.clamp((int) Math.abs(speed / 16f), 1, 512);
        markDirty();
        if (progress < Settings.millTicks) return;
        progress = 0;
        ItemStack next = in.copy();
        next.shrink(1);
        mill.setStackInSlot(0, next);
        result.grow(out.getCount());
        mill.setStackInSlot(1, result);
        if (Settings.sounds && world != null)
            world.playSound(
                    null,
                    pos,
                    net.minecraft.init.SoundEvents.BLOCK_ANVIL_USE,
                    net.minecraft.util.SoundCategory.BLOCKS,
                    .25f,
                    1.4f);
    }

    @Override
    public boolean hasCapability(Capability<?> c, EnumFacing f) {
        return (power != null && c == CapabilityEnergy.ENERGY)
                || (kind == Kind.ROLLING_MILL && c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY)
                || super.hasCapability(c, f);
    }

    @Override
    public <T> T getCapability(Capability<T> c, EnumFacing f) {
        if (c == CapabilityEnergy.ENERGY && power != null)
            return CapabilityEnergy.ENERGY.cast(power);
        if (c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && kind == Kind.ROLLING_MILL)
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(mill);
        return super.getCapability(c, f);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound n) {
        super.writeToNBT(n);
        n.setString("Machine", kind.name());
        n.setInteger("Target", rpm);
        if (power != null) n.setInteger("FE", power.getEnergyStored());
        if (kind == Kind.ROLLING_MILL) {
            n.setTag("Mill", mill.serializeNBT());
            n.setInteger("Work", progress);
        }
        return n;
    }

    @Override
    public void readFromNBT(NBTTagCompound n) {
        super.readFromNBT(n);
        if (n.hasKey("Machine")) configure(Kind.valueOf(n.getString("Machine")));
        rpm = MathHelper.clamp(n.getInteger("Target"), -256, 256);
        if (power != null) power.load(n.getInteger("FE"));
        if (n.hasKey("Mill")) mill.deserializeNBT(n.getCompoundTag("Mill"));
        progress = MathHelper.clamp(n.getInteger("Work"), 0, Settings.millTicks);
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound n = super.getUpdateTag();
        n.setString("Machine", kind.name());
        n.setInteger("Target", rpm);
        return n;
    }

    @Override
    public void handleUpdateTag(NBTTagCompound n) {
        super.handleUpdateTag(n);
        if (n.hasKey("Machine") && !n.getString("Machine").equals(kind.name()))
            configure(Kind.valueOf(n.getString("Machine")));
        rpm = n.getInteger("Target");
    }
}
