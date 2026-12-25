package com.cogwork.additions;

import static com.cogwork.additions.Additions.*;

import com.cogwork.cogworkbridge.content.equipment.SandPaperItem;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.*;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.oredict.OreDictionary;

import java.util.List;

final class Materials {
    static void ores() {
        for (String m : new String[] {"copper", "iron", "gold", "electrum", "brass"}) {
            String metal = Character.toUpperCase(m.charAt(0)) + m.substring(1);
            OreDictionary.registerOre("stick" + metal, ITEMS.get(m + "_rod"));
            OreDictionary.registerOre("rod" + metal, ITEMS.get(m + "_rod"));
            if (!m.equals("brass"))
                OreDictionary.registerOre("wire" + metal, ITEMS.get(m + "_wire"));
        }
        for (String name : new String[] {"ingot", "nugget", "block"})
            OreDictionary.registerOre(name + "Electrum", ITEMS.get("electrum_" + name));
        OreDictionary.registerOre("plateElectrum", ITEMS.get("electrum_sheet"));
        OreDictionary.registerOre("plateZinc", ITEMS.get("zinc_sheet"));
        OreDictionary.registerOre("dustDiamond", ITEMS.get("diamond_grit"));
        OreDictionary.registerOre("rodLargeConnector", ITEMS.get("gold_rod"));
        OreDictionary.registerOre("rodLargeConnector", ITEMS.get("electrum_rod"));
    }

    static class Part extends Item {
        final String name;

        Part(String name) {
            this.name = name;
            if (name.equals("straw") || name.equals("biomass")) setMaxStackSize(16);
        }

        @Override
        public int getItemBurnTime(ItemStack s) {
            return name.equals("biomass_pellet") ? 6400 : -1;
        }
    }

    static final class Capacitor extends Item {
        Capacitor() {
            setMaxStackSize(16);
        }

        @Override
        public boolean doesSneakBypassUse(
                ItemStack stack,
                net.minecraft.world.IBlockAccess w,
                net.minecraft.util.math.BlockPos pos,
                EntityPlayer player) {
            net.minecraft.tileentity.TileEntity tile = w.getTileEntity(pos);
            return tile instanceof BaseTile
                    || tile instanceof DriveTile
                    || tile instanceof Servo.Tile;
        }

        static ItemStack chargedStack() {
            ItemStack full = stack("capacitor");
            new Cell(full).put(Settings.capacitor);
            return full;
        }

        static int energy(ItemStack s) {
            return s.hasTagCompound()
                    ? Math.max(0, Math.min(Settings.capacitor, s.getTagCompound().getInteger("FE")))
                    : 0;
        }

        @Override
        public int getItemStackLimit(ItemStack s) {
            return energy(s) > 0 ? 1 : 16;
        }

        @Override
        public boolean showDurabilityBar(ItemStack s) {
            return energy(s) > 0;
        }

        @Override
        public double getDurabilityForDisplay(ItemStack s) {
            return 1 - energy(s) / (double) Settings.capacitor;
        }

        @Override
        public int getRGBDurabilityForDisplay(ItemStack s) {
            return 0x00BFFF;
        }

        @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
        @Override
        public void addInformation(ItemStack s, World world, List<String> tip, ITooltipFlag flag) {
            tip.add(energy(s) + " / " + Settings.capacitor + " FE");
        }

        @Override
        public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound nbt) {
            return new Cell(s);
        }

        static final class Cell implements IEnergyStorage, ICapabilityProvider {
            final ItemStack stack;

            Cell(ItemStack s) {
                stack = s;
            }

            public boolean hasCapability(Capability<?> cap, EnumFacing side) {
                return cap == CapabilityEnergy.ENERGY;
            }

            public <T> T getCapability(Capability<T> cap, EnumFacing side) {
                return hasCapability(cap, side) ? CapabilityEnergy.ENERGY.cast(this) : null;
            }

            public int getEnergyStored() {
                return energy(stack);
            }

            public int getMaxEnergyStored() {
                return Settings.capacitor;
            }

            public boolean canReceive() {
                return stack.getCount() == 1;
            }

            public boolean canExtract() {
                return stack.getCount() == 1;
            }

            private void put(int amount) {
                NBTTagCompound tag =
                        stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
                if (amount > 0) tag.setInteger("FE", amount);
                else tag.removeTag("FE");
                stack.setTagCompound(tag.isEmpty() ? null : tag);
            }

            public int receiveEnergy(int n, boolean test) {
                if (!canReceive() || n <= 0) return 0;
                int a = Math.min(n, Math.min(Settings.capRate, Settings.capacitor - energy(stack)));
                if (!test && a > 0) put(energy(stack) + a);
                return a;
            }

            public int extractEnergy(int n, boolean test) {
                if (!canExtract() || n <= 0) return 0;
                int a = Math.min(n, Math.min(Settings.capRate, energy(stack)));
                if (!test && a > 0) put(energy(stack) - a);
                return a;
            }
        }
    }

    static final class Amulet extends Item {
        Amulet() {
            setMaxStackSize(1);
        }

        @Override
        public void onUpdate(ItemStack s, World w, Entity e, int slot, boolean selected) {
            if (w.isRemote || !(e instanceof EntityPlayer) || Settings.amuletRate == 0) return;
            EntityPlayer p = (EntityPlayer) e;
            if (p.getHeldItemMainhand() != s && p.getHeldItemOffhand() != s) return;
            ItemStack other =
                    p.getHeldItemMainhand() == s ? p.getHeldItemOffhand() : p.getHeldItemMainhand();
            IEnergyStorage dst = other.getCapability(CapabilityEnergy.ENERGY, null);
            if (dst != null
                    && w.rand.nextInt(300) == 0
                    && dst.receiveEnergy(Settings.amuletRate * 300, false) > 0) {
                if (Settings.amuletShock) p.addPotionEffect(new PotionEffect(SHOCK, 40));
                if (Settings.sounds)
                    w.playSound(
                            null,
                            p.getPosition(),
                            SOUNDS.get("little_zap"),
                            SoundCategory.PLAYERS,
                            .5f,
                            1);
            }
        }
    }

    static final class Grit extends Item {
        Grit() {
            setMaxStackSize(1);
            setMaxDamage(Settings.gritUses);
        }

        @Override
        public EnumAction getItemUseAction(ItemStack stack) {
            return EnumAction.EAT;
        }

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return 32;
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand h) {
            ItemStack input =
                    p.getHeldItem(h == EnumHand.MAIN_HAND ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND);
            if (SandPaperItem.polish(input).isEmpty())
                return new ActionResult<>(EnumActionResult.PASS, p.getHeldItem(h));
            p.setActiveHand(h);
            return new ActionResult<>(EnumActionResult.SUCCESS, p.getHeldItem(h));
        }

        @Override
        public ItemStack onItemUseFinish(ItemStack s, World w, EntityLivingBase user) {
            if (!w.isRemote && user instanceof EntityPlayer) {
                EntityPlayer p = (EntityPlayer) user;
                ItemStack in =
                        p.getHeldItemMainhand() == s
                                ? p.getHeldItemOffhand()
                                : p.getHeldItemMainhand();
                ItemStack out = SandPaperItem.polish(in);
                if (!out.isEmpty()) {
                    if (!p.isCreative() && !SandPaperItem.reusesInput(in)) in.shrink(1);
                    ItemHandlerHelper.giveItemToPlayer(p, out);
                    s.damageItem(1, p);
                }
            }
            return s;
        }
    }
}
