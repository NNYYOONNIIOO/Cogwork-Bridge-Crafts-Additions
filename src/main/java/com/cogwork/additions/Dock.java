package com.cogwork.additions;

import com.cogwork.cogworkbridge.content.contraptions.bearing.*;
import com.cogwork.cogworkbridge.vendor.movingworld.common.chunk.mobilechunk.world.FakeWorld;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * Dock through a real moving bearing's local tile, or two fixed interfaces one/two blocks apart.
 */
final class Dock {
    private static GridTile match(GridTile t) {
        EnumFacing f = t.facing();
        World world = t.getWorld();
        BlockPos p = t.getPos();
        for (int i = 1; i <= 3; i++) {
            BlockPos next = p.offset(f, i);
            if (!world.isBlockLoaded(next)) return null;
            TileEntity other = world.getTileEntity(next);
            if (i > 1
                    && other instanceof GridTile
                    && ((GridTile) other).kind == Kind.PORTABLE_ENERGY_INTERFACE
                    && ((GridTile) other).facing() == f.getOpposite())
                return world.isBlockPowered(next) ? null : (GridTile) other;
            if (!world.isAirBlock(next)) break;
        }
        for (BearingContraptionEntity e :
                world.getEntitiesWithinAABB(
                        BearingContraptionEntity.class, new AxisAlignedBB(p).grow(4))) {
            if (!e.isEntityAlive()
                    || e.getContraption() == null
                    || e.isActorDisabled(t.getBlockType())) continue;
            for (BearingContraption.Snapshot snap : e.getContraption().blocks().values()) {
                if (snap.state().getBlock() != t.getBlockType()) continue;
                BlockPos local = e.localPos(snap);
                Vec3d normal = e.localFacingVectorToWorld(snap.state().getValue(Device.FACE));
                if (normal.dotProduct(new Vec3d(f.getDirectionVec())) > -.875) continue;
                BlockPos contact =
                        new BlockPos(e.localBlockCenterToWorld(local).add(normal.scale(1.85)));
                if (!contact.equals(p) && !contact.offset(f.getOpposite()).equals(p)) continue;
                World carried = e.getContraptionLocalWorld();
                if (carried == null) continue;
                TileEntity other = carried.getTileEntity(local);
                if (other instanceof GridTile
                        && ((GridTile) other).kind == Kind.PORTABLE_ENERGY_INTERFACE)
                    return (GridTile) other;
            }
        }
        return null;
    }

    static void tick(GridTile t) {
        boolean mobile =
                t.getWorld() instanceof FakeWorld || t.getWorld() instanceof ContraptionWorld;
        IEnergyStorage back =
                BaseTile.energy(BaseTile.neighbour(t, t.facing().getOpposite()), t.facing());
        if (back != null && back.canExtract() && !back.canReceive())
            Power.send(back, t.power, Settings.interfaceRate);
        else if (back != null && back.canReceive())
            Power.send(t.power, back, Settings.interfaceRate);
        if (mobile) return;
        GridTile peer = t.getWorld().isBlockPowered(t.getPos()) ? null : match(t);
        t.light(peer != null);
        if (peer == null) return;
        int diff = t.power.getEnergyStored() - peer.power.getEnergyStored();
        if (diff > 0)
            Power.send(t.power, peer.power, Math.min(Settings.interfaceRate, (diff + 1) / 2));
        if (diff < 0)
            Power.send(peer.power, t.power, Math.min(Settings.interfaceRate, (-diff + 1) / 2));
    }
}
