package com.cogwork.additions;

import com.cogwork.cogworkbridge.registry.AllItems;

import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.*;
import net.minecraftforge.energy.*;
import net.minecraftforge.fml.common.*;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.simpleimpl.*;
import net.minecraftforge.fml.relauncher.Side;

/** Only send the energy readout to a nearby observer wearing engineer's goggles. */
@Mod.EventBusSubscriber(modid = Additions.ID)
public final class Inspection implements IMessage {
    static volatile Inspection latest;
    BlockPos pos;
    int dimension, stored, capacity, rate, progress = -1, stators = -1;
    long received;

    public Inspection() {}

    // Same predicate as the bridge HUD, including its optional equipment integrations.
    static boolean enabled(EntityPlayer player) {
        return AllItems.GOGGLES.isWornBy(player);
    }

    @SubscribeEvent
    public static void observe(TickEvent.PlayerTickEvent e) {
        if (e.side != Side.SERVER
                || e.phase != TickEvent.Phase.END
                || !(e.player instanceof EntityPlayerMP)
                || e.player.ticksExisted % 8 != 0
                || e.player.isSpectator()
                || !enabled(e.player)) return;
        EntityPlayerMP p = (EntityPlayerMP) e.player;
        Vec3d eye = p.getPositionEyes(1);
        RayTraceResult hit =
                p.world.rayTraceBlocks(eye, eye.add(p.getLookVec().scale(6)), false, true, false);
        if (hit == null
                || hit.typeOfHit != RayTraceResult.Type.BLOCK
                || !p.world.isBlockLoaded(hit.getBlockPos())) return;
        TileEntity t = p.world.getTileEntity(hit.getBlockPos());
        if (!(t instanceof BaseTile || t instanceof DriveTile || t instanceof Servo.Tile)) return;
        Inspection msg = new Inspection();
        msg.pos = t.getPos();
        msg.dimension = p.dimension;
        IEnergyStorage power = t.getCapability(CapabilityEnergy.ENERGY, null);
        if (power != null) {
            msg.stored = power.getEnergyStored();
            msg.capacity = power.getMaxEnergyStored();
        }
        if (t instanceof DriveTile) ((DriveTile) t).inspect(msg);
        if (t instanceof Coil) ((Coil) t).inspect(msg);
        if (t instanceof Pump) msg.rate = -((Pump) t).lastCost;
        if (t instanceof Servo.Tile) msg.rate = -((Servo.Tile) t).lastCost;
        if (msg.capacity > 0 || msg.progress >= 0 || msg.stators >= 0)
            Control.channel.sendTo(msg, p);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(pos.toLong())
                .writeInt(dimension)
                .writeInt(stored)
                .writeInt(capacity)
                .writeInt(rate)
                .writeInt(progress)
                .writeInt(stators);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        pos = BlockPos.fromLong(buf.readLong());
        dimension = buf.readInt();
        stored = buf.readInt();
        capacity = buf.readInt();
        rate = buf.readInt();
        progress = buf.readInt();
        stators = buf.readInt();
    }

    public static final class Handler implements IMessageHandler<Inspection, IMessage> {
        @Override
        public IMessage onMessage(Inspection msg, MessageContext ctx) {
            msg.received = System.nanoTime();
            latest = msg;
            return null;
        }
    }
}
