package com.cogwork.additions;

import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.*;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.relauncher.Side;

public final class Control implements IMessage {
    interface Adjustable {
        void adjust(EntityPlayer player, EnumFacing side, int delta);
    }

    static SimpleNetworkWrapper channel;
    private BlockPos pos;
    private int dimension, face, delta;

    public Control() {}

    Control(int dimension, BlockPos pos, EnumFacing face, int delta) {
        this.dimension = dimension;
        this.pos = pos;
        this.face = face.ordinal();
        this.delta = delta;
    }

    static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("cog_craft_add");
        channel.registerMessage(Handler.class, Control.class, 0, Side.SERVER);
        channel.registerMessage(Inspection.Handler.class, Inspection.class, 1, Side.CLIENT);
    }

    static boolean wrench(ItemStack s) {
        return !s.isEmpty()
                && new ResourceLocation("cogworkbridge", "wrench")
                        .equals(s.getItem().getRegistryName());
    }

    static int step(int rpm, int delta, boolean signed) {
        if (delta == 0)
            return signed
                    ? (rpm == 0 ? 32 : -rpm)
                    : (rpm == 0 ? 32 : rpm >= 256 ? 0 : Math.min(256, rpm * 2));
        return MathHelper.clamp(rpm + delta, signed ? -256 : 0, 256);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dimension = buf.readInt();
        pos = BlockPos.fromLong(buf.readLong());
        face = buf.readByte();
        delta = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        buf.writeLong(pos.toLong());
        buf.writeByte(face);
        buf.writeByte(delta);
    }

    public static final class Handler implements IMessageHandler<Control, IMessage> {
        @Override
        public IMessage onMessage(Control msg, MessageContext ctx) {
            EntityPlayerMP p = ctx.getServerHandler().player;
            WorldServer w = p.getServerWorld();
            w.addScheduledTask(
                    () -> {
                        if (!p.isEntityAlive()
                                || p.isSpectator()
                                || p.world != w
                                || p.dimension != msg.dimension
                                || msg.face < 0
                                || msg.face > 5
                                || Math.abs(msg.delta) != 1 && Math.abs(msg.delta) != 16
                                || p.getDistanceSqToCenter(msg.pos) > 36
                                || !w.isBlockLoaded(msg.pos)
                                || !w.isBlockModifiable(p, msg.pos)
                                || !p.isSneaking()) return;
                        EnumFacing side = EnumFacing.byIndex(msg.face);
                        if (!p.canPlayerEdit(msg.pos, side, p.getHeldItemMainhand())) return;
                        TileEntity t = w.getTileEntity(msg.pos);
                        if (t instanceof Adjustable) ((Adjustable) t).adjust(p, side, msg.delta);
                    });
            return null;
        }
    }
}
