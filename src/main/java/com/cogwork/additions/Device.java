package com.cogwork.additions;

import com.cogwork.cogworkbridge.content.processing.AssemblyOperatorItemBlock;
import com.cogwork.cogworkbridge.kinetic.KineticBlock;

import net.minecraft.block.*;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.*;
import net.minecraft.block.state.*;
import net.minecraft.entity.*;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.*;
import net.minecraftforge.energy.*;

class Device extends KineticBlock {
    static final PropertyDirection FACE = PropertyDirection.create("facing");
    static final PropertyBool LIT = PropertyBool.create("powered");
    static final PropertyInteger MODE = PropertyInteger.create("mode", 0, 2);
    final Kind kind;

    Device(Kind kind) {
        super(Material.IRON);
        this.kind = kind;
        setHardness(2);
        setResistance(6);
        setSoundType(SoundType.METAL);
        setDefaultState(
                getDefaultState().withProperty(FACE, EnumFacing.NORTH).withProperty(LIT, false));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACE, LIT);
    }

    static final class Accumulator extends Device {
        static final PropertyBool TOP = PropertyBool.create("top"),
                BOTTOM = PropertyBool.create("bottom");

        Accumulator() {
            super(Kind.MODULAR_ACCUMULATOR);
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACE, LIT, TOP, BOTTOM);
        }

        @Override
        public IBlockState getActualState(IBlockState state, IBlockAccess w, BlockPos p) {
            return state.withProperty(TOP, w.getBlockState(p.up()).getBlock() != this)
                    .withProperty(BOTTOM, w.getBlockState(p.down()).getBlock() != this);
        }
    }

    static final class Relay extends Device {
        static final PropertyBool WALL = PropertyBool.create("vertical");

        Relay() {
            super(Kind.REDSTONE_RELAY);
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACE, LIT, WALL);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return super.getMetaFromState(state) + (state.getValue(WALL) ? 8 : 0);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return super.getStateFromMeta(meta & 7).withProperty(WALL, (meta & 8) != 0);
        }

        @Override
        public IBlockState getStateForPlacement(
                World w,
                BlockPos p,
                EnumFacing side,
                float x,
                float y,
                float z,
                int meta,
                EntityLivingBase e) {
            boolean wall = side.getAxis().isHorizontal();
            EnumFacing direction = e.getHorizontalFacing();
            EnumFacing face =
                    wall
                            ? side.getOpposite()
                            : e.isSneaking() ? direction.rotateYCCW() : direction.rotateY();
            return getDefaultState().withProperty(FACE, face).withProperty(WALL, wall);
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess w, BlockPos p) {
            if (!state.getValue(WALL)) return new AxisAlignedBB(0, 0, 0, 1, 7d / 16, 1);
            EnumFacing f = state.getValue(FACE);
            switch (f) {
                case NORTH:
                    return new AxisAlignedBB(0, 0, 0, 1, 1, 7d / 16);
                case SOUTH:
                    return new AxisAlignedBB(0, 0, 9d / 16, 1, 1, 1);
                case WEST:
                    return new AxisAlignedBB(0, 0, 0, 7d / 16, 1, 1);
                default:
                    return new AxisAlignedBB(9d / 16, 0, 0, 1, 1, 1);
            }
        }

        static Vec3d socket(EnumFacing face, boolean wall, int port) {
            EnumFacing dir = wall ? face.rotateYCCW() : face;
            double d = (port == 1 ? 5 : -5) / 16d;
            return new Vec3d(
                    .5 + dir.getXOffset() * d + (wall ? face.getXOffset() / 16d : 0),
                    wall ? .5 : 7d / 16,
                    .5 + dir.getZOffset() * d + (wall ? face.getZOffset() / 16d : 0));
        }

        static int terminal(EnumFacing face, boolean wall, double x, double z) {
            EnumFacing dir = wall ? face.rotateYCCW() : face;
            return (x - .5) * dir.getXOffset() + (z - .5) * dir.getZOffset() > 0 ? 1 : 0;
        }
    }

    static final class Connector extends Device {
        Connector(Kind kind) {
            super(kind);
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACE, LIT, MODE);
        }
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState s) {
        return kind == Kind.ROTOR
                ? EnumBlockRenderType.ENTITYBLOCK_ANIMATED
                : EnumBlockRenderType.MODEL;
    }

    @Override
    public boolean hasAxis() {
        return false;
    }

    @Override
    public EnumFacing.Axis getAxis(IBlockState s) {
        return s.getValue(FACE).getAxis();
    }

    @Override
    public EnumFacing getShaftFacing(World w, BlockPos p, IBlockState s) {
        return kind == Kind.ELECTRIC_MOTOR ? s.getValue(FACE) : null;
    }

    @Override
    public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing f) {
        EnumFacing single = getShaftFacing(w, p, s);
        return single != null ? f == single : kind.kinetic() && f.getAxis() == getAxis(s);
    }

    public int getMetaFromState(IBlockState s) {
        return s.getValue(FACE).getIndex();
    }

    public IBlockState getStateFromMeta(int m) {
        return getDefaultState().withProperty(FACE, EnumFacing.byIndex(m % 6));
    }

    @Override
    public IBlockState withRotation(IBlockState s, Rotation rot) {
        return s.withProperty(FACE, rot.rotate(s.getValue(FACE)));
    }

    @Override
    public IBlockState withMirror(IBlockState s, Mirror mirror) {
        return s.withProperty(FACE, mirror.mirror(s.getValue(FACE)));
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
        EnumFacing face = f;
        if (kind.kinetic()) {
            EnumFacing preferred = e.isSneaking() ? null : getPreferredShaftFacing(w, p);
            face = preferred != null ? preferred : getPlacementFacing(e, !e.isSneaking());
        } else if (kind == Kind.PORTABLE_ENERGY_INTERFACE
                || kind == Kind.ELECTRIC_PUMP
                || kind == Kind.DIGITAL_ADAPTER) {
            face = getPlacementFacing(e, !e.isSneaking());
        } else if (kind == Kind.TESLA_COIL) {
            // FACE points away from the work area two blocks below a suspended coil.
            if (AssemblyOperatorItemBlock.isRedirectedPlacement()) face = EnumFacing.UP;
            else face = e.isSneaking() ? f : f.getOpposite();
        }
        if (kind.horizontal() && (face.getAxis().isVertical() || kind == Kind.REDSTONE_RELAY))
            face = e.getHorizontalFacing();
        return getDefaultState().withProperty(FACE, face);
    }

    @Override
    public void onBlockPlacedBy(
            World w, BlockPos p, IBlockState s, EntityLivingBase e, ItemStack stack) {
        if (!w.isRemote && kind.connector() && w.getTileEntity(p) instanceof GridTile)
            ((GridTile) w.getTileEntity(p)).detect();
    }

    @Override
    public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
        if (!kind.node() && kind != Kind.TESLA_COIL && kind != Kind.PORTABLE_ENERGY_INTERFACE)
            return s;
        TileEntity te = w.getTileEntity(p);
        if (te instanceof GridTile) {
            GridTile node = (GridTile) te;
            if (kind.connector()) s = s.withProperty(MODE, node.mode);
            return s.withProperty(LIT, node.lit);
        }
        return te instanceof Coil ? s.withProperty(LIT, ((Coil) te).lit) : s;
    }

    @Override
    public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) {
        if (s.getBlock() != this || kind != Kind.SMALL_LIGHT_CONNECTOR && kind != Kind.TESLA_COIL)
            return 0;
        return getActualState(s, w, p).getValue(LIT) ? (kind == Kind.TESLA_COIL ? 10 : 15) : 0;
    }

    @Override
    public TileEntity createNewTileEntity(World w, int meta) {
        if (kind.kinetic()) return new DriveTile(kind);
        if (kind == Kind.TESLA_COIL) return new Coil();
        if (kind == Kind.ELECTRIC_PUMP) return new Pump();
        return new GridTile(kind);
    }

    @Override
    public boolean isOpaqueCube(IBlockState s) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState s) {
        return false;
    }

    @Override
    public BlockRenderLayer getRenderLayer() {
        return BlockRenderLayer.CUTOUT_MIPPED;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
        if (kind.connector()) {
            EnumFacing f = s.getValue(FACE);
            double width = kind == Kind.CONNECTOR ? 2d / 16 : 3d / 16;
            double depth =
                    (kind == Kind.LARGE_CONNECTOR ? 7 : kind == Kind.SMALL_LIGHT_CONNECTOR ? 10 : 5)
                            / 32d;
            double dx = f.getAxis() == EnumFacing.Axis.X ? depth : width;
            double dy = f.getAxis() == EnumFacing.Axis.Y ? depth : width;
            double dz = f.getAxis() == EnumFacing.Axis.Z ? depth : width;
            return new AxisAlignedBB(.5 - dx, .5 - dy, .5 - dz, .5 + dx, .5 + dy, .5 + dz)
                    .offset(
                            (depth - .5) * f.getXOffset(),
                            (depth - .5) * f.getYOffset(),
                            (depth - .5) * f.getZOffset());
        }
        return FULL_BLOCK_AABB;
    }

    @Override
    public boolean canConnectRedstone(
            IBlockState state, IBlockAccess w, BlockPos p, EnumFacing side) {
        return kind.motor()
                || kind == Kind.REDSTONE_RELAY
                || kind == Kind.ELECTRIC_PUMP
                || kind == Kind.TESLA_COIL
                || kind == Kind.PORTABLE_ENERGY_INTERFACE;
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState s) {
        return true;
    }

    @Override
    public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof GridTile) return ((GridTile) t).signal();
        IEnergyStorage fe = t == null ? null : t.getCapability(CapabilityEnergy.ENERGY, null);
        return ratio(fe);
    }

    static int ratio(IEnergyStorage fe) {
        return fe == null || fe.getMaxEnergyStored() <= 0
                ? 0
                : MathHelper.clamp(
                        (int) Math.ceil(15d * fe.getEnergyStored() / fe.getMaxEnergyStored()),
                        0,
                        15);
    }

    static void message(EntityPlayer player, String key, Object... args) {
        player.sendStatusMessage(
                new TextComponentTranslation(Additions.ID + "." + key, args), true);
    }

    static void energyInfo(EntityPlayer user, IEnergyStorage fe, int rpm) {
        if (fe != null) message(user, "status", fe.getEnergyStored(), fe.getMaxEnergyStored(), rpm);
    }

    static boolean battery(EntityPlayer player, ItemStack stack, IEnergyStorage device) {
        if (device == null || stack.getItem() != Additions.ITEMS.get("capacitor")) return false;
        IEnergyStorage cell = stack.getCapability(CapabilityEnergy.ENERGY, null);
        if (cell == null) return false;
        boolean charge = player.isSneaking() || !device.canReceive() || cell.getEnergyStored() == 0;
        int moved =
                charge
                        ? Power.send(device, cell, Settings.capRate)
                        : Power.send(cell, device, Settings.capRate);
        message(player, "transfer", moved, cell.getEnergyStored(), cell.getMaxEnergyStored());
        return true;
    }

    @Override
    public boolean onBlockActivated(
            World w,
            BlockPos p,
            IBlockState state,
            EntityPlayer user,
            EnumHand h,
            EnumFacing side,
            float x,
            float y,
            float z) {
        ItemStack held = user.getHeldItem(h);
        if (held.getItem() instanceof Spool) return false;
        TileEntity te = w.getTileEntity(p);
        if (te == null) return false;
        if (te instanceof DriveTile && kind == Kind.ROLLING_MILL) {
            DriveTile mill = (DriveTile) te;
            if (!held.isEmpty()
                    && mill.mill.insertItem(0, held, true).getCount() >= held.getCount())
                return false;
            return w.isRemote || mill.interact(user, held);
        }
        boolean wrench = Control.wrench(held);
        boolean capacitor = held.getItem() == Additions.ITEMS.get("capacitor");
        if (te instanceof Coil
                && !held.isEmpty()
                && !wrench
                && (!capacitor
                        || Materials.Capacitor.energy(held) == 0
                        || Recipes.charge(held) != null)) {
            Coil coil = (Coil) te;
            return coil.accepts(held) && (w.isRemote || coil.insert(user, held));
        }
        IEnergyStorage fe = te.getCapability(CapabilityEnergy.ENERGY, null);
        if (capacitor && fe != null) return w.isRemote || battery(user, held, fe);
        if (!held.isEmpty() && !wrench) return false;
        if (w.isRemote) return true;
        if (te instanceof Coil && held.isEmpty() && ((Coil) te).take(user)) return true;
        boolean change = user.isSneaking() || wrench;
        if (te instanceof GridTile) return ((GridTile) te).interact(user, change);
        if (change
                && (kind.motor() || kind == Kind.ELECTRIC_PUMP)
                && te instanceof Control.Adjustable)
            ((Control.Adjustable) te).adjust(user, side, 0);
        int speed =
                te instanceof DriveTile
                        ? ((DriveTile) te).displaySpeed()
                        : te instanceof Pump ? ((Pump) te).rpm : 0;
        if (fe != null) energyInfo(user, fe, speed);
        else message(user, "speed", speed);
        return true;
    }

    @Override
    public void onEntityCollision(World w, BlockPos p, IBlockState s, Entity e) {
        if (!w.isRemote
                && kind == Kind.ROLLING_MILL
                && e instanceof EntityItem
                && w.getTileEntity(p) instanceof DriveTile)
            ((DriveTile) w.getTileEntity(p)).collect((EntityItem) e);
    }

    @Override
    public void breakBlock(World w, BlockPos p, IBlockState s) {
        if (!w.isRemote) {
            TileEntity t = w.getTileEntity(p);
            if (t instanceof GridTile) ((GridTile) t).disconnectAll();
            if (t instanceof DriveTile) ((DriveTile) t).drop();
            if (t instanceof Coil) ((Coil) t).drop();

            if (kind == Kind.ROTOR)
                for (int i = 0; i < 8; i++) {
                    BlockPos at = p.add(Special.Stator.offset(getAxis(s), i));
                    if (!w.isBlockLoaded(at)) continue;
                    IBlockState other = w.getBlockState(at);
                    if (other.getBlock() instanceof Special.Stator
                            && other.getValue(Special.Stator.AXIS) == getAxis(s)
                            && Special.Stator.index(w, at, getAxis(s)) < 0)
                        w.destroyBlock(at, true);
                }
        }
        super.breakBlock(w, p, s);
        w.removeTileEntity(p);
    }
}
