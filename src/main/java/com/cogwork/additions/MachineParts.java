package com.cogwork.additions;

import com.cogwork.cogworkbridge.client.render.BlazeBurnerRenderer;
import com.cogwork.cogworkbridge.client.render.FastStateRendering;
import com.cogwork.cogworkbridge.content.fluids.FluidTankTileEntity;
import com.cogwork.cogworkbridge.content.processing.basin.BasinBlock;
import com.cogwork.cogworkbridge.content.processing.burner.BlazeBurnerBlock;
import com.cogwork.cogworkbridge.content.processing.burner.BlazeBurnerTileEntity;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.tileentity.*;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.world.World;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.model.*;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.*;

/** Keep moving parts out of the terrain model. Re-bake them on resource reload. */
@Mod.EventBusSubscriber(modid = Additions.ID, value = Side.CLIENT)
public final class MachineParts {
    private enum Part {
        PISTON("electric_pump/piston"),
        GAUGE("modular_accumulator/gauge"),
        DIAL("modular_accumulator/dial"),
        HAT("liquid_hat");
        final ResourceLocation id;
        IBakedModel baked;

        Part(String path) {
            id = Additions.id("block/" + path);
        }

        IModel source() {
            return ModelLoaderRegistry.getModelOrLogError(id, "Missing machine part: " + id);
        }

        void draw(IBlockState state) {
            if (baked != null) FastStateRendering.getInstance().renderFast(baked, state);
        }
    }

    @SubscribeEvent
    public static void stitch(TextureStitchEvent.Pre event) {
        for (Part part : Part.values())
            for (ResourceLocation texture : part.source().getTextures())
                event.getMap().registerSprite(texture);
    }

    @SubscribeEvent
    public static void bake(ModelBakeEvent event) {
        for (Part part : Part.values())
            part.baked =
                    part.source()
                            .bake(
                                    ModelRotation.X0_Y0,
                                    DefaultVertexFormats.BLOCK,
                                    texture ->
                                            Minecraft.getMinecraft()
                                                    .getTextureMapBlocks()
                                                    .getAtlasSprite(texture.toString()));
    }

