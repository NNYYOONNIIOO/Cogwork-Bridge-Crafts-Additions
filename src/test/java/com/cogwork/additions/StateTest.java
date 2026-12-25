package com.cogwork.additions;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.cogworkbridge.content.fluids.SmartFluidPipeTileEntity;
import com.cogwork.cogworkbridge.kinetic.*;

import net.minecraft.init.*;
import net.minecraft.nbt.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.*;

import org.junit.jupiter.api.*;

import java.util.*;

class StateTest {
    @BeforeAll
    static void setup() {
        LogicTest.init();
    }

    @Test
    void servoRemembersItsTravelLimitsAndPlacementMode() {
        NBTTagCompound tag = new Servo.Tile().writeToNBT(new NBTTagCompound());
        tag.setInteger("LimitA", 120);
        tag.setInteger("LimitB", 40);
        tag.setInteger("RPM", 96);
        tag.setInteger("Placement", 2);
        tag.setInteger("FE", 4200);
        Servo.Tile loaded = new Servo.Tile();
        loaded.readFromNBT(tag);
        assertEquals(120, loaded.max);
        assertEquals(40, loaded.min);
        assertEquals(96, loaded.rpm);
        NBTTagCompound saved = loaded.writeToNBT(new NBTTagCompound());
        assertFalse(saved.hasKey("Placement"));
        assertEquals("ROTATE_PLACE_RETURNED", saved.getString("RotationMode"));
        assertEquals(4200, saved.getInteger("FE"));
    }

    @Test
    void networkMessagesRoundTripWithoutClientClasses() {
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        try {
            BlockPos pos = new BlockPos(-32107, 230, 847235);
            Control control = new Control(-1, pos, EnumFacing.EAST, -16);
            control.toBytes(buf);
            Control copy = new Control();
            copy.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            buf.clear();
            copy.toBytes(buf);
            assertEquals(-1, buf.readInt());
            assertEquals(pos.toLong(), buf.readLong());
            assertEquals(EnumFacing.EAST.ordinal(), buf.readByte());
            assertEquals(-16, buf.readByte());
            Inspection view = new Inspection();
            view.pos = pos;
            view.dimension = 1;
            view.stored = 80000;
            view.capacity = 2000000;
            view.rate = -480;
            view.progress = 67;
            view.stators = 27;
            buf.clear();
            view.toBytes(buf);
            Inspection report = new Inspection();
            report.fromBytes(buf);
            assertEquals(0, buf.readableBytes());
            assertEquals(pos, report.pos);
            assertEquals(1, report.dimension);
            assertEquals(80000, report.stored);
            assertEquals(2000000, report.capacity);
            assertEquals(-480, report.rate);
            assertEquals(67, report.progress);
            assertEquals(27, report.stators);
        } finally {
            buf.release();
        }
    }

    @Test
    void pumpPaysOnceForSimultaneousPushAndPull() {
        Pump p = new Pump();
        assertTrue(p.inlet.getTankProperties()[0].canFill());
        assertFalse(p.inlet.getTankProperties()[0].canDrain());
        assertFalse(p.outlet.getTankProperties()[0].canFill());
        assertTrue(p.outlet.getTankProperties()[0].canDrain());
        assertEquals(1000, p.inlet.fill(new FluidStack(FluidRegistry.WATER, 1200), true));
        assertNull(p.inlet.drain(50, true));
        assertNull(p.outlet.drain(1, true));
        p.power.load(60);
        assertEquals(16, p.outlet.drain(200, false).amount);
        assertEquals(60, p.power.getEnergyStored());
        assertNull(p.outlet.drain(new FluidStack(FluidRegistry.LAVA, 3), true));
        assertEquals(7, p.outlet.drain(7, true).amount);
        FluidTank receiver = new FluidTank(1000);
        assertEquals(9, FluidUtil.tryFluidTransfer(receiver, p.outlet, 1000, true).amount);
        assertEquals(45, p.power.getEnergyStored());
        assertNull(p.outlet.drain(1, true));
        Pump restored = new Pump();
        restored.readFromNBT(p.writeToNBT(new NBTTagCompound()));
        assertEquals(984, restored.inlet.getTankProperties()[0].getContents().amount);
        assertEquals(45, restored.power.getEnergyStored());
        restored.rpm = 0;
        assertNull(restored.outlet.drain(1, true));
        restored.rpm = 256;
        assertNull(restored.outlet.drain(1, true));
    }

