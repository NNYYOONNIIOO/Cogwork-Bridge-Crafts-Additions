package com.cogwork.additions;

import com.cogwork.cogworkbridge.content.processing.AssemblyOperatorItemBlock;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

import org.apache.logging.log4j.Logger;

import java.util.LinkedHashMap;
import java.util.Map;

@Mod(
        modid = Additions.ID,
        name = "Cogwork Bridge Crafts & Additions",
        version = "0.1.0",
        acceptedMinecraftVersions = "[1.12.2]",
        dependencies = "required-after:cogworkbridge@[0.1.0-alpha,)")
@Mod.EventBusSubscriber(modid = Additions.ID)
public final class Additions {
    public static final String ID = "cogwork_bridge_crafts_additions";
    static final Map<String, Block> BLOCKS = new LinkedHashMap<>();
    static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    static final Map<String, SoundEvent> SOUNDS = new LinkedHashMap<>();
    static final CreativeTabs TAB =
            new CreativeTabs(ID) {
                public ItemStack createIcon() {
                    return stack("electric_motor");
                }
            };
    static final Potion SHOCK =
            new Potion(true, 15453236) {}.setPotionName("effect." + ID + ".shocking");
    static Logger log;

    static ResourceLocation id(String name) {
        return new ResourceLocation(ID, name);
    }

    static ItemStack stack(String name) {
        return new ItemStack(ITEMS.get(name));
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent e) {
        log = e.getModLog();
        Settings.load(e.getSuggestedConfigurationFile());
        Control.register();
        GameRegistry.registerTileEntity(DriveTile.class, id("drive"));
        GameRegistry.registerTileEntity(Servo.Tile.class, id("servo_motor"));
        GameRegistry.registerTileEntity(GridTile.class, id("grid"));
        GameRegistry.registerTileEntity(Pump.class, id("electric_pump"));
        GameRegistry.registerTileEntity(Coil.class, id("tesla_coil"));
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        Recipes.processing();
    }

    @SubscribeEvent
    public static void potions(RegistryEvent.Register<Potion> e) {
        e.getRegistry().register(SHOCK.setRegistryName(id("shocking")));
    }

    @SubscribeEvent
    public static void sounds(RegistryEvent.Register<SoundEvent> e) {
        for (String s :
                new String[] {
                    "electric_charge", "electric_motor_buzz", "little_zap", "loud_zap", "tesla_coil"
                }) {
            SoundEvent sound = new SoundEvent(id(s)).setRegistryName(id(s));
            e.getRegistry().register(sound);
            SOUNDS.put(s, sound);
        }
    }

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> e) {
        for (Kind k : Kind.values()) {
            Block b;
            switch (k) {
                case MODULAR_ACCUMULATOR:
                    b = new Device.Accumulator();
                    break;
                case SERVO_MOTOR:
                    b = new Servo();
                    break;
                case REDSTONE_RELAY:
                    b = new Device.Relay();
                    break;
                case ELECTRUM_BLOCK:
                case BIOMASS_PELLET_BLOCK:
                    b = new Special.Solid(k);
                    break;
                case CHOCOLATE_CAKE:
                case HONEY_CAKE:
                    b = new Special.Cake(k);
                    break;
                case BARBED_WIRE:
                    b = new Special.Wire();
                    break;
                case STATOR:
                    b = new Special.Stator();
                    break;
                case CONNECTOR:
                case SMALL_LIGHT_CONNECTOR:
                case LARGE_CONNECTOR:
                    b = new Device.Connector(k);
                    break;
                default:
                    b = new Device(k);
            }
            b.setRegistryName(id(k.key()))
                    .setTranslationKey(ID + "." + k.key())
                    .setCreativeTab(TAB);
            e.getRegistry().register(b);
            BLOCKS.put(k.key(), b);
        }
        Liquids.registerBlocks(e.getRegistry());
    }

    private static ItemBlock blockItem(String name, Block block) {
        if (name.equals(Kind.TESLA_COIL.key())) return new AssemblyOperatorItemBlock(block);
        if (!name.equals("biomass_pellet_block")) return new ItemBlock(block);
        return new ItemBlock(block) {
            @Override
            public int getItemBurnTime(ItemStack stack) {
                return 57600;
            }
        };
    }

    @SubscribeEvent
    public static void items(RegistryEvent.Register<Item> e) {
        BLOCKS.forEach((name, b) -> ITEMS.put(name, blockItem(name, b)));
        for (String name :
                ("diamond_grit biomass biomass_pellet electrum_ingot electrum_nugget electrum_sheet"
                     + " zinc_sheet copper_wire iron_wire gold_wire electrum_wire copper_rod"
                     + " iron_rod gold_rod electrum_rod brass_rod cake_base cake_base_baked straw")
                        .split(" ")) {
            ITEMS.put(name, new Materials.Part(name));
        }
        ITEMS.put("diamond_grit_sandpaper", new Materials.Grit());
        ITEMS.put("electrum_amulet", new Materials.Amulet());
        ITEMS.put("capacitor", new Materials.Capacitor());
        ITEMS.put("spool", new Spool(null));
        for (WireType t : WireType.values()) ITEMS.put(t.spool(), new Spool(t));
        Liquids.registerBuckets();
        ITEMS.forEach(
                (name, i) -> {
                    i.setRegistryName(id(name))
                            .setTranslationKey(ID + "." + name)
                            .setCreativeTab(TAB);
                    e.getRegistry().register(i);
                });
        Materials.ores();
    }
}