    static final class PumpHead extends TileEntitySpecialRenderer<Pump> {
        @Override
        public void render(
                Pump pump, double x, double y, double z, float partial, int stage, float alpha) {
            if (pump.getWorld() == null) return;
            IBlockState state = pump.getWorld().getBlockState(pump.getPos());
            if (state.getBlock() != Additions.BLOCKS.get("electric_pump")) return;
            EnumFacing side = state.getValue(Device.FACE);
            double time = pump.time() + partial;
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(x + .5, y + .5, z + .5);
                if (side == EnumFacing.DOWN) GlStateManager.rotate(180, 1, 0, 0);
                else if (side != EnumFacing.UP)
                    GlStateManager.rotate(90, side.getZOffset(), 0, -side.getXOffset());
                for (int sign = -1; sign <= 1; sign += 2) {
                    double phase = sign < 0 ? 6 : 0;
                    double scale =
                            pump.lit
                                    ? 1
                                            + Math.sin(
                                                            (time + phase)
                                                                    * .1
                                                                    * Math.max(32, pump.rpm)
                                                                    / 32)
                                                    * .1
                                    : 1;
                    GlStateManager.pushMatrix();
                    try {
                        GlStateManager.translate(0, sign * .25, 0);
                        GlStateManager.scale(scale, scale, scale);
                        Part.PISTON.draw(state);
                    } finally {
                        GlStateManager.popMatrix();
                    }
                }
            } finally {
                GlStateManager.popMatrix();
            }
        }
    }

    static void gauge(GridTile cell, double x, double y, double z) {
        World w = cell.getWorld();
        BlockPos p = cell.getPos();
        if (w == null || w.getBlockState(p.up()).getBlock() == cell.getBlockType()) return;
        IBlockState state = w.getBlockState(p);
        for (EnumFacing face : EnumFacing.HORIZONTALS) {
            BlockPos next = p.offset(face);
            if (!w.isBlockLoaded(next)
                    || w.getBlockState(next).getBlock() == state.getBlock()
                    || w.getBlockState(next).isOpaqueCube()) continue;
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(x + .5, y, z + .5);
                GlStateManager.rotate(
                        face == EnumFacing.EAST
                                ? 0
                                : face == EnumFacing.NORTH
                                        ? 90
                                        : face == EnumFacing.WEST ? 180 : 270,
                        0,
                        1,
                        0);
                GlStateManager.translate(-.49, 0, -.5);
                Part.GAUGE.draw(state);
                GlStateManager.translate(0, .375, .5);
                GlStateManager.rotate(-1.8f * cell.gauge, 1, 0, 0);
                GlStateManager.translate(0, -.375, -.5);
                Part.DIAL.draw(state);
            } finally {
                GlStateManager.popMatrix();
            }
        }
    }

    private static boolean checkedBurner;

    @SubscribeEvent
    public static void installBurner(TickEvent.ClientTickEvent event) {
        if (checkedBurner
                || event.phase != TickEvent.Phase.END
                || Minecraft.getMinecraft().world == null) return;
        checkedBurner = true;
        TileEntitySpecialRenderer<BlazeBurnerTileEntity> original =
                TileEntityRendererDispatcher.instance.getRenderer(BlazeBurnerTileEntity.class);
        // Never replace a third-party burner renderer. Keep the bridge in charge of the head, rods
        // and flame.
        if (original instanceof BlazeBurnerRenderer)
            ClientRegistry.bindTileEntitySpecialRenderer(
                    BlazeBurnerTileEntity.class, new HatLayer(original));
    }

    private static final class HatLayer extends TileEntitySpecialRenderer<BlazeBurnerTileEntity> {
        private final TileEntitySpecialRenderer<BlazeBurnerTileEntity> original;
        private final Map<BlazeBurnerTileEntity, Pose> poses = new WeakHashMap<>();

        HatLayer(TileEntitySpecialRenderer<BlazeBurnerTileEntity> original) {
            this.original = original;
        }

        @Override
        public void render(
                BlazeBurnerTileEntity tile,
                double x,
                double y,
                double z,
                float partial,
                int stage,
                float alpha) {
            original.render(tile, x, y, z, partial, stage, alpha);
            World w = tile.getWorld();
            if (w == null
                    || !Burner.hasStraw(tile)
                    || !tile.isOccupied()
                    || tile.isTutorialConductor()) return;
            BlockPos p = tile.getPos();
            IBlockState state = w.getBlockState(p);
            boolean hot = tile.getProcessingHeat() > 0;
            TileEntity above = w.getTileEntity(p.up());
            boolean working =
                    hot
                            && (w.getBlockState(p.up()).getBlock() instanceof BasinBlock
                                    || above instanceof FluidTankTileEntity
                                            && ((FluidTankTileEntity) above).isBoiler());
            Pose pose = poses.computeIfAbsent(tile, k -> new Pose());
            pose.tick(w, p, state.getValue(BlazeBurnerBlock.FACING), working);
            double time = w.getTotalWorldTime() + partial + Math.floorMod(p.hashCode(), 13) * 16.0;
            double bob =
                    Math.sin(time / 16) / (hot ? 64 : 16)
                            - .13125 * (pose.lastWork + partial * (pose.work - pose.lastWork));
            float yaw =
                    pose.lastAngle + partial * MathHelper.wrapDegrees(pose.angle - pose.lastAngle);
            float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
            GlStateManager.pushMatrix();
            try {
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                GlStateManager.translate(x + .5, y + bob + (hot ? .75 : .625), z + .5);
                GlStateManager.rotate(yaw + 180, 0, 1, 0);
                if (!hot) GlStateManager.scale(.75, .75, .75);
                Part.HAT.draw(state);
            } finally {
                GlStateManager.popMatrix();
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            }
        }
    }

    private static final class Pose {
        long tick = Long.MIN_VALUE;
        float angle, lastAngle, work, lastWork;

        void tick(World w, BlockPos p, EnumFacing facing, boolean active) {
            long now = w.getTotalWorldTime();
            if (tick == now) return;
            float base = (facing.getHorizontalAngle() + 180) % 360;
            if (tick == Long.MIN_VALUE) angle = base;
            tick = now;
            lastAngle = angle;
            lastWork = work;
            work += ((active ? 1 : 0) - work) * .25f;
            EntityPlayer player = Minecraft.getMinecraft().player;
            float target = active ? base : 0;
            if (!active
                    && w == Minecraft.getMinecraft().world
                    && player != null
                    && !player.isInvisible())
                target =
                        (float)
                                        -Math.toDegrees(
                                                Math.atan2(
                                                        player.posZ - p.getZ() - .5,
                                                        player.posX - p.getX() - .5))
                                - 90;
            angle += MathHelper.wrapDegrees(target - angle) * (active ? .125f : .25f);
        }
    }
}