    @Test
    void smartPipeFilterAppliesToEntireRoute() {
        SmartFluidPipeTileEntity pipe = new SmartFluidPipeTileEntity();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(
                "FluidFilter",
                new FluidStack(FluidRegistry.WATER, 1).writeToNBT(new NBTTagCompound()));
        pipe.readFromNBT(tag);
        Pump.Port route =
                new Pump.Port(BlockPos.ORIGIN, EnumFacing.NORTH, null, null)
                        .step(EnumFacing.SOUTH, pipe)
                        .step(EnumFacing.EAST, null);
        assertFalse(route.allows(new FluidStack(FluidRegistry.LAVA, 20)));
        assertTrue(route.allows(new FluidStack(FluidRegistry.WATER, 20)));
        assertFalse(route.allows(null));
    }

    @Test
    void strawAndRestrictedTankSurviveSaving() {
        Burner b = new Burner(null);
        FluidStack lava = new FluidStack(FluidRegistry.LAVA, 1000);
        assertEquals(0, b.fill(lava, true));
        NBTTagCompound init = new NBTTagCompound();
        init.setBoolean("Straw", true);
        b.deserializeNBT(init);
        assertEquals(0, b.fill(new FluidStack(FluidRegistry.WATER, 1), true));
        assertEquals(1000, b.fill(lava, true));
        assertNull(b.drain(100, true));
        assertEquals(100, b.drainInternal(100, true).amount);
        Burner loaded = new Burner(null);
        loaded.deserializeNBT(b.serializeNBT());
        assertEquals(900, loaded.getFluidAmount());
        assertTrue(loaded.canFillFluidType(lava));
        assertEquals(100, loaded.fill(lava, false));
        assertEquals(900, loaded.getFluidAmount());
    }

    @Test
    void pendingCutExistsOnlyUntilAcknowledgement() {
        UUID id = UUID.randomUUID();
        WireCuts cuts = new WireCuts("test");
        cuts.defer(id);
        cuts.defer(id);
        WireCuts loaded = new WireCuts("test");
        loaded.readFromNBT(cuts.writeToNBT(new NBTTagCompound()));
        assertFalse(loaded.consume(UUID.randomUUID()));
        assertTrue(loaded.consume(id));
        assertFalse(loaded.consume(id));
        cuts.readFromNBT(loaded.writeToNBT(new NBTTagCompound()));
        assertFalse(cuts.consume(id));
    }

    @Test
    void bankHasOneBudgetEvenWithMultipleTapsAndSplits() {
        Map<BlockPos, GridTile> cells = new HashMap<>();
        for (int i = 0; i < 3; i++) {
            GridTile cell = new GridTile(Kind.MODULAR_ACCUMULATOR);
            cell.setPos(new BlockPos(i, 0, 0));
            cells.put(cell.getPos(), cell);
        }
        GridTile first = cells.get(BlockPos.ORIGIN),
                second = cells.get(new BlockPos(1, 0, 0)),
                last = cells.get(new BlockPos(2, 0, 0));
        first.power.load(Settings.bankSize - 50);
        first.bank.discover((t, f) -> cells.get(t.getPos().offset(f)));
        assertEquals(Settings.bankSize * 3, second.bank.getMaxEnergyStored());
        assertEquals(5000, last.bank.receiveEnergy(10000, true));
        assertEquals(4000, first.bank.receiveEnergy(4000, false));
        assertEquals(1000, second.bank.receiveEnergy(9000, false));
        assertEquals(0, last.bank.receiveEnergy(1, true));
        assertEquals(5000, last.bank.extractEnergy(15000, false));
        assertEquals(0, first.bank.extractEnergy(5000, false));
        assertEquals(Settings.bankSize - 50, last.bank.getEnergyStored());
        int remaining = 0;
        for (GridTile cell : cells.values()) {
            GridTile copy = new GridTile();
            copy.readFromNBT(cell.writeToNBT(new NBTTagCompound()));
            assertEquals(Settings.bankSize, copy.bank.getMaxEnergyStored());
            remaining += copy.bank.getEnergyStored();
        }
        assertEquals(Settings.bankSize - 50, remaining);
    }

