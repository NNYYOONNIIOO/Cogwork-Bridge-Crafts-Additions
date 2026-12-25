package com.cogwork.additions;

import com.cogwork.cogworkbridge.content.logistics.transport.TransportedItemHolder;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.*;
import net.minecraftforge.items.*;

public final class Coil extends BaseTile
        implements com.cogwork.cogworkbridge.content.logistics.transport.TransportedItemProcessor {
    @Override
    public boolean holdTransportedItem(TransportedItemHolder holder) {
        if (facing() != EnumFacing.UP
                || !slot.getStackInSlot(0).isEmpty()
                || power.getEnergyStored() == 0) return false;
        ItemStack in = holder.getTransportedItem();
        if (in.isEmpty()) return false;
        if (Recipes.charge(in) != null) return true;
        IEnergyStorage cell = in.getCapability(CapabilityEnergy.ENERGY, null);
        return in.getCount() == 1 && cell != null && cell.receiveEnergy(1, true) > 0;
    }

    void inspect(Inspection msg) {
        MachineRecipes.Recipe recipe = Recipes.charge(previous);
        if (recipe != null && recipe.cost > 0) msg.progress = (int) (100L * work / recipe.cost);
    }

    private int work, flash;
    private ItemStack previous = ItemStack.EMPTY;
    private boolean finished;
    final ItemStackHandler slot =
            new ItemStackHandler(1) {
                @Override
                protected void onContentsChanged(int i) {
                    // Partial extraction must leave the rest of a multi-item output finished.
                    if (getStackInSlot(i).isEmpty()) finished = false;
                    reset();
                    sync();
                }

                @Override
                public int getSlotLimit(int i) {
                    return finished ? getStackInSlot(i).getMaxStackSize() : 1;
                }

                @Override
                public boolean isItemValid(int i, ItemStack s) {
                    if (finished) return false;
                    if (Recipes.charge(s) != null) return true;
                    IEnergyStorage cell = s.getCapability(CapabilityEnergy.ENERGY, null);
                    return cell != null && cell.canReceive();
                }

                @Override
                public ItemStack insertItem(int i, ItemStack s, boolean sim) {
                    return isItemValid(i, s) ? super.insertItem(i, s, sim) : s;
                }

                @Override
                public ItemStack extractItem(int i, int n, boolean sim) {
                    return finished ? super.extractItem(i, n, sim) : ItemStack.EMPTY;
                }
            };

    public Coil() {
        configure(Settings.coilSize, Settings.coilIn, 0);
    }

    @Override
    IEnergyStorage port(EnumFacing side) {
        return side != null && world != null && side == facing().getOpposite() ? null : power;
    }

    private void reset() {
        work = 0;
        previous = ItemStack.EMPTY;
        markDirty();
    }

    boolean accepts(ItemStack s) {
        return !s.isEmpty() && slot.insertItem(0, s, true).getCount() < s.getCount();
    }

    boolean insert(EntityPlayer user, ItemStack s) {
        ItemStack rest = slot.insertItem(0, s.copy(), false);
        if (rest.getCount() == s.getCount()) return false;
        if (!user.isCreative()) s.shrink(1);
        return true;
    }

    boolean take(EntityPlayer p) {
        ItemStack s = slot.getStackInSlot(0);
        if (s.isEmpty()) return false;
        slot.setStackInSlot(0, ItemStack.EMPTY);
        ItemHandlerHelper.giveItemToPlayer(p, s);
        return true;
    }

    void drop() {
        Block.spawnAsEntity(world, pos, slot.getStackInSlot(0));
    }

    @Override
    public boolean hasCapability(Capability<?> c, EnumFacing f) {
        return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(c, f);
    }

    @Override
    public <T> T getCapability(Capability<T> c, EnumFacing f) {
        return c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(slot)
                : super.getCapability(c, f);
    }

    private void zap(BlockPos at) {
        if (!world.isBlockPowered(pos) || power.getEnergyStored() < Settings.zapCost) return;
        flash = 10;
        if (time() % Settings.zapDelay != 0) return;
        for (EntityLivingBase e :
                world.getEntitiesWithinAABB(
                        EntityLivingBase.class, new AxisAlignedBB(at).grow(Settings.zapRange))) {
            if (e.isEntityAlive()
                    && !e.isEntityInvulnerable(DamageSource.MAGIC)
                    && e.attackEntityFrom(
                            DamageSource.MAGIC,
                            e instanceof EntityPlayer ? Settings.zapPlayer : Settings.zapMob)) {
                power.pay(Settings.zapCost);
                e.addPotionEffect(new PotionEffect(Additions.SHOCK, 20));
                if (Settings.sounds)
                    world.playSound(
                            null,
                            pos,
                            Additions.SOUNDS.get("loud_zap"),
                            SoundCategory.BLOCKS,
                            .65f,
                            1);
                if (power.getEnergyStored() < Settings.zapCost) break;
            }
        }
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) return;
        EnumFacing dir = facing().getOpposite();
        BlockPos at = pos.offset(dir);
        if (flash > 0) flash--;
        zap(at);
        if (!finished) charge(at, dir);
        light(flash > 0);
        if (time() % 5 == 0) comparator(Device.ratio(power));
    }

    void charge(BlockPos at, EnumFacing dir) {
        ItemStack input = slot.getStackInSlot(0);
        TransportedItemHolder holder = null;
        EntityItem loose = null;
        if (input.isEmpty()) {
            BlockPos surface = at.offset(dir);
            TileEntity te = world.isBlockLoaded(surface) ? world.getTileEntity(surface) : null;
            if (te instanceof TransportedItemHolder) {
                holder = (TransportedItemHolder) te;
                input = holder.getTransportedItem();
            }
            if (input.isEmpty())
                for (EntityItem e :
                        world.getEntitiesWithinAABB(
                                EntityItem.class, new AxisAlignedBB(at).grow(.15))) {
                    if (e.isDead || e.getItem().isEmpty()) continue;
                    ItemStack candidate = e.getItem();
                    if (Recipes.charge(candidate) == null
                            && !candidate.hasCapability(CapabilityEnergy.ENERGY, null)) continue;
                    loose = e;
                    holder = null;
                    input = candidate;
                    break;
                }
        }
        if (input.isEmpty()) {
            if (work > 0) reset();
            return;
        }
        // TransportedItemHolder returns a copy on belts. Charge the actual slot
        // instead of ejecting a partially charged copy after just one tick.
        if (holder instanceof IItemHandler && input.getCount() == 1) {
            ItemStack stored = ((IItemHandler) holder).getStackInSlot(0);
            if (ItemStack.areItemStacksEqual(stored, input)) input = stored;
        }
        // Explicit conversions take priority over the generic FE capability fallback.
        MachineRecipes.Recipe recipe = Recipes.charge(input);
        IEnergyStorage dst =
                recipe == null ? input.getCapability(CapabilityEnergy.ENERGY, null) : null;
        if (dst != null && dst.canReceive() && input.getCount() == 1) {
            int amount =
                    dst.receiveEnergy(Math.min(power.getEnergyStored(), Settings.coilRate), false);
            if (amount > 0) {
                power.modify(-amount);
                flash = 10;
                if (loose != null) loose.setItem(input.copy());
                if (holder instanceof TileEntity) {
                    TileEntity t = (TileEntity) holder;
                    t.markDirty();
                    if (dst.receiveEnergy(1, true) == 0 || time() % 10 == 0) {
                        net.minecraft.block.state.IBlockState state =
                                world.getBlockState(t.getPos());
                        world.notifyBlockUpdate(t.getPos(), state, state, 2);
                    }
                }
                markDirty();
            }
            if (holder == null
                    && loose == null
                    && dst.getMaxEnergyStored() > 0
                    && dst.getEnergyStored() >= dst.getMaxEnergyStored()) {
                finished = true;
                markDirty();
            }
            return;
        }
        if (recipe == null) {
            if (work > 0) reset();
            return;
        }
        if (!ItemStack.areItemsEqual(previous, input)
                || !ItemStack.areItemStackTagsEqual(previous, input)) {
            work = 0;
            previous = input.copy();
            previous.setCount(1);
            markDirty();
        }
        work = Math.min(work, recipe.cost - 1);
        int debit =
                Math.min(
                        Math.min(recipe.rate, Settings.coilRecipeRate),
                        Math.min(recipe.cost - work, power.getEnergyStored()));
        if (debit <= 0) return;
        power.modify(-debit);
        work += debit;
        flash = 10;
        if (work < recipe.cost) return;
        ItemStack result = recipe.output.copy();
        if (holder != null) holder.replaceOneWith(result);
        else if (loose != null) {
            if (input.getCount() == 1) loose.setItem(result);
            else {
                ItemStack left = input.copy();
                left.shrink(1);
                loose.setItem(left);
                Block.spawnAsEntity(world, at, result);
            }
        } else {
            slot.setStackInSlot(0, result);
            finished = true;
        }
        reset();
        if (world != null && Settings.sounds)
            world.playSound(
                    null,
                    pos,
                    Additions.SOUNDS.get("electric_charge"),
                    SoundCategory.BLOCKS,
                    .5f,
                    1);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound n) {
        super.writeToNBT(n);
        n.setInteger("Work", work);
        n.setBoolean("Done", finished);
        n.setTag("Coil", slot.serializeNBT());
        if (!previous.isEmpty()) n.setTag("Sample", previous.serializeNBT());
        return n;
    }

    @Override
    public void readFromNBT(NBTTagCompound n) {
        super.readFromNBT(n);
        if (n.hasKey("Coil")) slot.deserializeNBT(n.getCompoundTag("Coil"));
        previous = new ItemStack(n.getCompoundTag("Sample"));
        work = Math.max(0, n.getInteger("Work"));
        finished = n.getBoolean("Done");
    }
}
