package com.cogwork.additions;

import io.netty.buffer.ByteBuf;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.*;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.simpleimpl.*;

/** Absolute RPM uses a separate message, not the signed byte used by the scroll shortcuts. */
public final class MotorSpeed implements IMessage {
    private int dimension, face, rpm;
    private BlockPos pos;

    public MotorSpeed() {}

    MotorSpeed(int dimension, BlockPos pos, EnumFacing side, int rpm) {
        this.dimension = dimension;
        this.pos = pos.toImmutable();
        this.face = side.ordinal();
        this.rpm = rpm;
    }

    static boolean rear(IBlockState state, EnumFacing side) {
        return state.getBlock() == Additions.BLOCKS.get("electric_motor")
                && state.getValue(Device.FACE).getOpposite() == side;
    }

    static AxisAlignedBB panel(BlockPos pos, EnumFacing side) {
        Vec3d c = new Vec3d(pos).add(.5, .5, .5).add(new Vec3d(side.getDirectionVec()).scale(.502));
        double x = side.getXOffset() == 0 ? .25 : .005;
        double y = side.getYOffset() == 0 ? .25 : .005;
        double z = side.getZOffset() == 0 ? .25 : .005;
        return new AxisAlignedBB(c.x - x, c.y - y, c.z - z, c.x + x, c.y + y, c.z + z);
    }

    static boolean emptyHands(EntityPlayer p) {
        return p.getHeldItemMainhand().isEmpty() && p.getHeldItemOffhand().isEmpty();
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        dimension = buf.readInt();
        pos = BlockPos.fromLong(buf.readLong());
        face = buf.readByte();
        rpm = buf.readShort();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(dimension);
        buf.writeLong(pos.toLong());
        buf.writeByte(face);
        buf.writeShort(rpm);
    }

    void apply(EntityPlayer player) {
        if (face < 0
                || face > 5
                || rpm < -256
                || rpm > 256
                || !emptyHands(player)
                || !rear(player.world.getBlockState(pos), EnumFacing.byIndex(face))) return;
        TileEntity tile = player.world.getTileEntity(pos);
        if (tile instanceof DriveTile && ((DriveTile) tile).kind == Kind.ELECTRIC_MOTOR)
            ((DriveTile) tile).setTargetSpeed(rpm);
    }

    public static final class Handler implements IMessageHandler<MotorSpeed, IMessage> {
        @Override
        public IMessage onMessage(MotorSpeed message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            WorldServer world = player.getServerWorld();
            world.addScheduledTask(
                    () -> {
                        if (Control.canEdit(
                                player,
                                world,
                                message.dimension,
                                message.pos,
                                EnumFacing.byIndex(message.face))) message.apply(player);
                    });
            return null;
        }
    }
}
