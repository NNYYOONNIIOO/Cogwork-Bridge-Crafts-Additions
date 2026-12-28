package com.cogwork.additions;

import static com.cogwork.additions.Additions.*;

import com.cogwork.cogworkbridge.client.ContraptionInteractionClientEvents;
import com.cogwork.cogworkbridge.client.InteractionHoverOverlay;
import com.cogwork.cogworkbridge.client.KineticMachineConfigClientEvents;
import com.cogwork.cogworkbridge.client.render.*;
import com.cogwork.cogworkbridge.kinetic.KineticBlock;
import com.cogwork.cogworkbridge.registry.AllBlocks;
import com.cogwork.cogworkbridge.registry.RenderPartBlock;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.StateMapperBase;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import org.lwjgl.opengl.GL11;

@Mod.EventBusSubscriber(modid = ID, value = Side.CLIENT)
public final class Client {
    @SubscribeEvent
    public static void models(ModelRegistryEvent e) {
        ITEMS.forEach(
                (name, item) ->
                        ModelLoader.setCustomModelResourceLocation(
                                item, 0, new ModelResourceLocation(id(name), "inventory")));
        Liquids.liquids.forEach(
                (name, fluid) -> {
                    Block block = fluid.getBlock();
                    if (block != null && id(name).equals(block.getRegistryName()))
                        ModelLoader.setCustomStateMapper(
                                block,
                                new StateMapperBase() {
                                    @Override
                                    protected ModelResourceLocation getModelResourceLocation(
                                            IBlockState s) {
                                        return new ModelResourceLocation(id(name), "fluid");
                                    }
                                });
                });
        ClientRegistry.bindTileEntitySpecialRenderer(GridTile.class, new Wires());
        ClientRegistry.bindTileEntitySpecialRenderer(Pump.class, new MachineParts.PumpHead());
        ClientRegistry.bindTileEntitySpecialRenderer(DriveTile.class, new Drive());
        ClientRegistry.bindTileEntitySpecialRenderer(
                Servo.Tile.class, new MechanicalBearingRenderer());
    }

    @SubscribeEvent
    public static void inspect(RenderGameOverlayEvent.Post e) {
        Inspection data = Inspection.latest;
        Minecraft mc = Minecraft.getMinecraft();
        if (e.getType() != RenderGameOverlayEvent.ElementType.ALL
                || data == null
                || mc.player == null
                || mc.world == null
                || mc.currentScreen != null
                || mc.gameSettings.hideGUI
                || mc.player.isSpectator()
                || mc.player.dimension != data.dimension
                || System.nanoTime() - data.received > 1200000000L
                || mc.objectMouseOver == null
                || mc.objectMouseOver.typeOfHit != RayTraceResult.Type.BLOCK
                || !data.pos.equals(mc.objectMouseOver.getBlockPos())
                || !Inspection.enabled(mc.player)) return;
        // Follow the bridge HUD's priority: configuration and interaction hints take precedence.
        if (mc.playerController != null && ContraptionInteractionClientEvents.currentHit() != null
                || !InteractionHoverOverlay.targetHint().isEmpty()
                || KineticMachineConfigClientEvents.hasTargetHint(
                        mc.world.getBlockState(data.pos),
                        mc.world.getTileEntity(data.pos),
                        data.pos,
                        mc.objectMouseOver)) return;
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (data.capacity > 0) lines.add("\u00a7b" + data.stored + " / " + data.capacity + " FE");
        if (data.rate != 0)
            lines.add((data.rate > 0 ? "\u00a7a+" : "\u00a76") + data.rate + " FE/t");
        if (data.progress >= 0) lines.add(I18n.format(ID + ".progress", data.progress) + "%");
        if (data.stators >= 0) lines.add(I18n.format(ID + ".stators", data.stators));
        com.cogwork.cogworkbridge.client.CreateOverlayTooltip.draw(
                lines,
                e.getResolution(),
                e.getResolution().getScaledWidth() / 2 + 16,
                e.getResolution().getScaledHeight() / 2 - 24 - lines.size() * 11,
                stack("capacitor"));
    }

    @SubscribeEvent
    public static void wheel(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        RayTraceResult hit = mc.objectMouseOver;
        if (event.getDwheel() == 0
                || mc.player == null
                || !mc.player.isSneaking()
                || mc.currentScreen != null
                || hit == null
                || hit.typeOfHit != RayTraceResult.Type.BLOCK) return;
        TileEntity t = mc.world.getTileEntity(hit.getBlockPos());
        if (!(t instanceof Control.Adjustable)
                || t instanceof DriveTile && !((DriveTile) t).kind.motor()) return;
        int delta = (event.getDwheel() > 0 ? 1 : -1) * (GuiScreen.isCtrlKeyDown() ? 1 : 16);
        Control.channel.sendToServer(
                new Control(mc.player.dimension, hit.getBlockPos(), hit.sideHit, delta));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent e) {
        ItemStack s = e.getItemStack();
        if (s.isEmpty()
                || s.getItem().getRegistryName() == null
                || !ID.equals(s.getItem().getRegistryName().getNamespace())) return;
        String name = s.getItem().getRegistryName().getPath();
        String key = ID + ".tip." + name;
        if (s.getItem() instanceof Spool && ((Spool) s.getItem()).wire != null) {
            e.getToolTip().add("\u00a7b" + ((Spool) s.getItem()).wire.rate + " FE/t");
            key = ID + ".tip.wire";
        }
        if (!I18n.hasKey(key)) return;
        if (!GuiScreen.isShiftKeyDown()) e.getToolTip().add("\u00a78" + I18n.format(ID + ".shift"));
        else for (String line : I18n.format(key).split("\\|")) e.getToolTip().add("\u00a77" + line);
    }

