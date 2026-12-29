package com.cogwork.additions;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.cogworkbridge.content.contraptions.bearing.MechanicalBearingTileEntity.RotationMode;
import com.cogwork.cogworkbridge.content.kinetics.config.KineticMachineConfig;
import com.cogwork.cogworkbridge.content.logistics.belt.BeltTileEntity;
import com.cogwork.cogworkbridge.registry.AllBlocks;
import com.cogwork.cogworkbridge.registry.AllItems;
import com.mojang.authlib.GameProfile;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.*;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.*;

import org.junit.jupiter.api.*;

import java.lang.reflect.Constructor;
import java.util.UUID;
import java.util.concurrent.Callable;

/** No server, chunks or disk: exercise the real activation, bearing tick and packet handlers. */
class InteractionTest {
    static class TestWorld extends World {
        IBlockState state;
        TileEntity tile;
        int signal;

        TestWorld() {
            super(
                    null,
                    new WorldInfo(new NBTTagCompound()),
                    new WorldProviderSurface(),
                    new Profiler(),
                    false);
        }

        void put(Kind kind, TileEntity t) {
            state = Additions.BLOCKS.get(kind.key()).getDefaultState();
            tile = t;
            tile.setWorld(this);
        }

        @Override
        protected IChunkProvider createChunkProvider() {
            return null;
        }

        @Override
        protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
            return false;
        }

        @Override
        public BlockPos getSpawnPoint() {
            return BlockPos.ORIGIN;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return state;
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return tile;
        }

        @Override
        public int getRedstonePower(BlockPos pos, EnumFacing side) {
            return side == EnumFacing.UP ? signal : 0;
        }

        @Override
        public void markChunkDirty(BlockPos p, TileEntity te) {}

