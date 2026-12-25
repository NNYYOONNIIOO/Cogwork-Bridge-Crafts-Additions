package com.cogwork.additions;

import static com.cogwork.additions.Additions.*;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.init.Items;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.*;
import net.minecraftforge.registries.IForgeRegistry;

import java.util.*;

@Mod.EventBusSubscriber(modid = ID)
public final class Liquids {
    static final Map<String, Fluid> liquids = new LinkedHashMap<>();

    static void registerBlocks(IForgeRegistry<Block> registry) {
        for (String key : new String[] {"seed_oil", "bioethanol"}) {
            if (!FluidRegistry.isFluidRegistered(key)) {
                FluidRegistry.registerFluid(
                        new Fluid(key, id("fluid/" + key + "_still"), id("fluid/" + key + "_flow"))
                                .setDensity(key.equals("seed_oil") ? 900 : 790)
                                .setViscosity(key.equals("seed_oil") ? 1800 : 800));
            }
            Fluid f = FluidRegistry.getFluid(key);
            liquids.put(key, f);
            if (f.getBlock() == null) {
                Block b =
                        new BlockFluidClassic(f, Material.WATER)
                                .setRegistryName(id(key))
                                .setTranslationKey(ID + "." + key);
                registry.register(b);
            }
        }
    }

    static void registerBuckets() {
        liquids.forEach((name, f) -> ITEMS.put(name + "_bucket", new Bucket(f)));
    }

    static class Bucket extends ItemBucket {
        private final Fluid fluid;

        Bucket(Fluid f) {
            super(f.getBlock());
            fluid = f;
            setContainerItem(Items.BUCKET);
            setMaxStackSize(1);
        }

        @Override
        public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound tag) {
            return new FluidBucketWrapper(stack) {
                @Override
                public FluidStack getFluid() {
                    return container.getItem() == Bucket.this ? new FluidStack(fluid, 1000) : null;
                }

                @Override
                protected void setFluid(FluidStack s) {
                    if (s == null) container = new ItemStack(Items.BUCKET);
                    else super.setFluid(s);
                }
            };
        }
    }

    @SubscribeEvent
    public static void fill(FillBucketEvent e) {
        if (e.getTarget() == null
                || e.getTarget().typeOfHit != RayTraceResult.Type.BLOCK
                || e.getEmptyBucket().getItem() != Items.BUCKET) return;
        World w = e.getWorld();
        BlockPos pos = e.getTarget().getBlockPos();
        if (!w.isBlockModifiable(e.getEntityPlayer(), pos)
                || !e.getEntityPlayer()
                        .canPlayerEdit(pos, e.getTarget().sideHit, e.getEmptyBucket())) return;
        Block b = w.getBlockState(pos).getBlock();
        if (!(b instanceof IFluidBlock)) return;
        IFluidBlock fb = (IFluidBlock) b;
        FluidStack f = fb.drain(w, pos, false);
        if (f != null && f.amount == 1000 && liquids.containsValue(f.getFluid())) {
            if (!w.isRemote) fb.drain(w, pos, true);
            e.setFilledBucket(stack(f.getFluid().getName() + "_bucket"));
            e.setResult(Event.Result.ALLOW);
        }
    }
}