    static final class Drive extends TileEntitySpecialRenderer<DriveTile> {
        static IBlockState shaftState(Kind kind, EnumFacing face) {
            // Bridge clips the shaft against its housing in model space. Scaling what
            // survived that cut leaves a gap. The bearing's unscaled stub reaches the
            // block boundary on the side opposite the bearing's facing.
            if (kind == Kind.ELECTRIC_MOTOR)
                return AllBlocks.MECHANICAL_BEARING_SHAFT
                        .getDefaultState()
                        .withProperty(RenderPartBlock.FACING, face.getOpposite());
            return AllBlocks.SHAFT
                    .getDefaultState()
                    .withProperty(KineticBlock.AXIS, face.getAxis());
        }

        @Override
        public void render(
                DriveTile tile,
                double x,
                double y,
                double z,
                float partial,
                int stage,
                float alpha) {
            IBlockState state =
                    tile.getContraptionRenderState() != null
                            ? tile.getContraptionRenderState()
                            : tile.getWorld().getBlockState(tile.getPos());
            if (!(state.getBlock() instanceof Device)) return;
            Kind k = ((Device) state.getBlock()).kind;
            EnumFacing f = state.getValue(Device.FACE);
            EnumFacing.Axis axis = f.getAxis();
            IBlockState shaft = shaftState(k, f);
            float degrees = RotatingModelRenderer.kineticAngle(tile, partial);
            BlockPos pos =
                    tile.getContraptionRenderPos() != null
                            ? tile.getContraptionRenderPos()
                            : tile.getPos();
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(x, y, z);
                if (k == Kind.ROTOR)
                    RotatingModelRenderer.renderRotated(tile.getWorld(), pos, state, axis, degrees);
                RotatingModelRenderer.renderRotated(tile.getWorld(), pos, shaft, axis, degrees);
                if (k == Kind.ROLLING_MILL) {
                    GlStateManager.translate(0, .25, 0);
                    RotatingModelRenderer.renderRotated(
                            tile.getWorld(), pos, shaft, axis, -degrees);
                }
            } finally {
                GlStateManager.popMatrix();
            }
        }
    }

    static final class Wires extends TileEntitySpecialRenderer<GridTile> {
        private Vec3d socket(GridTile node, int port) {
            EnumFacing f = node.facing();
            if (node.kind == Kind.REDSTONE_RELAY)
                return Device.Relay.socket(f, node.onWall(), port);
            double h = node.kind == Kind.LARGE_CONNECTOR ? -1d / 16 : -3d / 16;
            return new Vec3d(
                    .5 + h * f.getXOffset(), .5 + h * f.getYOffset(), .5 + h * f.getZOffset());
        }

        @Override
        public void render(
                GridTile tile,
                double x,
                double y,
                double z,
                float partial,
                int stage,
                float alpha) {
            if (tile.kind == Kind.MODULAR_ACCUMULATOR) {
                MachineParts.gauge(tile, x, y, z);
                return;
            }
            if (tile.links.isEmpty() || tile.getWorld() == null) return;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            try {
                Tessellator tess = Tessellator.getInstance();
                BufferBuilder b = tess.getBuffer();
                b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                for (GridTile.Link l : tile.links.values()) {
                    if (tile.getPos().compareTo(l.to) >= 0) continue;
                    GridTile other = GridTile.node(tile.getWorld(), l.to);
                    if (other == null) continue;
                    GridTile.Link reverse = other.links.get(tile.getPos());
                    if (reverse == null || !reverse.id.equals(l.id)) continue;
                    Vec3d start = socket(tile, l.local),
                            end =
                                    new Vec3d(l.to.subtract(tile.getPos()))
                                            .add(socket(other, l.remote));
                    Vec3d delta = end.subtract(start);
                    double sag =
                            Math.min(1.35, Math.sqrt(delta.x * delta.x + delta.z * delta.z) * .075);
                    Vec3d from = start;
                    int steps = (int) Math.max(12, delta.length() * 3);
                    for (int i = 1; i <= steps; i++) {
                        double t = i / (double) steps;
                        Vec3d to = start.add(delta.scale(t)).add(0, -4 * sag * t * (1 - t), 0);
                        segment(b, from, to, .024, l.wire.color);
                        if (l.wire == WireType.FESTIVE && i % 3 == 0)
                            segment(
                                    b,
                                    to,
                                    to.add(0, -.13, 0),
                                    .045,
                                    new int[] {0xf6554b, 0xffd74b, 0x54b1ff, 0x76fa68}[i % 4]);
                        from = to;
                    }
                }
                tess.draw();
            } finally {
                GlStateManager.enableCull();
                GlStateManager.enableLighting();
                GlStateManager.enableTexture2D();
                GlStateManager.color(1, 1, 1, 1);
                GlStateManager.popMatrix();
            }
        }

        private void segment(BufferBuilder b, Vec3d a, Vec3d c, double r, int color) {
            quad(b, a, c, new Vec3d(r, 0, 0), color);
            quad(b, a, c, new Vec3d(0, r, 0), color);
            quad(b, a, c, new Vec3d(0, 0, r), color);
        }

        private void quad(BufferBuilder b, Vec3d a, Vec3d c, Vec3d n, int color) {
            vertex(b, a.add(n), color);
            vertex(b, c.add(n), color);
            vertex(b, c.subtract(n), color);
            vertex(b, a.subtract(n), color);
        }

        private void vertex(BufferBuilder b, Vec3d p, int c) {
            b.pos(p.x, p.y, p.z).color(c >> 16 & 255, c >> 8 & 255, c & 255, 255).endVertex();
        }

        @Override
        public boolean isGlobalRenderer(GridTile te) {
            return !te.links.isEmpty();
        }
    }
}
