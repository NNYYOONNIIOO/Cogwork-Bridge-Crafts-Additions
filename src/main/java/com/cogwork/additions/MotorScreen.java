package com.cogwork.additions;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

import java.io.IOException;

/**
 * Create-style signed speed selector. The bridge screen is final and sends a creative-motor packet.
 */
final class MotorScreen extends GuiScreen {
    private static final ResourceLocation TEXTURE =
            new ResourceLocation("create", "textures/gui/value_settings.png");
    private static final String[] ARROWS = {"\u00a7l\u27f3", "\u00a7l\u27f2"};
    private final DriveTile motor;
    private final EnumFacing side;
    private final int initial;
    private int rpm, startX, startY, left, top, span;
    private boolean moved, closed;

    MotorScreen(DriveTile motor, EnumFacing side) {
        this.motor = motor;
        this.side = side;
        initial = rpm = motor.displaySpeed();
    }

    static int offset(int speed, int span) {
        int n = Math.abs(speed);
        return Math.round((n + 4 * (n / 32)) * span / 288f);
    }

    static int select(int x, int span, boolean reverse, boolean snap, int previous) {
        int best = 1, distance = Math.abs(x - offset(1, span));
        for (int n = snap ? 32 : 2; n <= 256; n += snap ? 32 : 1) {
            int d = Math.abs(x - offset(n, span));
            if (d < distance
                    || d == distance
                            && Math.abs(n - Math.abs(previous))
                                    < Math.abs(best - Math.abs(previous))) {
                best = n;
                distance = d;
            }
        }
        return reverse ? -best : best;
    }

    private int mouseX() {
        return Mouse.getX() * width / mc.displayWidth;
    }

    private int mouseY() {
        return height - 1 - Mouse.getY() * height / mc.displayHeight;
    }

    @Override
    public void initGui() {
        span = MathHelper.clamp(width - 64, 96, 288);
        left = (width - span) / 2 + 10;
        top = height / 2 - 11;
        int x = left + offset(rpm, span), y = top + (rpm < 0 ? 5 : 16);
        Mouse.setCursorPosition(
                (x * mc.displayWidth + width - 1) / width,
                ((height - 1 - y) * mc.displayHeight + height - 1) / height);
        Mouse.poll();
        startX = mouseX();
        startY = mouseY();
        moved = false;
    }

    private void preview(int x, int y) {
        if (!moved && x == startX && y == startY) return;
        moved = true;
        rpm = select(x - left, span, y < top + 11, isShiftKeyDown(), initial);
    }

    private boolean valid() {
        return Display.isActive()
                && mc.player != null
                && mc.player.isEntityAlive()
                && !mc.player.isSpectator()
                && mc.world != null
                && mc.world == motor.getWorld()
                && !motor.isInvalid()
                && mc.world.getTileEntity(motor.getPos()) == motor
                && MotorSpeed.emptyHands(mc.player)
                && mc.player.getDistanceSqToCenter(motor.getPos()) <= 36
                && MotorSpeed.rear(mc.world.getBlockState(motor.getPos()), side);
    }

    private void finish(boolean confirm) {
        if (closed) return;
        closed = true;
        if (confirm && rpm != initial && valid())
            Control.channel.sendToServer(
                    new MotorSpeed(mc.player.dimension, motor.getPos(), side, rpm));
        mc.displayGuiScreen(null);
    }

    @Override
    public void updateScreen() {
        if (!valid()) {
            finish(false);
            return;
        }
        int key = mc.gameSettings.keyBindUseItem.getKeyCode();
        boolean down =
                key < 0
                        ? key >= -100
                                && key + 100 < Mouse.getButtonCount()
                                && Mouse.isButtonDown(key + 100)
                        : key > 0 && key < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(key);
        if (!down) {
            preview(mouseX(), mouseY());
            finish(true);
        }
    }

    @Override
    protected void mouseReleased(int x, int y, int button) {
        if (button - 100 == mc.gameSettings.keyBindUseItem.getKeyCode()) {
            preview(x, y);
            finish(true);
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) finish(false);
        else super.keyTyped(c, key);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void bind() {
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(TEXTURE);
    }

    private void sprite(int x, int y, int w, int h, int u, int v, int sw, int sh) {
        drawScaledCustomSizeModalRect(x, y, u, v, sw, sh, w, h, 256, 256);
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        preview(mx, my);
        int edge = left - 30;
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        bind();
        sprite(edge, top - 19, width - 2 * edge, 58, 80, 9, 1, 1);
        sprite(left - 4, top - 3, span + 8, 27, 75, 9, 1, 1);
        sprite(left - 4, top - 3, span + 8, 3, 0, 24, 256, 3);
        sprite(left - 4, top + 21, span + 8, 3, 0, 27, 256, 3);
        for (int row = 0; row < 2; row++) {
            int y = top + 11 * row;
            sprite(left - 19, y, 15, 11, 0, 31, 161, 11);
            sprite(left, y + 1, span, 8, 7, 0, 249, 8);
            for (int i = 0; i <= 256; i += 32)
                drawTexturedModalRect(left + offset(i, span) - 3, y + 1, 0, 0, 7, 8);
        }
        for (int i = 0; i < 2; i++)
            fontRenderer.drawString(ARROWS[i], left - 16, top + 1 + i * 11, 0x442000);
        bind();
        String number = Math.abs(rpm) + ARROWS[rpm < 0 ? 0 : 1];
        int size = fontRenderer.getStringWidth(number) + 4;
        int x = left + offset(rpm, span) - size / 2, y = top + (rpm < 0 ? 0 : 11) - 2;
        drawTexturedModalRect(x - 3, y, 0, 9, 3, 14);
        sprite(x, y, size, 14, 4, 9, 56, 14);
        drawTexturedModalRect(x + size, y, 61, 9, 3, 14);
        fontRenderer.drawString(number, x + 2, y + 3, 0x442000);
        drawCenteredString(
                fontRenderer,
                I18n.format("tile." + Additions.ID + ".electric_motor.name")
                        + "  "
                        + I18n.format(Additions.ID + ".speed", rpm),
                width / 2,
                top - 15,
                0xeeeeee);
        drawCenteredString(
                fontRenderer,
                I18n.format(
                        "gui.cogworkbridge.kinetic.release_to_confirm",
                        mc.gameSettings.keyBindUseItem.getDisplayName()),
                width / 2,
                top + 27,
                0xeeeeee);
        GlStateManager.color(1, 1, 1, 1);
    }
}
