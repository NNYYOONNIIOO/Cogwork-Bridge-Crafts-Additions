package com.cogwork.additions;

import static com.cogwork.cogworkbridge.content.contraptions.bearing.MechanicalBearingTileEntity.RotationMode.*;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.*;

import java.util.*;

class LogicTest {
    long tick;

    Power energy(int cap, int in, int out) {
        return new Power(cap, in, out, () -> tick, () -> {});
    }

    private static boolean initialized;

    @BeforeAll
    static synchronized void init() {
        if (initialized) return;
        initialized = true;
        Bootstrap.register();
        net.minecraft.tileentity.TileEntity.register(Additions.ID + ":grid", GridTile.class);
        net.minecraft.tileentity.TileEntity.register(
                Additions.ID + ":servo_motor", Servo.Tile.class);
        net.minecraft.tileentity.TileEntity.register(Additions.ID + ":drive", DriveTile.class);
        net.minecraft.tileentity.TileEntity.register(Additions.ID + ":tesla_coil", Coil.class);
        net.minecraft.tileentity.TileEntity.register(Additions.ID + ":electric_pump", Pump.class);
    }

    @Test
    void facesShareRateBudget() {
        Power p = energy(5000, 500, 250);
        for (int i = 0; i < 10; i++) assertEquals(500, p.receiveEnergy(1000, true));
        assertEquals(0, p.getEnergyStored());
        assertEquals(500, p.receiveEnergy(1000, false));
        assertEquals(0, p.receiveEnergy(1, false));
        assertEquals(250, p.extractEnergy(400, false));
        assertEquals(0, p.extractEnergy(1, false));
        tick++;
        assertEquals(250, p.extractEnergy(400, false));
        assertFalse(p.pay(1));
        assertEquals(0, p.receiveEnergy(-8, false));
        p.load(Integer.MAX_VALUE);
        assertEquals(5000, p.getEnergyStored());
        p.load(-1);
        assertEquals(0, p.getEnergyStored());
    }

    @Test
    void randomTransfersConserveEnergy() {
        Power a = energy(80000, 5000, 5000), b = energy(2000000, 5000, 5000);
        a.load(63000);
        b.load(6000);
        Random r = new Random(59);
        for (int i = 0; i < 25000; i++) {
            if (r.nextBoolean()) Power.send(a, b, r.nextInt(20000));
            else Power.send(b, a, r.nextInt(20000));
            if (i % 4 == 0) tick++;
            assertEquals(69000, a.getEnergyStored() + b.getEnergyStored());
            assertTrue(a.getEnergyStored() >= 0 && b.getEnergyStored() >= 0);
        }
    }

    @Test
    void motorAndAlternator() {
        assertEquals(0, Power.cost(0));
        assertEquals(8, Power.cost(1));
        assertEquals(60, Power.cost(32));
        assertEquals(480, Power.cost(-256));
        assertEquals(360, Power.generated(256));
        for (int i = 1; i <= 256; i++) assertTrue(Power.generated(-i) < Power.cost(i));
    }

    @Test
    void rotorScalingAndRounding() {
        assertEquals(0, Power.terminal(0, 256, true));
        assertEquals(54, Power.terminal(1, 256, true));
        assertEquals(432, Power.terminal(8, -256, false));
        assertEquals(864, Power.terminal(16, 256, true));
        for (int s = 1; s <= 128; s++)
            for (int r = 1; r <= 256; r++)
                assertTrue(Power.terminal(s, r, true) >= Power.terminal(s, r, false));
    }

    @Test
    void redstoneServoHasNoOvershoot() {
        assertEquals(90f, Servo.target(15, 0, 90, 180));
        assertEquals(-180f, Servo.target(0, 15, 90, 180));
        assertEquals(0f, Servo.target(8, 8, 90, 90));
        assertEquals(.5f, Servo.velocity(359.85f, 0, 32), .001f);
        assertEquals(-32, Servo.velocity(0, -90, 32));
        assertEquals(0, Servo.velocity(270, -90, 32));
    }

    @Test
    void rpmBounds() {
        assertEquals(256, Control.step(250, 16, true));
        assertEquals(-256, Control.step(-254, -16, true));
        assertEquals(0, Control.step(0, -1, false));
        assertEquals(-32, Control.step(32, 0, true));
    }

    @Test
    void fuelValues() {
        assertTrue(Burner.high("bioethanol"));
        assertEquals(24000, Burner.duration("bioethanol"));
        assertEquals(4800, Burner.duration("seed_oil"));
        assertEquals(0, Burner.duration("water"));
        assertFalse(Burner.high("lava"));
    }

    @Test
    void statorsStayInPlane() {
        for (EnumFacing.Axis axis : EnumFacing.Axis.values()) {
            Set<BlockPos> ring = new HashSet<>();
            for (int i = 0; i < 8; i++) {
                BlockPos p = Special.Stator.offset(axis, i);
                assertTrue(ring.add(p));
                assertEquals(
                        0,
                        axis == EnumFacing.Axis.X
                                ? p.getX()
                                : axis == EnumFacing.Axis.Y ? p.getY() : p.getZ());
                assertEquals(i % 2 + 1, p.distanceSq(BlockPos.ORIGIN));
            }
        }
    }

