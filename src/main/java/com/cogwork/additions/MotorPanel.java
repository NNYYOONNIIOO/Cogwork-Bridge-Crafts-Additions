package com.cogwork.additions;

import com.cogwork.cogworkbridge.client.CreateOverlayTooltip;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;
import net.minecraftforge.client.event.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import org.lwjgl.opengl.GL11;

import java.util.Arrays;

@Mod.EventBusSubscriber(modid = Additions.ID, value = Side.CLIENT)
public final class MotorPanel {
    private static DriveTile held;
    private static EnumFacing side;
    private static int ticks;

    private static DriveTile target(Minecraft mc, boolean centerOnly) {
        RayTraceResult hit = mc.objectMouseOver;
        if (mc.world == null
                || mc.player == null
                || mc.currentScreen != null
                || mc.player.isSpectator()
                || mc.player.isSneaking()
                || !MotorSpeed.emptyHands(mc.player)
                || hit == null
                || hit.typeOfHit != RayTraceResult.Type.BLOCK
                || hit.sideHit == null) return null;
        BlockPos pos = hit.getBlockPos();
        if (!MotorSpeed.rear(mc.world.getBlockState(pos), hit.sideHit)
                || centerOnly && !MotorSpeed.panel(pos, hit.sideHit).contains(hit.hitVec))
            return null;
        TileEntity te = mc.world.getTileEntity(pos);
        return te instanceof DriveTile && ((DriveTile) te).kind == Kind.ELECTRIC_MOTOR
                ? (DriveTile) te
                : null;
    }

    // Do not consume vanilla use: short clicks still show FE and RPM in the action bar.
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        DriveTile motor = mc.gameSettings.keyBindUseItem.isKeyDown() ? target(mc, true) : null;
        EnumFacing hitSide = motor == null ? null : mc.objectMouseOver.sideHit;
        if (advance(motor, hitSide)) mc.displayGuiScreen(new MotorScreen(motor, hitSide));
    }

    static boolean advance(DriveTile motor, EnumFacing hitSide) {
        if (motor == null || motor != held || side != hitSide) {
            held = motor;
            ticks = 0;
            side = hitSide;
        }
        return motor != null && ++ticks == 6;
    }

    @SubscribeEvent
    public static void hint(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.hideGUI) return;
        DriveTile motor = target(mc, true);
        if (motor == null) return;
        CreateOverlayTooltip.draw(
                Arrays.asList(
                        I18n.format(Additions.ID + ".speed", motor.displaySpeed()),
                        I18n.format(
                                "gui.cogworkbridge.kinetic.hold_to_configure",
                                mc.gameSettings.keyBindUseItem.getDisplayName())),
                event.getResolution(),
                event.getResolution().getScaledWidth() / 2 + 16,
                event.getResolution().getScaledHeight() / 2 + 12,
                ItemStack.EMPTY);
    }

    @SubscribeEvent
    public static void frame(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        if (view == null || mc.gameSettings.hideGUI || target(mc, false) == null) return;
        RayTraceResult hit = mc.objectMouseOver;
        AxisAlignedBB box = MotorSpeed.panel(hit.getBlockPos(), hit.sideHit);
        boolean focused = box.contains(hit.hitVec);
        float partial = event.getPartialTicks();
        double x = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double y = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
        double z = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        float width = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
        boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D),
                light = GL11.glIsEnabled(GL11.GL_LIGHTING);
        try {
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.glLineWidth(focused ? 2 : 1);
            float shade = focused ? 1 : .65f;
            RenderGlobal.drawSelectionBoundingBox(box.offset(-x, -y, -z), shade, shade, shade, 1);
        } finally {
            GlStateManager.glLineWidth(width);
            if (texture) GlStateManager.enableTexture2D();
            if (light) GlStateManager.enableLighting();
            GlStateManager.color(1, 1, 1, 1);
        }
    }
}