    @Test
    void motorDrivesRealResolverAndTripsOverstress() {
        Shaft motor = new Shaft(0, Kind.ELECTRIC_MOTOR),
                generator = new Shaft(1, Kind.ALTERNATOR),
                mill = new Shaft(2, Kind.ROLLING_MILL);
        motor.link(generator);
        NBTTagCompound saved = motor.tile.writeToNBT(new NBTTagCompound());
        saved.setInteger("Target", 256);
        saved.setInteger("FE", 960);
        motor.tile.readFromNBT(saved);
        motor.tile.tickMotor(false);
        assertFalse(motor.tile.isSource());
        saved.setInteger("FE", 5000);
        motor.tile.readFromNBT(saved);
        motor.tile.tickMotor(false);
        assertEquals(4520, motor.tile.writeToNBT(new NBTTagCompound()).getInteger("FE"));
        KineticNetwork network = KineticNetwork.agent().resolve(motor);
        assertEquals(16384f, network.getCapacity());
        assertEquals(16384f, network.getStress());
        assertFalse(network.isOverstressed());
        assertEquals(360, Power.generated(network.speedAt(generator)));
        generator.link(mill);
        network = KineticNetwork.agent().resolve(motor);
        assertEquals(18432f, network.getStress());
        assertTrue(network.isOverstressed());
        motor.tile.tickMotor(true);
        network = KineticNetwork.agent().resolve(motor);
        assertEquals(0, network.getCapacity());
        assertEquals(0, network.speedAt(generator));
        assertEquals(4520, motor.tile.writeToNBT(new NBTTagCompound()).getInteger("FE"));
    }

    // Only the adjacency is synthetic. Cogwork resolves the network, and the real
    // addition tiles supply source, capacity, effective rotation and stress.
    static final class Shaft implements NetworkParticipant {
        final DriveTile tile;
        final List<NetworkParticipant> links = new ArrayList<>();

        Shaft(int x, Kind k) {
            tile = new DriveTile(k);
            tile.setPos(new BlockPos(x, 0, 0));
        }

        void link(Shaft next) {
            links.add(next);
            next.links.add(this);
        }

        public List<NetworkParticipant> kineticNeighbours() {
            return links;
        }

        public BlockPos getNetworkPos() {
            return tile.getPos();
        }

        public void applyNetworkSpeed(float rpm, EnumFacing.Axis axis) {
            tile.applyNetworkSpeed(rpm, axis);
        }

        public double signTo(NetworkParticipant other) {
            return 1;
        }

        public boolean isNetworkSource() {
            return tile.isNetworkSource();
        }

        public boolean canConnectKinetics(
                EnumFacing side, NetworkParticipant src, EnumFacing from) {
            return true;
        }

        public float generatedSpeed() {
            return tile.generatedSpeed();
        }

        public EnumFacing.Axis generatedAxis() {
            return tile.generatedAxis();
        }

        public EnumFacing.Axis axis() {
            return tile.axis();
        }

        public float stressForNetwork() {
            return tile.stressForNetwork();
        }

        public float stressCapacity() {
            return tile.stressCapacity();
        }
    }
}
