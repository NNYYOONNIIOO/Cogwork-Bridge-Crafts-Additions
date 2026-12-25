package com.cogwork.additions;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemHandlerHelper;

final class Spool extends Item {
    final WireType wire;

    Spool(WireType wire) {
        this.wire = wire;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand h) {
        ItemStack s = p.getHeldItem(h);
        if (p.isSneaking() && s.getSubCompound("Link") != null) {
            if (!w.isRemote) {
                s.removeSubCompound("Link");
                Device.message(p, "cancelled");
            }
            return new ActionResult<>(EnumActionResult.SUCCESS, s);
        }
        return new ActionResult<>(EnumActionResult.PASS, s);
    }

    @Override
    public EnumActionResult onItemUseFirst(
            EntityPlayer p,
            World w,
            BlockPos pos,
            EnumFacing side,
            float x,
            float y,
            float z,
            EnumHand h) {
        GridTile node = GridTile.node(w, pos);
        if (node == null) return EnumActionResult.PASS;
        if (w.isRemote) return EnumActionResult.SUCCESS;
        ItemStack s = p.getHeldItem(h);
        if (!w.isBlockModifiable(p, pos) || !p.canPlayerEdit(pos, side, s))
            return EnumActionResult.FAIL;
        int port = node.portAt(x, z);
        NBTTagCompound tag = s.getSubCompound("Link");
        if (tag == null) {
            NBTTagCompound first = s.getOrCreateSubCompound("Link");
            first.setInteger("Dim", p.dimension);
            first.setLong("Pos", pos.toLong());
            first.setInteger("Port", port);
            Device.message(
                    p,
                    node.kind == Kind.REDSTONE_RELAY
                            ? (port == 0 ? "startIn" : "startOut")
                            : "start",
                    pos.getX(),
                    pos.getY(),
                    pos.getZ());
            return EnumActionResult.SUCCESS;
        }
        BlockPos other = BlockPos.fromLong(tag.getLong("Pos"));
        int firstPort = tag.getInteger("Port");
        int dimension = tag.getInteger("Dim");
        s.removeSubCompound("Link");
        GridTile start =
                dimension == p.dimension && pos.distanceSq(other) <= 1024
                        ? GridTile.node(w, other)
                        : null;
        WireType returned = null;
        String result;
        if (start == null || !p.canPlayerEdit(other, side, s) || !w.isBlockModifiable(p, other))
            result = "unavailable";
        else if (start == node) result = "cancelled";
        else if (wire == null) {
            returned = start.unlink(node);
            result = returned == null ? "missing" : "removed";
        } else result = start.connect(node, firstPort, port, wire);
        if (!p.isCreative() && (returned != null || "linked".equals(result))) {
            s.shrink(1);
            ItemHandlerHelper.giveItemToPlayer(
                    p, Additions.stack(returned == null ? "spool" : returned.spool()));
        }
        Device.message(p, result);
        return EnumActionResult.SUCCESS;
    }
}
