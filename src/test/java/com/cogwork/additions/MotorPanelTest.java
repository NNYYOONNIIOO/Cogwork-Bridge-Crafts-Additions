package com.cogwork.additions;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.additions.InteractionTest.*;

import io.netty.buffer.*;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.*;

import org.junit.jupiter.api.*;

class MotorPanelTest {
    @BeforeAll
    static void setup() {
        RegistryTest.register();
    }

    @Test
    void holdRequiresSixContinuousTicksOnTheSameMotorAndFace() {
        DriveTile a = new DriveTile(Kind.ELECTRIC_MOTOR), b = new DriveTile(Kind.ELECTRIC_MOTOR);
        for (int i = 0; i < 5; ++i) assertFalse(MotorPanel.advance(a, EnumFacing.SOUTH));
        assertFalse(MotorPanel.advance(null, null));
        for (int i = 0; i < 5; ++i) assertFalse(MotorPanel.advance(a, EnumFacing.SOUTH));
        assertFalse(MotorPanel.advance(a, EnumFacing.NORTH));
        for (int i = 0; i < 5; ++i) assertFalse(MotorPanel.advance(b, EnumFacing.NORTH));
        assertTrue(MotorPanel.advance(b, EnumFacing.NORTH));
        assertFalse(MotorPanel.advance(b, EnumFacing.NORTH));
        assertFalse(MotorPanel.advance(null, null));
    }

    @Test
    void settingChangesActualRotationAndPowerDrawButDoesNotOverrideRedstone() {
        TestWorld world = new TestWorld();
        Player player = new Player(world);
        DriveTile motor = new DriveTile(Kind.ELECTRIC_MOTOR);
        world.put(Kind.ELECTRIC_MOTOR, motor);
        NBTTagCompound tag = motor.writeToNBT(new NBTTagCompound());
        tag.setInteger("FE", 5000);
        motor.readFromNBT(tag);
        for (int rpm : new int[] {-256, 64}) {
            new MotorSpeed(0, BlockPos.ORIGIN, EnumFacing.SOUTH, rpm).apply(player);
            int before = motor.writeToNBT(new NBTTagCompound()).getInteger("FE");
            motor.tickMotor(false);
            assertEquals(-rpm, motor.generatedSpeed()); // North-facing shaft.
            assertEquals(
                    before - Power.cost(rpm),
                    motor.writeToNBT(new NBTTagCompound()).getInteger("FE"));
            motor.tickMotor(true);
            assertEquals(0, motor.generatedSpeed());
            assertEquals(rpm, motor.displaySpeed());
        }
    }

    @Test
    void onlyTheRearCenterIsAnActivePanelInAllSixOrientations() {
        BlockPos pos = new BlockPos(-87, 60, 309);
        for (EnumFacing shaft : EnumFacing.VALUES) {
            IBlockState motor =
                    Additions.BLOCKS
                            .get("electric_motor")
                            .getDefaultState()
                            .withProperty(Device.FACE, shaft);
            for (EnumFacing side : EnumFacing.VALUES)
                assertEquals(side == shaft.getOpposite(), MotorSpeed.rear(motor, side));
            EnumFacing back = shaft.getOpposite();
            AxisAlignedBB panel = MotorSpeed.panel(pos, back);
            Vec3d center =
                    new Vec3d(pos).add(.5, .5, .5).add(new Vec3d(back.getDirectionVec()).scale(.5));
            assertTrue(panel.contains(center));
            for (EnumFacing tangent : EnumFacing.VALUES) {
                if (tangent.getAxis() == shaft.getAxis()) continue;
                Vec3d unit = new Vec3d(tangent.getDirectionVec());
                assertTrue(panel.contains(center.add(unit.scale(.24))));
                assertFalse(panel.contains(center.add(unit.scale(.26))));
            }
        }
    }

    @Test
    void bothRowsSelectEveryRpmAndShiftSnapsToMilestones() {
        for (int span : new int[] {256, 288}) {
            for (int i = 1; i <= 256; i++) {
                int x = MotorScreen.offset(i, span);
                assertEquals(i, MotorScreen.select(x, span, false, false, i));
                assertEquals(-i, MotorScreen.select(x, span, true, false, -i));
            }
            assertEquals(1, MotorScreen.select(-20, span, false, false, 32));
            assertEquals(-256, MotorScreen.select(span + 20, span, true, false, 32));
            assertEquals(
                    -96, MotorScreen.select(MotorScreen.offset(100, span), span, true, true, 32));
        }
    }

    @Test
    void signedPacketUpdatesMotorClientAndSaveWithoutTruncation() {
        TestWorld world = new TestWorld();
        Player player = new Player(world);
        DriveTile motor = new DriveTile(Kind.ELECTRIC_MOTOR);
        world.put(Kind.ELECTRIC_MOTOR, motor);
        for (int rpm : new int[] {-256, 256, -145, 1, -1, 32}) {
            ByteBuf buf = Unpooled.buffer();
            try {
                new MotorSpeed(player.dimension, BlockPos.ORIGIN, EnumFacing.SOUTH, rpm)
                        .toBytes(buf);
                MotorSpeed received = new MotorSpeed();
                received.fromBytes(buf);
                assertEquals(0, buf.readableBytes());
                received.apply(player);
            } finally {
                buf.release();
            }
            assertEquals(rpm, motor.displaySpeed());
            DriveTile client = new DriveTile();
            client.onDataPacket(null, motor.getUpdatePacket());
            assertEquals(rpm, client.displaySpeed());
            DriveTile restored = new DriveTile();
            restored.readFromNBT(motor.writeToNBT(new NBTTagCompound()));
            assertEquals(rpm, restored.displaySpeed());
        }
    }

    @Test
    void stalePanelWrongFaceHeldItemAndOutOfRangeAreRejected() {
        TestWorld world = new TestWorld();
        Player player = new Player(world);
        DriveTile motor = new DriveTile(Kind.ELECTRIC_MOTOR);
        world.put(Kind.ELECTRIC_MOTOR, motor);
        new MotorSpeed(0, BlockPos.ORIGIN, EnumFacing.NORTH, -64).apply(player);
        for (int bad : new int[] {-257, 257, 32767})
            new MotorSpeed(0, BlockPos.ORIGIN, EnumFacing.SOUTH, bad).apply(player);
        MotorSpeed change = new MotorSpeed(0, BlockPos.ORIGIN, EnumFacing.SOUTH, 128);
        player.setHeldItem(EnumHand.OFF_HAND, new ItemStack(Items.STICK));
        change.apply(player);
        assertEquals(32, motor.displaySpeed());
        player.setHeldItem(EnumHand.OFF_HAND, ItemStack.EMPTY);
        DriveTile terminal = new DriveTile(Kind.MOTOR_TERMINAL);
        world.put(Kind.MOTOR_TERMINAL, terminal);
        change.apply(player);
        assertEquals(32, terminal.displaySpeed());
    }
}
