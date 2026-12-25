package com.cogwork.additions;

import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.*;
import net.minecraft.block.state.*;
import net.minecraft.entity.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.*;

import javax.annotation.Nullable;

final class Special {
    static final class Solid extends Block {
        Solid(Kind k) {
            super(k == Kind.ELECTRUM_BLOCK ? Material.IRON : Material.GRASS);
            boolean metal = k == Kind.ELECTRUM_BLOCK;
            setHardness(metal ? 3 : .5f);
            setSoundType(metal ? SoundType.METAL : SoundType.PLANT);
            if (metal) setHarvestLevel("pickaxe", 1);
        }
    }

    static final class Cake extends BlockCake {
        Cake(Kind k) {
            setHardness(.5f);
            setSoundType(SoundType.CLOTH);
        }

        @Override
        public boolean onBlockActivated(
                World w,
                BlockPos p,
                IBlockState s,
                EntityPlayer user,
                EnumHand hand,
                EnumFacing side,
                float x,
                float y,
                float z) {
            if (!user.canEat(false)) return false;
            if (!w.isRemote) {
                user.getFoodStats().addStats(3, .3f);
                int bites = s.getValue(BITES);
                if (bites >= 6) w.setBlockToAir(p);
                else w.setBlockState(p, s.withProperty(BITES, bites + 1), 3);
            }
            return true;
        }

        @Override
        public ItemStack getItem(World w, BlockPos p, IBlockState s) {
            return new ItemStack(this);
        }
    }

    static final class Wire extends Block {
        static final PropertyDirection FACE =
                PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
        static final PropertyBool VERTICAL = PropertyBool.create("vertical");

        Wire() {
            super(Material.WEB);
            setHardness(4);
            setSoundType(SoundType.METAL);
            setHarvestLevel("pickaxe", 0);
        }

        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACE, VERTICAL);
        }

        public IBlockState getStateFromMeta(int m) {
            return getDefaultState()
                    .withProperty(FACE, EnumFacing.byHorizontalIndex(m & 3))
                    .withProperty(VERTICAL, (m & 4) != 0);
        }

        public int getMetaFromState(IBlockState s) {
            return s.getValue(FACE).getHorizontalIndex() + (s.getValue(VERTICAL) ? 4 : 0);
        }

        @Override
        public IBlockState getStateForPlacement(
                World w,
                BlockPos p,
                EnumFacing f,
                float x,
                float y,
                float z,
                int meta,
                EntityLivingBase e) {
            return getDefaultState()
                    .withProperty(FACE, e.getHorizontalFacing())
                    .withProperty(VERTICAL, e.isSneaking());
        }

        @Override
        public boolean isFullCube(IBlockState s) {
            return false;
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) {
            return false;
        }

        @Override
        public BlockRenderLayer getRenderLayer() {
            return BlockRenderLayer.CUTOUT;
        }

        @Nullable
        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            return NULL_AABB;
        }

        @Override
        public void onEntityCollision(World w, BlockPos p, IBlockState s, Entity e) {
            if (!w.isRemote
                    && e instanceof EntityLivingBase
                    && (e.posX != e.prevPosX || e.posY != e.prevPosY || e.posZ != e.prevPosZ))
                e.attackEntityFrom(DamageSource.CACTUS, Settings.wireDamage);
            e.setInWeb();
        }
    }

    /** Store the axis, derive the remaining 8-way ring state from nearby rotors. */
    static final class Stator extends Block {
        static final PropertyEnum<EnumFacing.Axis> AXIS =
                PropertyEnum.create("axis", EnumFacing.Axis.class);
        static final PropertyInteger RING = PropertyInteger.create("ring", 0, 7);

        Stator() {
            super(Material.IRON);
            setHardness(2);
            setSoundType(SoundType.METAL);
        }

        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, AXIS, RING);
        }

        public IBlockState getStateFromMeta(int m) {
            return getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[m % 3]);
        }

        public int getMetaFromState(IBlockState s) {
            return s.getValue(AXIS).ordinal();
        }

        static BlockPos offset(EnumFacing.Axis axis, int i) {
            int x = new int[] {0, 1, 1, 1, 0, -1, -1, -1}[i],
                    y = new int[] {-1, -1, 0, 1, 1, 1, 0, -1}[i];
            return axis == EnumFacing.Axis.Z
                    ? new BlockPos(x, y, 0)
                    : axis == EnumFacing.Axis.X ? new BlockPos(0, y, x) : new BlockPos(x, 0, -y);
        }

        static int index(IBlockAccess w, BlockPos p, EnumFacing.Axis a) {
            for (int i = 0; i < 8; i++) {
                BlockPos r = p.subtract(offset(a, i));
                if (w instanceof World && !((World) w).isBlockLoaded(r)) continue;
                IBlockState s = w.getBlockState(r);
                if (s.getBlock() == Additions.BLOCKS.get("rotor")
                        && s.getValue(Device.FACE).getAxis() == a) return i;
            }
            return -1;
        }

        @Override
        public boolean canPlaceBlockAt(World w, BlockPos p) {
            if (!super.canPlaceBlockAt(w, p)) return false;
            for (EnumFacing.Axis a : EnumFacing.Axis.values()) if (index(w, p, a) >= 0) return true;
            return false;
        }

        @Override
        public IBlockState getStateForPlacement(
                World w,
                BlockPos p,
                EnumFacing f,
                float x,
                float y,
                float z,
                int meta,
                EntityLivingBase e) {
            for (EnumFacing.Axis a : EnumFacing.Axis.values())
                if (index(w, p, a) >= 0) return getDefaultState().withProperty(AXIS, a);
            return getDefaultState();
        }

        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.withProperty(RING, Math.max(0, index(w, p, s.getValue(AXIS))));
        }

        @Override
        public boolean isFullCube(IBlockState s) {
            return false;
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) {
            return false;
        }

        @Override
        public BlockRenderLayer getRenderLayer() {
            return BlockRenderLayer.CUTOUT;
        }
    }
}
