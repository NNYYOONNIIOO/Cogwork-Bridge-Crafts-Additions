package com.cogwork.additions;

import com.cogwork.cogworkbridge.content.processing.burner.BlazeBurnerTileEntity;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.*;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.lang.ref.WeakReference;
import java.util.*;

/**
 * Keep the actual Cogwork burner and heat consumer checks. Persist the straw and tank in ForgeCaps.
 */
@Mod.EventBusSubscriber(modid = Additions.ID)
public final class Burner extends FluidTank implements ICapabilitySerializable<NBTTagCompound> {
    private static final Map<BlazeBurnerTileEntity, Burner> attached =
            Collections.synchronizedMap(new WeakHashMap<>());
    private final WeakReference<BlazeBurnerTileEntity> parent;
    private boolean upgraded;

    static boolean hasStraw(BlazeBurnerTileEntity te) {
        Burner b = attached.get(te);
        return b != null && b.upgraded;
    }

    Burner(BlazeBurnerTileEntity te) {
        super(Settings.tankSize);
        parent = new WeakReference<>(te);
        setCanDrain(false);
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<TileEntity> event) {
        if (event.getObject() instanceof BlazeBurnerTileEntity) {
            BlazeBurnerTileEntity te = (BlazeBurnerTileEntity) event.getObject();
            Burner burner = new Burner(te);
            attached.put(te, burner);
            event.addCapability(Additions.id("liquid_blaze_burner"), burner);
        }
    }

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.RightClickBlock e) {
        World w = e.getWorld();
        BlockPos pos = e.getPos();
        TileEntity te = w.getTileEntity(pos);
        if (!(te instanceof BlazeBurnerTileEntity) || !((BlazeBurnerTileEntity) te).isOccupied())
            return;
        Burner b = attached.get(te);
        if (b == null) return;
        EntityPlayer p = e.getEntityPlayer();
        ItemStack s = e.getItemStack();
        if (!p.canPlayerEdit(pos, e.getFace() == null ? EnumFacing.UP : e.getFace(), s)
                || !w.isBlockModifiable(p, pos)) return;
        if (!b.upgraded && s.getItem() == Additions.ITEMS.get("straw")) {
            if (!w.isRemote) {
                b.upgraded = true;
                if (!p.isCreative()) s.shrink(1);
                b.changed();
                w.notifyNeighborsOfStateChange(pos, w.getBlockState(pos).getBlock(), false);
                Device.message(p, "burner");
            }
        } else if (b.upgraded && s.isEmpty()) {
            if (!w.isRemote) Device.message(p, "tank", b.getFluidAmount(), b.getCapacity());
        } else if (b.upgraded && FluidUtil.getFluidContained(s) != null) {
            if (!w.isRemote) FluidUtil.interactWithFluidHandler(p, e.getHand(), b);
        } else return;
        e.setCanceled(true);
        e.setCancellationResult(EnumActionResult.SUCCESS);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void broken(BlockEvent.BreakEvent e) {
        TileEntity t = e.getWorld().getTileEntity(e.getPos());
        if (!(t instanceof BlazeBurnerTileEntity)) return;
        Burner b = attached.get(t);
        if (b != null && b.upgraded && !e.getPlayer().isCreative())
            Block.spawnAsEntity(e.getWorld(), e.getPos(), Additions.stack("straw"));
    }

    @SubscribeEvent
    public static void tick(TickEvent.WorldTickEvent e) {
        if (e.phase != TickEvent.Phase.END
                || e.world.isRemote
                || e.world.getTotalWorldTime() % 10 != 0) return;
        Burner[] list;
        synchronized (attached) {
            list = attached.values().toArray(new Burner[0]);
        }
        for (Burner b : list) if (b.upgraded && b.getFluidAmount() >= 100) b.burn(e.world);
    }

    private void burn(World w) {
        BlazeBurnerTileEntity te = parent.get();
        if (te == null
                || te.getWorld() != w
                || te.isInvalid()
                || !w.isBlockLoaded(te.getPos())
                || w.getTileEntity(te.getPos()) != te
                || !te.isOccupied()) return;
        String name = getFluid().getFluid().getName();
        int ticks = duration(name) / 10;
        if (ticks <= 0) return;
        NBTTagCompound data = te.writeToNBT(new NBTTagCompound());
        int current = data.getInteger("Fuel");
        boolean hot = high(name);
        if (data.getBoolean("CreativeFuel")
                || current + ticks > 10000
                || current > 0 && data.getBoolean("SpecialFuel") && !hot) return;
        drainInternal(100, true);
        // Refresh ForgeCaps after the debit so the tile cannot reload the previous tank contents.
        data = te.writeToNBT(new NBTTagCompound());
        data.setInteger("Fuel", (hot == data.getBoolean("SpecialFuel") ? current : 0) + ticks);
        data.setBoolean("SpecialFuel", hot);
        te.readFromNBT(data);
        changed();
        w.checkLight(te.getPos());
        w.notifyNeighborsOfStateChange(te.getPos(), te.getBlockType(), false);
    }

    static boolean high(String name) {
        return name.equals("bioethanol")
                || name.equals("biofuel")
                || name.equals("refined_fuel")
                || name.equals("blazing_blood");
    }

    static int duration(String name) {
        switch (name) {
            case "bioethanol":
            case "biofuel":
            case "biodiesel":
            case "diesel":
            case "gasoline":
            case "refined_fuel":
                return 24000;
            case "lava":
                return 20000;
            case "seed_oil":
            case "seed.oil":
            case "plantoil":
            case "creosote":
            case "tree_oil":
                return 4800;
            case "crude_oil":
            case "oil":
            case "heavy_oil":
            case "light_oil":
                return 9600;
            case "blazing_blood":
                return 6400;
            case "ethanol":
                return 8000;
            default:
                return 0;
        }
    }

    private void changed() {
        BlazeBurnerTileEntity te = parent.get();
        if (te == null || te.getWorld() == null) return;
        te.markDirty();
        World w = te.getWorld();
        IBlockState state = w.getBlockState(te.getPos());
        w.notifyBlockUpdate(te.getPos(), state, state, 3);
    }

    @Override
    protected void onContentsChanged() {
        changed();
    }

    @Override
    public boolean canFillFluidType(FluidStack f) {
        return upgraded && f != null && duration(f.getFluid().getName()) > 0;
    }

    @Override
    public boolean hasCapability(Capability<?> cap, EnumFacing f) {
        return upgraded && cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
    }

    @Override
    public <T> T getCapability(Capability<T> cap, EnumFacing f) {
        return hasCapability(cap, f)
                ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this)
                : null;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound n = new NBTTagCompound();
        n.setBoolean("Straw", upgraded);
        return writeToNBT(n);
    }

    @Override
    public void deserializeNBT(NBTTagCompound n) {
        upgraded = n.getBoolean("Straw");
        readFromNBT(n);
        if (getFluid() != null) {
            if (getFluidAmount() <= 0 || !canFillFluidType(getFluid())) setFluid(null);
            else getFluid().amount = Math.min(getCapacity(), getFluidAmount());
        }
    }
}