    final Map<BlockPos, GridTile> nodes = new HashMap<>();

    GridTile node(Kind k, int x, int mode) {
        GridTile n = new GridTile(k);
        n.setPos(new BlockPos(x, 64, 0));
        n.mode = mode;
        nodes.put(n.getPos(), n);
        return n;
    }

    @Test
    void relayTransfersOnlyForwardWhenPowered() {
        GridTile a = node(Kind.CONNECTOR, 0, 1),
                relay = node(Kind.REDSTONE_RELAY, 6, 0),
                b = node(Kind.CONNECTOR, 11, 2);
        assertEquals("linked", a.connect(relay, 0, 0, WireType.COPPER));
        assertEquals("linked", relay.connect(b, 1, 0, WireType.GOLD));
        a.power.load(3000);
        WireGrid.distribute(a, 0, nodes::get, r -> false);
        assertEquals(0, b.power.getEnergyStored());
        WireGrid.distribute(a, 0, nodes::get, r -> true);
        WireGrid.distribute(a, 0, nodes::get, r -> true);
        assertEquals(256, b.power.getEnergyStored());
        assertEquals(2744, a.power.getEnergyStored());
        a.mode = 2;
        b.mode = 1;
        WireGrid.distribute(b, 1, nodes::get, r -> true);
        assertEquals(256, b.power.getEnergyStored());
    }

    @Test
    void wiresRoundTripAndDisconnect() {
        GridTile a = node(Kind.CONNECTOR, 0, 1),
                b = node(Kind.CONNECTOR, 16, 2),
                c = node(Kind.LARGE_CONNECTOR, 17, 0);
        assertEquals("tooFar", a.connect(c, 0, 0, WireType.GOLD));
        assertEquals("linked", a.connect(b, 0, 0, WireType.FESTIVE));
        assertEquals("already", a.connect(b, 0, 0, WireType.GOLD));
        a.power.load(777);
        NBTTagCompound tag = a.writeToNBT(new NBTTagCompound());
        GridTile copy = new GridTile();
        copy.readFromNBT(tag);
        assertEquals(a.kind, copy.kind);
        assertEquals(777, copy.power.getEnergyStored());
        assertEquals(1, copy.mode);
        assertEquals(WireType.FESTIVE, copy.unlink(b));
        assertNull(copy.unlink(b));
        assertTrue(b.links.isEmpty());
    }

    @Test
    void unloadedEndpointAndCycles() {
        GridTile a = node(Kind.CONNECTOR, 0, 1),
                b = node(Kind.CONNECTOR, 1, 0),
                c = node(Kind.CONNECTOR, 2, 0),
                d = node(Kind.CONNECTOR, 3, 2);
        a.connect(b, 0, 0, WireType.GOLD);
        b.connect(c, 0, 0, WireType.COPPER);
        c.connect(a, 0, 0, WireType.COPPER);
        c.connect(d, 0, 0, WireType.ELECTRUM);
        a.power.load(2000);
        nodes.remove(c.getPos());
        WireGrid.distribute(a, 0, nodes::get, r -> true);
        assertEquals(2000, a.power.getEnergyStored());
        nodes.put(c.getPos(), c);
        WireGrid.distribute(a, 1, nodes::get, r -> true);
        assertEquals(256, d.power.getEnergyStored());
        assertEquals(1744, a.power.getEnergyStored());
    }

    @Test
    void relayTerminalsMatchTheirPhysicalSockets() {
        for (EnumFacing face : EnumFacing.HORIZONTALS)
            for (boolean wall : new boolean[] {false, true})
                for (int port = 0; port <= 1; port++) {
                    net.minecraft.util.math.Vec3d p = Device.Relay.socket(face, wall, port);
                    assertEquals(port, Device.Relay.terminal(face, wall, p.x, p.z));
                }
        assertEquals(1, Device.Relay.terminal(EnumFacing.NORTH, true, .1, .5));
        assertEquals(1, Device.Relay.terminal(EnumFacing.NORTH, false, .5, .1));
    }

    @Test
    void servoOnlyPlacesAtConfiguredAngles() {
        assertTrue(Servo.releaseAt(ROTATE_PLACE, 270, -90, 45, 90));
        assertTrue(Servo.releaseAt(ROTATE_PLACE, 45, 45, 45, 90));
        assertFalse(Servo.releaseAt(ROTATE_PLACE, 0, 0, 45, 90));
        assertFalse(Servo.releaseAt(ROTATE_PLACE, 30, 30, 45, 90));
        assertFalse(Servo.releaseAt(ROTATE_PLACE, 45, -90, 45, 90));
        assertTrue(Servo.releaseAt(ROTATE_PLACE_RETURNED, 360, 0, 45, 90));
        assertFalse(Servo.releaseAt(ROTATE_PLACE_RETURNED, 3, 3, 45, 90));
        assertFalse(Servo.releaseAt(ROTATE_NEVER_PLACE, 270, -90, 45, 90));
        assertFalse(Servo.releaseAt(ROTATE_NEVER_PLACE, 0, 0, 45, 90));
        assertEquals(256, Control.step(200, 0, false));
    }
}