        @Override
        public void updateComparatorOutputLevel(BlockPos p, net.minecraft.block.Block b) {}
    }

    static class Player extends EntityPlayer {
        TextComponentTranslation last;

        Player(World w) {
            super(w, new GameProfile(new UUID(0, 1), "Test"));
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public void sendStatusMessage(ITextComponent text, boolean aboveHotbar) {
            assertTrue(aboveHotbar);
            last = (TextComponentTranslation) text;
        }
    }

    @BeforeAll
    static void register() {
        RegistryTest.register();
    }

    private static boolean click(TestWorld world, Player user, boolean sneaking) {
        user.setSneaking(sneaking);
        user.last = null;
        return world.state
                .getBlock()
                .onBlockActivated(
                        world,
                        BlockPos.ORIGIN,
                        world.state,
                        user,
                        EnumHand.MAIN_HAND,
                        EnumFacing.EAST,
                        .5f,
                        .5f,
                        .5f);
    }

    @Test
    void coilPlacesTwoBlocksAboveProcessingSurfacesWithWorkingEndDown() {
        BlockPos base = new BlockPos(0, 64, 0);
        class PlacementWorld extends TestWorld {
            IBlockState above = net.minecraft.init.Blocks.AIR.getDefaultState();

            @Override
            public boolean isBlockLoaded(BlockPos p) {
                return true;
            }

            @Override
            public IBlockState getBlockState(BlockPos p) {
                if (base.equals(p)) return state;
                return base.up(2).equals(p)
                        ? above
                        : net.minecraft.init.Blocks.AIR.getDefaultState();
            }

            @Override
            public boolean mayPlace(
                    net.minecraft.block.Block block,
                    BlockPos p,
                    boolean ignore,
                    EnumFacing side,
                    net.minecraft.entity.Entity entity) {
                return base.up(2).equals(p);
            }

            @Override
            public boolean setBlockState(BlockPos p, IBlockState s, int flags) {
                assertEquals(base.up(2), p);
                above = s;
                return true;
            }
        }
        PlacementWorld world = new PlacementWorld();
        Player player = new Player(world);
        EnumHand hand = EnumHand.MAIN_HAND;
        ItemStack stack = new ItemStack(Additions.ITEMS.get(Kind.TESLA_COIL.key()), 2);
        player.setHeldItem(hand, stack);
        world.state = AllBlocks.DEPOT.getDefaultState();
        assertEquals(
                EnumActionResult.PASS,
                stack.getItem()
                        .onItemUseFirst(player, world, base, EnumFacing.EAST, .5f, 1, .5f, hand));
        assertEquals(
                EnumActionResult.SUCCESS,
                stack.getItem()
                        .onItemUseFirst(player, world, base, EnumFacing.UP, .5f, 1, .5f, hand));
        assertSame(Additions.BLOCKS.get(Kind.TESLA_COIL.key()), world.above.getBlock());
        assertEquals(EnumFacing.UP, world.above.getValue(Device.FACE));
        assertEquals(1, stack.getCount());
        assertEquals(
                EnumActionResult.FAIL,
                stack.getItem()
                        .onItemUseFirst(player, world, base, EnumFacing.UP, .5f, 1, .5f, hand));
        assertEquals(1, stack.getCount());
        world.above = net.minecraft.init.Blocks.AIR.getDefaultState();
        world.state = AllBlocks.BELT.getDefaultState();
        BeltTileEntity belt = new BeltTileEntity();
        world.tile = belt;
        belt.initialize(base, new BlockPos(0, 1, 1), 0, 3, true);
        assertEquals(
                EnumActionResult.PASS,
                stack.getItem()
                        .onItemUseFirst(player, world, base, EnumFacing.UP, .5f, 1, .5f, hand));
        belt.initialize(base, new BlockPos(0, 0, 1), 0, 3, true);
        player.capabilities.isCreativeMode = true;
        player.setSneaking(true);
        assertEquals(
                EnumActionResult.SUCCESS,
                stack.getItem().onItemUse(player, world, base, hand, EnumFacing.UP, .5f, 1, .5f));
        assertEquals(EnumFacing.UP, world.above.getValue(Device.FACE));
        assertEquals(1, stack.getCount());
    }

    @Test
    void inspectionFollowsBridgeGogglesWhenEquippedAndRemoved() {
        Player player = new Player(new TestWorld());
        ItemStack goggles = new ItemStack(AllItems.GOGGLES);
        player.setHeldItem(EnumHand.MAIN_HAND, goggles);
        assertFalse(Inspection.enabled(player));
        player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemStackToSlot(EntityEquipmentSlot.HEAD, goggles);
        assertTrue(Inspection.enabled(player));
        player.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
        assertFalse(Inspection.enabled(player));
    }

    @Test
    void sidePanelSurvivesServerTicksPacketsAndReload() {
        TestWorld w = new TestWorld();
        Servo.Tile server = new Servo.Tile(), client = new Servo.Tile();
        w.put(Kind.SERVO_MOTOR, server);
        KineticMachineConfig panel = KineticMachineConfig.forTile(server);
        assertSame(KineticMachineConfig.MECHANICAL_BEARING, panel);
        for (RotationMode mode : RotationMode.values()) {
            panel.write(server, mode.ordinal());
            for (int i = 0; i < 20; i++) server.update();
            assertEquals(mode, server.getRotationMode());
            assertEquals(mode.ordinal(), panel.read(server));
            client.onDataPacket(null, server.getUpdatePacket());
            assertEquals(mode, client.getRotationMode());
            NBTTagCompound save = server.writeToNBT(new NBTTagCompound());
            assertFalse(save.hasKey("Placement"));
            Servo.Tile reloaded = new Servo.Tile();
            reloaded.readFromNBT(save);
            assertEquals(mode, reloaded.getRotationMode());
        }
    }

    @Test
    void theChosenModeControlsTheActualBearingRelease() {
        TestWorld w = new TestWorld();
        for (RotationMode mode : RotationMode.values()) {
            for (int signal : new int[] {0, 8, 15}) {
                w.signal = signal;
                Servo.Tile servo = new Servo.Tile();
                NBTTagCompound save = servo.writeToNBT(new NBTTagCompound());
                save.setBoolean("Assembled", true);
                save.setFloat("Angle", signal * 6f);
                save.setInteger("FE", 1000);
                servo.readFromNBT(save);
                w.put(Kind.SERVO_MOTOR, servo);
                KineticMachineConfig.MECHANICAL_BEARING.write(servo, mode.ordinal());
                servo.update();
                boolean released =
                        mode == RotationMode.ROTATE_PLACE && signal == 15
                                || mode == RotationMode.ROTATE_PLACE_RETURNED && signal == 0;
                assertEquals(!released, servo.isAssembled(), mode + " at signal " + signal);
                if (!released) {
                    servo.toggleAssembly();
                    servo.update();
                    assertFalse(servo.isAssembled(), "Manual release must remain possible");
                }
            }
        }
    }

    @Test
    void oldPlacementValuesMigrateOnlyOnce() {
        RotationMode[] modes = {
            RotationMode.ROTATE_NEVER_PLACE,
            RotationMode.ROTATE_PLACE,
            RotationMode.ROTATE_PLACE_RETURNED
        };
        for (int i = 0; i < modes.length; i++) {
            NBTTagCompound old = new Servo.Tile().writeToNBT(new NBTTagCompound());
            old.setString("RotationMode", RotationMode.ROTATE_NEVER_PLACE.name());
            old.setInteger("Placement", i);
            Servo.Tile servo = new Servo.Tile();
            servo.readFromNBT(old);
            assertEquals(modes[i], servo.getRotationMode());
            RotationMode next = modes[(i + 1) % 3];
            servo.setRotationMode(next);
            NBTTagCompound saved = servo.writeToNBT(old);
            assertFalse(saved.hasKey("Placement"));
            servo.readFromNBT(saved);
            assertEquals(next, servo.getRotationMode());
        }
    }

    @Test
    void shiftRightClickCannotCycleOrAssembleTheServo() {
        TestWorld w = new TestWorld();
        Servo.Tile servo = new Servo.Tile();
        w.put(Kind.SERVO_MOTOR, servo);
        Player user = new Player(w);
        for (RotationMode mode : RotationMode.values()) {
            servo.setRotationMode(mode);
            assertFalse(click(w, user, true));
            assertNull(user.last);
            assertEquals(mode, servo.getRotationMode());
        }
        assertTrue(click(w, user, false));
        assertEquals(Additions.ID + ".status", user.last.getKey());
        assertArrayEquals(new Object[] {0, Settings.motorSize, 32}, user.last.getFormatArgs());
    }

    @Test
    @SuppressWarnings("unchecked")
    void emptyHandReportsEnergyAndSpeedWithoutChangingMachineSettings() throws Exception {
        TestWorld w = new TestWorld();
        Player user = new Player(w);
        // Forge normally injects this token during launch. Only Capability.cast is used here.
        Capability<IEnergyStorage> previous = CapabilityEnergy.ENERGY;
        Constructor<?> token =
                Capability.class.getDeclaredConstructor(
                        String.class, Capability.IStorage.class, Callable.class);
        token.setAccessible(true);
        try {
            CapabilityEnergy.ENERGY =
                    (Capability<IEnergyStorage>)
                            token.newInstance(IEnergyStorage.class.getName(), null, null);
            DriveTile motor = new DriveTile(Kind.ELECTRIC_MOTOR);
            w.put(Kind.ELECTRIC_MOTOR, motor);
            motor.getCapability(CapabilityEnergy.ENERGY, null).receiveEnergy(345, false);
            assertTrue(click(w, user, false));
            assertEquals(Additions.ID + ".status", user.last.getKey());
            assertArrayEquals(
                    new Object[] {345, Settings.motorSize, 32}, user.last.getFormatArgs());
            assertEquals(32, motor.displaySpeed());
            assertTrue(click(w, user, true));
            assertEquals(-32, motor.displaySpeed());
            GridTile node = new GridTile(Kind.CONNECTOR);
            w.put(Kind.CONNECTOR, node);
            assertTrue(click(w, user, false));
            assertEquals(0, node.mode);
            assertEquals(Additions.ID + ".mode0", user.last.getKey());
            assertTrue(click(w, user, true));
            assertEquals(1, node.mode);
            assertTrue(click(w, user, false));
            assertEquals(1, node.mode);
            w.put(Kind.TESLA_COIL, new Coil());
            assertTrue(click(w, user, false));
            assertEquals(Additions.ID + ".status", user.last.getKey());
            w.put(Kind.ROLLING_MILL, new DriveTile(Kind.ROLLING_MILL));
            assertTrue(click(w, user, false));
            assertEquals(Additions.ID + ".speed", user.last.getKey());
        } finally {
            CapabilityEnergy.ENERGY = previous;
        }
    }
}
