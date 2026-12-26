package ferroworks.mod;

import ferroworks.core.Card;
import ferroworks.core.Catalog;
import ferroworks.core.Dir;
import ferroworks.core.Proto;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Shape;
import ferroworks.core.robot.LogisticChest.Role;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Turret;
import ferroworks.core.swarm.Species;
import ferroworks.core.swarm.Worm;
import ferroworks.mod.block.DepositBlock;
import ferroworks.mod.block.JoiningItem;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.block.MachineItem;
import ferroworks.mod.block.OilSeepBlock;
import ferroworks.mod.block.TarBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.card.CardItem;
import ferroworks.mod.armor.Armory;
import ferroworks.mod.combat.Arsenal;
import ferroworks.mod.link.PipeFluid;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.ResearchedRecipe;
import ferroworks.mod.robot.Robots;
import ferroworks.mod.swarm.Acid;
import ferroworks.mod.swarm.MeterItem;
import ferroworks.mod.swarm.NestBlock;
import ferroworks.mod.swarm.RepairItem;
import ferroworks.mod.swarm.Skitter;
import ferroworks.mod.swarm.WormMob;
import ferroworks.mod.worldgen.CraterFeature;
import ferroworks.mod.worldgen.DepositFeature;
import ferroworks.mod.worldgen.TarPoolFeature;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Every block and item, together with the numbers of the machines. */
public final class Content {
    private Content() {}

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Ferroworks.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ferroworks.ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Ferroworks.ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Ferroworks.ID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Ferroworks.ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Ferroworks.ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ferroworks.ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Ferroworks.ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, Ferroworks.ID);
    private static final DeferredRegister<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> STRUCTURE_PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, Ferroworks.ID);

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Ferroworks.ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, Ferroworks.ID);

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Ferroworks.ID);

    private static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Ferroworks.ID);
    private static final DeferredRegister<Fluid> PIPED = DeferredRegister.create(Registries.FLUID, Ferroworks.ID);

    /** Machine blocks by the name of their type, in the order of the creative tab. */
    public static final Map<String, DeferredBlock<MachineBlock>> MACHINES = new LinkedHashMap<>();
    /** Deposit blocks and the item that each one gives. */
    public static final Map<DeferredBlock<DepositBlock>, Supplier<Item>> DEPOSITS = new LinkedHashMap<>();
    private static final List<DeferredItem<?>> TAB = new ArrayList<>();

    /** Mined from void crystal deposits on the outer End islands. */
    public static final DeferredItem<FieldManualItem> FIELD_MANUAL = ITEMS.register("field_manual", () -> new FieldManualItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> VOID_CRYSTAL = ITEMS.registerSimpleItem("void_crystal", new Item.Properties().stacksTo(99));
    /** Deposit blocks of the Nether and the End, which are not part of {@link #DEPOSITS} of the Overworld. */
    public static final List<DeferredBlock<DepositBlock>> OUTPOSTS = new ArrayList<>();
    private static final DeferredItem<Item> RAW_TIN = ITEMS.registerSimpleItem("raw_tin");
    /** Electric drills need sulfuric acid to get it out of the ground. */
    public static final DeferredItem<Item> RAW_URANIUM = ITEMS.registerSimpleItem("raw_uranium");
    /** What reactors burn, and what is left of it. */
    public static final DeferredItem<Item> FUEL_CELL = ITEMS.registerSimpleItem("fuel_cell", new Item.Properties().stacksTo(50)),
            USED_CELL = ITEMS.registerSimpleItem("used_fuel_cell", new Item.Properties().stacksTo(50));

    public static final Supplier<DataComponentType<Blueprint>> BLUEPRINT_DATA = COMPONENTS.registerComponentType("blueprint",
            b -> b.persistent(Blueprint.CODEC).networkSynchronized(Blueprint.STREAM).cacheEncoding());
    public static final DeferredItem<BlueprintItem> BLUEPRINT = ITEMS.register("blueprint", () -> new BlueprintItem(new Item.Properties().stacksTo(1)));

    /** Makes one machine out of the blocks around a control block. */
    /** Red and green circuit wires. */
    public static final DeferredItem<ferroworks.mod.block.WireItem> RED_WIRE = ITEMS.register("red_wire", () -> new ferroworks.mod.block.WireItem(new Item.Properties().stacksTo(16), 0)),
            GREEN_WIRE = ITEMS.register("green_wire", () -> new ferroworks.mod.block.WireItem(new Item.Properties().stacksTo(16), 1));
    public static final DeferredItem<JoiningItem> JOINING_WRENCH = ITEMS.register("joining_wrench", () -> new JoiningItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<RepairItem> REPAIR_KIT = ITEMS.register("repair_kit", () -> new RepairItem(new Item.Properties().durability(30)));

    /** All science packs, in the order of the slots in a lab. New ones go at the end. */
    public static final List<DeferredItem<Item>> PACKS = List.of(ITEMS.registerSimpleItem("red_science"), ITEMS.registerSimpleItem("green_science"),
            ITEMS.registerSimpleItem("blue_science"), ITEMS.registerSimpleItem("purple_science"), ITEMS.registerSimpleItem("yellow_science"),
            ITEMS.registerSimpleItem("space_science_pack"));

    /** Magazines and the damage of each shot, in points. */
    public static final Map<DeferredItem<Item>, Integer> AMMO = new LinkedHashMap<>();

    /** Upgrade cards and what each of them does, in the order of the list on machine screens. */
    public static final Map<DeferredItem<CardItem>, Card> CARDS = new LinkedHashMap<>();

    public static final Map<Species, Supplier<EntityType<Skitter>>> SKITTERS = new EnumMap<>(Species.class);
    /** Fluids in the order of their numbers on machine screens. New ones go at the end. */
    public static final List<String> FLUIDS = List.of("water", "steam", "crude_oil", "heavy_oil", "light_oil", "petroleum_gas",
            "hot_steam", "used_steam", "sulfuric_acid", "lubricant");
    /** The same fluids for pipes of other mods, except for water, which Minecraft has itself. */
    public static final Map<String, Supplier<Fluid>> PIPE_FLUIDS = new LinkedHashMap<>();
    /** Their colours on screens and in tanks. */
    public static final Map<String, Integer> FLUID_COLORS = Map.of("steam", 0xFFDEE0E6, "crude_oil", 0xFF221E22, "heavy_oil", 0xFFB24A22,
            "light_oil", 0xFFE8B43E, "petroleum_gas", 0xFF9654BE, "hot_steam", 0xFFF6FBFF, "used_steam", 0xFFB4BCC8, "sulfuric_acid", 0xFFD8E04A,
            "lubricant", 0xFF4FA83C);
    /** Fluids that fit in barrels. Each has an item called after it. */
    public static final List<String> BARRELS = List.of("water", "crude_oil", "heavy_oil", "light_oil", "petroleum_gas", "sulfuric_acid", "lubricant");
    public static final DeferredBlock<OilSeepBlock> OIL_SEEP = BLOCKS.register("oil_seep", () -> new OilSeepBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1, 3_600_000).sound(SoundType.MUD).noLootTable().pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<Block> OILY_GROUND = BLOCKS.registerSimpleBlock("oily_ground",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.6F).sound(SoundType.MUD));

    /** The ground of the Ashen Craters. */
    public static final DeferredBlock<ColoredFallingBlock> ASH = BLOCKS.register("ash", () -> new ColoredFallingBlock(new ColorRGBA(0x55504E),
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.4F).sound(SoundType.SAND)));
    public static final DeferredBlock<Block> ASH_ROCK = BLOCKS.registerSimpleBlock("ash_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GRAY).strength(1.5F, 6).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE));

    /** The ground of the Rust Flats. */
    public static final DeferredBlock<Block> RUST_SOIL = BLOCKS.registerSimpleBlock("rust_soil",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(0.5F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<Block> RUST_ROCK = BLOCKS.registerSimpleBlock("rust_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.5F, 6).requiresCorrectToolForDrops().sound(SoundType.STONE));
    /** Fills the pools of the Tar Basin. */
    public static final DeferredBlock<TarBlock> TAR = BLOCKS.register("tar", () -> new TarBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.8F).sound(SoundType.HONEY_BLOCK).speedFactor(0.35F).jumpFactor(0.5F)));

    public static final DeferredBlock<NestBlock> NEST = BLOCKS.register("nest", () -> new NestBlock(nestProperties().strength(15, 20).lightLevel(s -> 5)));
    public static final DeferredBlock<Block> NEST_CRUST = BLOCKS.registerSimpleBlock("nest_crust", nestProperties().strength(1.5F, 6));

    private static BlockBehaviour.Properties nestProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.CRIMSON_NYLIUM).sound(SoundType.HONEY_BLOCK).noLootTable().pushReaction(PushReaction.BLOCK);
    }

    /** Locomotives, cargo wagons and fluid wagons, which are put on rails and are no blocks. */
    public static final DeferredItem<ferroworks.mod.block.RollingItem> LOCOMOTIVE = ITEMS.register("locomotive", () -> new ferroworks.mod.block.RollingItem(new Item.Properties().stacksTo(16), "locomotive")),
            CARGO_WAGON = ITEMS.register("cargo_wagon", () -> new ferroworks.mod.block.RollingItem(new Item.Properties().stacksTo(16), "cargo_wagon")),
            FLUID_WAGON = ITEMS.register("fluid_wagon", () -> new ferroworks.mod.block.RollingItem(new Item.Properties().stacksTo(16), "fluid_wagon"));

    static {
        for (String name : FLUIDS) {
            if (name.equals("water")) continue;
            boolean gas = name.endsWith("steam") || name.equals("petroleum_gas");
            int kelvin = switch (name) {
                case "steam" -> 438;
                case "hot_steam" -> 773;
                case "used_steam" -> 373;
                default -> 300;
            };
            Supplier<FluidType> type = FLUID_TYPES.register(name, () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid." + Ferroworks.ID + "." + name).density(gas ? -100 : 900).temperature(kelvin)));
            PIPE_FLUIDS.put(name, PIPED.register(name, () -> new PipeFluid(type)));
        }
        TAB.add(BLUEPRINT);
        TAB.add(ITEMS.register("pollution_meter", () -> new MeterItem(new Item.Properties().stacksTo(1))));
        TAB.add(FIELD_MANUAL);
        TAB.add(REPAIR_KIT);
        TAB.add(JOINING_WRENCH);
        TAB.add(RED_WIRE);
        TAB.add(GREEN_WIRE);
        TAB.add(LOCOMOTIVE);
        TAB.add(CARGO_WAGON);
        TAB.add(FLUID_WAGON);
        TAB.addAll(PACKS);
        AMMO.put(ITEMS.registerSimpleItem("magazine"), 5);
        AMMO.put(ITEMS.registerSimpleItem("piercing_magazine"), 8);
        TAB.addAll(AMMO.keySet());
        card("speed_card", new Card(20, 50, 0, 0));
        card("speed_card_2", new Card(30, 60, 0, 0));
        card("speed_card_3", new Card(50, 70, 0, 0));
        card("efficiency_card", new Card(0, -30, 0, 0));
        card("efficiency_card_2", new Card(0, -40, 0, 0));
        card("efficiency_card_3", new Card(0, -50, 0, 0));
        card("productivity_card", new Card(-5, 40, 5, 4));
        card("productivity_card_2", new Card(-10, 60, 7, 6));
        card("productivity_card_3", new Card(-15, 80, 10, 10));
        TAB.addAll(CARDS.keySet());
        TAB.add(RAW_TIN);
        // Belt speed is in 1/256 block per tick; 24 is 15 items per second.
        machine(Proto.belt("transport_belt", 24).health(150));
        machine(Proto.belt("fast_transport_belt", 48).health(160));
        machine(Proto.belt("express_transport_belt", 72).health(170));
        machine(Proto.underground("underground_belt", 24, 4).health(150));
        machine(Proto.underground("fast_underground_belt", 48, 6).health(160));
        machine(Proto.underground("express_underground_belt", 72, 8).health(170));
        machine(Proto.splitter("splitter", 24).health(170));
        machine(Proto.splitter("fast_splitter", 48).health(180));
        machine(Proto.splitter("express_splitter", 72).health(190));
        machine(Proto.inserter("burner_inserter", swing(13), 1, 94_200, 0, true).health(100));
        machine(Proto.inserter("inserter", swing(14), 1, 13_200, 400, false).health(150));
        machine(Proto.inserter("long_inserter", swing(20), 2, 18_000, 400, false).health(160));
        machine(Proto.inserter("fast_inserter", swing(40), 1, 46_200, 500, false).health(150));
        machine(Proto.inserter("bulk_inserter", swing(40), 1, 132_000, 1_000, false).hand(8).health(160));
        machine(Proto.chest("wooden_chest", 16).health(100));
        machine(Proto.chest("iron_chest", 32).health(200));
        machine(Proto.chest("steel_chest", 48).health(350));
        machine(Proto.drill("burner_drill", 250, 1, 150_000, true, 12_000).health(150));
        machine(Proto.drill("electric_drill", 500, 2, 90_000, false, 10_000).health(300).slots(3));
        machine(Proto.furnace("stone_furnace", 1000, 90_000, true, 2_000).health(200));
        machine(Proto.furnace("steel_furnace", 2000, 90_000, true, 4_000).health(300));
        machine(Proto.furnace("electric_furnace", 2000, 180_000, false, 1_000).health(350).slots(2));
        machine(Proto.crafter("alloy_kiln", 1000, 90_000, true, "alloying", 2_000).health(200));
        machine(Proto.crafter("assembler", 500, 75_000, false, "crafting", 4_000).health(300));
        machine(Proto.crafter("assembler_2", 750, 150_000, false, "crafting", 3_000).health(350).slots(2)
                .ports(List.of(Dir.SOUTH), List.of()));
        machine(Proto.crafter("assembler_3", 1250, 375_000, false, "crafting", 2_000).health(400).slots(4)
                .ports(List.of(Dir.SOUTH), List.of()));
        machine(Proto.frame("alloy_frame").health(350));
        // One of them serves the fastest belt, 45 items a second.
        machine(Proto.port("input_block", false).health(350));
        machine(Proto.port("output_block", true).health(350));
        // Two blocks wide on every side. Their speed and power come from the five machines that are joined.
        machine(Proto.furnace("furnace_bank", 1000, 90_000, true, 2_000).shape(Shape.JOINED).health(300));
        machine(Proto.crafter("kiln_bank", 1000, 90_000, true, "alloying", 2_000).shape(Shape.JOINED).health(300));
        machine(Proto.control("assembly_hall", "crafting").health(400).slots(2));
        machine(Proto.casing("steel_casing", false).health(400));
        machine(Proto.casing("firebrick_casing", false).health(400));
        machine(Proto.casing("machine_glass", true).health(300));
        // Numbers of the big machines are for each electric furnace, refinery or turbine that they replace, with a fifth
        // less power. First the cubes with one core, which are worth four small machines.
        machine(Proto.furnace("large_electric_furnace", 2000, 144_000, false, 1_000).slots(2).shape(Shape.OVEN).health(400));
        machine(Proto.inner("heating_core", Shape.Cell.HEATER).health(300));
        machine(Proto.drill("large_electric_drill", 500, 2, 72_000, false, 10_000).slots(3).shape(Shape.MINE).health(400));
        machine(Proto.inner("drill_head", Shape.Cell.BIT).health(300));
        machine(Proto.lab("large_lab", 1000, 48_000).slots(2).shape(Shape.STUDY).health(400));
        machine(Proto.inner("research_lens", Shape.Cell.LENS).health(300));
        machine(Proto.pumpjack("large_pumpjack", 1000, 72_000, 10_000).slots(2).shape(Shape.WELL).health(400));
        machine(Proto.inner("pump_plunger", Shape.Cell.PLUNGER).health(300));
        // A single item that puts down all of its blocks at once.
        machine(Proto.pumpjack("giant_pumpjack", 1000, 72_000, 10_000).slots(3).shape(Shape.GIANT).health(1200));
        brought(Proto.outlet("giant_outlet"));
        brought(Proto.inner("giant_skid", Shape.Cell.SKID));
        brought(Proto.inner("giant_mast", Shape.Cell.MAST));
        machine(Proto.crafter("large_chemical_plant", 1000, 168_000, false, "chemistry", 4_000).slots(3).shape(Shape.MIXER).health(400));
        machine(Proto.crafter("large_centrifuge", 1000, 280_000, false, "centrifuging", 4_000).slots(2).shape(Shape.CENTRIFUGE).health(400));
        machine(Proto.inner("centrifuge_rotor", Shape.Cell.ROTOR).health(300));
        // Whatever makes power gives as much as the small machines that it replaces.
        machine(Proto.fluid("large_boiler", Kind.BOILER, 1_800_000, true, 30_000).shape(Shape.BOILER).health(400));
        machine(Proto.inner("firebox", Shape.Cell.FIREBOX).health(300));
        machine(Proto.fluid("large_steam_engine", Kind.ENGINE, 900_000, false, 0).shape(Shape.ENGINE).health(500));
        machine(Proto.inner("crankshaft", Shape.Cell.CRANK).health(300));
        machine(Proto.fluid("large_heat_exchanger", Kind.EXCHANGER, 10_000_000, false, 0).shape(Shape.EXCHANGER).health(400));
        machine(Proto.inner("tube_bundle", Shape.Cell.TUBES).health(300));
        machine(Proto.furnace("blast_furnace", 2000, 144_000, false, 1_000).slots(2).shape(Shape.FURNACE).health(500));
        machine(Proto.inner("heating_coil", Shape.Cell.COIL).health(300));
        machine(Proto.crafter("distillation_tower", 1000, 336_000, false, "oil_processing", 6_000).slots(3).shape(Shape.TOWER).health(500));
        machine(Proto.inner("distillation_tray", Shape.Cell.TRAY).health(300));
        machine(Proto.crafter("chemical_reactor", 1000, 168_000, false, "chemistry", 4_000).slots(3).shape(Shape.VESSEL).health(500));
        machine(Proto.inner("stirrer", Shape.Cell.STIRRER).health(300));
        machine(Proto.crafter("assembly_line", 750, 120_000, false, "crafting", 3_000).slots(2).shape(Shape.LINE).health(500));
        machine(Proto.inner("line_track", Shape.Cell.TRACK).health(300));
        machine(Proto.inner("robot_arm", Shape.Cell.ARM).health(300));
        machine(Proto.turbine("steam_turbine", 1_800_000).health(500));
        machine(Proto.inner("turbine_shaft", Shape.Cell.SHAFT).health(300));
        machine(Proto.inner("turbine_blade", Shape.Cell.BLADE).health(300));
        machine(Proto.vat("big_tank", 25_000).health(500));
        // One column of four channels makes 40 MW, and as much again for each column beside it.
        machine(Proto.shield("reactor_casing").health(1000));
        machine(Proto.reactor("nuclear_reactor", 10_000_000).health(1000));
        machine(Proto.inner("fuel_channel", Shape.Cell.FUEL).health(500));
        machine(Proto.inner("control_rod", Shape.Cell.ROD).health(500));
        machine(Proto.fluid("heat_pipe", Kind.HEAT_PIPE, 0, false, 0).health(200));
        machine(Proto.fluid("heat_exchanger", Kind.EXCHANGER, 10_000_000, false, 0).health(200));
        machine(Proto.casing("concrete_casing", false).health(600));
        machine(Proto.cooler("cooling_tower", 60).health(600));
        machine(Proto.inner("cooling_fins", Shape.Cell.FIN).health(300));
        machine(Proto.fluid("offshore_pump", Kind.PUMP, 0, false, 0).health(150));
        machine(Proto.fluid("pipe", Kind.PIPE, 0, false, 0).health(100));
        machine(Proto.mover("fluid_pump", 1200, 30_000).health(180));
        machine(Proto.fluid("boiler", Kind.BOILER, 1_800_000, true, 30_000).health(200));
        machine(Proto.fluid("steam_engine", Kind.ENGINE, 900_000, false, 0).health(400));
        machine(Proto.tunnel("underground_pipe", 10).health(150));
        machine(Proto.tank("storage_tank", 25_000).health(500));
        machine(Proto.pumpjack("pumpjack", 1000, 90_000, 10_000).health(200).slots(2));
        machine(Proto.crafter("oil_refinery", 1000, 420_000, false, "oil_processing", 6_000).slots(3).health(350)
                .ports(List.of(Dir.SOUTH, Dir.DOWN), List.of(Dir.EAST, Dir.NORTH, Dir.WEST)));
        machine(Proto.crafter("chemical_plant", 1000, 210_000, false, "chemistry", 4_000).slots(3).health(300)
                .ports(List.of(Dir.SOUTH, Dir.DOWN), List.of(Dir.UP)));
        machine(Proto.crafter("centrifuge", 1000, 350_000, false, "centrifuging", 4_000).health(350).slots(2));
        machine(Proto.lab("lab", 1000, 60_000).health(150).slots(2));
        machine(Proto.beacon("beacon", 1500, 3, 480_000).health(200).slots(2));
        // Wire reach is in quarter blocks.
        machine(Proto.pole("small_pole", 30, 5).health(100));
        machine(Proto.pole("medium_pole", 36, 7).health(100));
        // The longest wire of all, and the largest area.
        machine(Proto.pole("big_pole", 128, 5).health(150));
        machine(Proto.pole("substation", 72, 17).health(200));
        machine(Proto.solar("solar_panel", 60_000).health(200));
        machine(Proto.battery("accumulator", 300_000, 5_000).health(150));
        machine(Proto.battery("battery_bank", 300_000, 5_000).shape(Shape.BANK).health(500));
        machine(Proto.inner("battery_cell", Shape.Cell.CELL).health(300));
        machine(Proto.coupler("power_coupler", 10_000_000).health(200));
        machine(Proto.turret("gun_turret", 2, 18).health(400));
        // 800 kW while it charges its capacitor, 24 kW while it waits, and 800 kJ for each shot.
        machine(Proto.turret("laser_turret", 12, 24).category(Turret.LASER).power(800_000, 24_000).health(1000));
        machine(Proto.turret("flamethrower_turret", 6, 12).category(Turret.FLAME).health(1400));
        machine(Proto.wall("wall").health(350));
        machine(Proto.combinator("constant_combinator", "").health(150));
        machine(Proto.combinator("arithmetic_combinator", ferroworks.core.node.Combinator.ARITHMETIC).health(150));
        machine(Proto.combinator("decider_combinator", ferroworks.core.node.Combinator.DECIDER).health(150));
        // Rails join the rails on their four sides. Locomotives and wagons are items that are put on rails.
        machine(Proto.railway("rail", Kind.RAIL).health(200));
        machine(Proto.railway("train_stop", Kind.TRAIN_STOP).health(250));
        machine(Proto.railway("rail_signal", Kind.RAIL_SIGNAL).health(150));
        // 4 MW while it builds rocket parts, a fortieth of that while it waits.
        machine(Proto.rocketSilo("rocket_silo", 4_000_000).health(2000));
        for (Role role : Role.values()) machine(Proto.chest(Robots.chest(role), 48, role).health(350));
        // Areas of 50 and 110 blocks across. The four pads together give 2 MW.
        machine(Proto.roboport("roboport", 25, 55, 2_100_000).health(500));
        TAB.add(ITEMS.registerSimpleBlockItem(NEST));
        TAB.add(ITEMS.registerSimpleBlockItem(NEST_CRUST));
        skitter(Species.SMALL, 0.7F, 0.5F, 0x4E4234);
        skitter(Species.MEDIUM, 0.9F, 0.7F, 0x4A2622);
        skitter(Species.BIG, 0.98F, 1, 0x2C3A4E);
        skitter(Species.GIANT, 1.4F, 1.5F, 0x2A3A26);
        deposit("iron_deposit", () -> Items.RAW_IRON, MapColor.COLOR_LIGHT_BLUE);
        deposit("copper_deposit", () -> Items.RAW_COPPER, MapColor.COLOR_ORANGE);
        deposit("coal_deposit", () -> Items.COAL, MapColor.COLOR_BLACK);
        deposit("stone_deposit", () -> Items.COBBLESTONE, MapColor.SAND);
        deposit("tin_deposit", () -> RAW_TIN.get(), MapColor.COLOR_LIGHT_GRAY);
        deposit("uranium_deposit", RAW_URANIUM, MapColor.COLOR_LIGHT_GREEN);
        outpost("nether_quartz_deposit", () -> Items.QUARTZ, MapColor.COLOR_RED, 0);
        outpost("brimstone_deposit", () -> ITEMS_BY_NAME("sulfur"), MapColor.COLOR_YELLOW, 3);
        outpost("ancient_debris_vein", () -> Items.ANCIENT_DEBRIS, MapColor.COLOR_BLACK, 0);
        outpost("void_crystal_deposit", VOID_CRYSTAL, MapColor.COLOR_PURPLE, 7);
        TAB.add(ITEMS.registerSimpleBlockItem(OIL_SEEP));
        TAB.add(ITEMS.registerSimpleBlockItem(OILY_GROUND));
        for (String name : List.of("stone_brick", "iron_plate", "copper_plate", "tin_plate", "bronze_plate", "steel_plate", "iron_gear", "iron_stick", "copper_cable", "circuit",
                "plastic", "sulfur", "solid_fuel", "advanced_circuit", "engine_unit", "battery", "processing_unit", "electric_engine_unit", "light_structure", "rocket_fuel", "rocket_control_unit", "satellite", "train_rail", "uranium_235", "uranium_238")) {
            Item.Properties many = new Item.Properties().stacksTo(99);
            // The old train rail item stays registered, so that stacks in old saves still load, but it is no longer in the creative tab:
            // the placeable rail is the only rail item, and old train rails can be crafted into rails.
            if (name.equals("train_rail")) ITEMS.register(name, () -> new HintItem(many, name));
            else TAB.add(ITEMS.registerSimpleItem(name, many));
        }
        TAB.addAll(List.of(RAW_URANIUM, FUEL_CELL, USED_CELL, VOID_CRYSTAL));
        TAB.add(ITEMS.registerSimpleItem("barrel", new Item.Properties().stacksTo(16)));
        for (String fluid : BARRELS) TAB.add(ITEMS.registerSimpleItem(fluid + "_barrel", new Item.Properties().stacksTo(16)));
        // As fast to walk on as in the game that this one follows: 40% and 50% more than on other ground.
        floor("concrete", 1.2375F);
        floor("hazard_concrete", 1.2375F);
        floor("refined_concrete", 1.277F);
        floor("refined_hazard_concrete", 1.277F);
        for (DeferredBlock<?> b : List.of(ASH, ASH_ROCK, RUST_SOIL, RUST_ROCK, TAR)) TAB.add(ITEMS.registerSimpleBlockItem(b));
    }

    // ---- Combat ----

    public static final Map<Worm, Supplier<EntityType<WormMob>>> WORMS = new EnumMap<>(Worm.class);
    public static final Supplier<EntityType<Acid>> ACID = ENTITIES.register("acid", () -> EntityType.Builder.<Acid>of(Acid::new, MobCategory.MISC)
            .sized(0.3F, 0.3F).clientTrackingRange(8).updateInterval(20).build("acid"));

    static {
        DeferredItem<Item> uranium = ITEMS.registerSimpleItem("uranium_magazine");
        AMMO.put(uranium, 24);
        TAB.add(uranium);
        TAB.addAll(Arsenal.TAB);
        TAB.addAll(Armory.TAB);
        TAB.addAll(Robots.TAB);
        skitter(Species.SMALL_SPITTER, 0.7F, 0.8F, 0x4E4234);
        skitter(Species.MEDIUM_SPITTER, 0.9F, 1.1F, 0x4A2622);
        skitter(Species.BIG_SPITTER, 0.98F, 1.5F, 0x2C3A4E);
        skitter(Species.GIANT_SPITTER, 1.4F, 2.2F, 0x2A3A26);
        worm(Worm.SMALL, 0.9F, 1.7F, 0x4E4234);
        worm(Worm.MEDIUM, 1.1F, 2.2F, 0x4A2622);
        worm(Worm.BIG, 1.4F, 2.9F, 0x2C3A4E);
        worm(Worm.GIANT, 1.8F, 3.8F, 0x2A3A26);
    }

    private static void worm(Worm w, float width, float height, int color) {
        String name = w.name().toLowerCase(Locale.ROOT) + "_worm";
        Supplier<EntityType<WormMob>> type = ENTITIES.register(name, () -> EntityType.Builder.<WormMob>of((t, l) -> new WormMob(t, l, w), MobCategory.MISC)
                .sized(width, height).eyeHeight(height * 0.85F).clientTrackingRange(8).build(name));
        WORMS.put(w, type);
        TAB.add(ITEMS.register(name + "_spawn_egg", () -> new DeferredSpawnEggItem(type, color, 0x6E2A26, new Item.Properties())));
    }

    public static final Supplier<MenuType<NodeMenu>> MENU = MENUS.register("node", () -> IMenuTypeExtension.create(NodeMenu::new));
    public static final Supplier<MenuType<ferroworks.mod.menu.TrainMenu>> TRAIN_MENU = MENUS.register("train", () -> IMenuTypeExtension.create(ferroworks.mod.menu.TrainMenu::new));
    public static final Supplier<RecipeType<MachineRecipe>> RECIPE_TYPE = RECIPE_TYPES.register("machine", () -> RecipeType.simple(Ferroworks.id("machine")));
    public static final Supplier<RecipeSerializer<MachineRecipe>> RECIPE_SERIALIZER = SERIALIZERS.register("machine", MachineRecipe.Serializer::new);
    public static final Supplier<RecipeSerializer<ResearchedRecipe>> RESEARCHED_SERIALIZER = SERIALIZERS.register("researched", ResearchedRecipe.Serializer::new);
    public static final Supplier<ferroworks.mod.worldgen.OutpostFeature> OUTPOST_FEATURE = FEATURES.register("outposts", () -> new ferroworks.mod.worldgen.OutpostFeature(NoneFeatureConfiguration.CODEC));
    /** Abandoned factory ruins in the Overworld and the Nether. */
    public static final Supplier<net.minecraft.world.level.levelgen.structure.StructureType<ferroworks.mod.worldgen.RuinStructure>> RUIN_STRUCTURE =
            STRUCTURE_TYPES.register("ruin", () -> () -> ferroworks.mod.worldgen.RuinStructure.CODEC);
    public static final Supplier<net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType> RUIN_PIECE =
            STRUCTURE_PIECES.register("ruin", () -> (net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.ContextlessType) ferroworks.mod.worldgen.RuinPiece::new);
    public static final Supplier<DepositFeature> DEPOSIT_FEATURE = FEATURES.register("deposits", () -> new DepositFeature(NoneFeatureConfiguration.CODEC));
    public static final Supplier<CraterFeature> CRATER_FEATURE = FEATURES.register("crater", () -> new CraterFeature(NoneFeatureConfiguration.CODEC));
    public static final Supplier<TarPoolFeature> TAR_POOL_FEATURE = FEATURES.register("tar_pool", () -> new TarPoolFeature(NoneFeatureConfiguration.CODEC));
    /** The large white clouds over a cooling tower. */
    public static final Supplier<SimpleParticleType> PLUME = PARTICLES.register("plume", () -> new SimpleParticleType(true));

    /** Quiet sounds of single-block machines, by the name of what makes them. */
    public static final Map<String, Supplier<SoundEvent>> MACHINE_SOUNDS = new LinkedHashMap<>();
    /** Sounds of enemies. The name is the kind, a dot and what it does. */
    public static final Map<String, Supplier<SoundEvent>> ENEMY_SOUNDS = new LinkedHashMap<>();

    /** @param kind skitter, spitter or worm
     *  @param what ambient, hurt, death, attack or step */
    public static SoundEvent voice(String kind, String what) {
        return ENEMY_SOUNDS.get(kind + "." + what).get();
    }

    static {
        for (String name : List.of("furnace", "electric_furnace", "boiler", "drill", "steam_engine", "oil_refinery", "chemical_plant", "centrifuge",
                "assembler", "lab", "pumpjack", "fluid_pump", "roboport")) {
            MACHINE_SOUNDS.put(name, SOUNDS.register("machine." + name, () -> SoundEvent.createVariableRangeEvent(Ferroworks.id("machine." + name))));
        }
        for (String kind : List.of("skitter", "spitter", "worm")) {
            for (String what : List.of("ambient", "hurt", "death", "attack", "step")) {
                String name = kind + "." + what;
                ENEMY_SOUNDS.put(name, SOUNDS.register("enemy." + name, () -> SoundEvent.createVariableRangeEvent(Ferroworks.id("enemy." + name))));
            }
        }
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.ferroworks"))
                .icon(() -> MACHINES.get("assembler").toStack())
                .displayItems((p, out) -> TAB.forEach(out::accept))
                .build());
    }

    private static int swing(int thousandthsPerFactorioTick) {
        return (int) (Inserter.CYCLE * 3L * thousandthsPerFactorioTick / 1000);
    }

    private static BlockBehaviour.Properties machineProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F, 6).sound(SoundType.METAL)
                .noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                .pushReaction(PushReaction.BLOCK);
    }

    /** Fuel shines through the glass of a reactor, fire lights up its surroundings, and lamps and hot pipes glow a little. */
    private static int light(Proto p, BlockState s) {
        if (!s.hasProperty(MachineBlock.ACTIVE) || !s.getValue(MachineBlock.ACTIVE)) return 0;
        if (p.burner() || p.kind() == Kind.FURNACE) return 13;
        if (p.kind() == Kind.TURRET) return p.category().equals(Turret.FLAME) ? 10 : 7;
        return switch (p.kind()) {
            case INNER -> 15;
            case HEAT_PIPE, LAB, CRAFTER -> 6;
            case BEACON -> 9;
            case COMBINATOR -> 5;
            default -> 0;
        };
    }

    private static DeferredBlock<MachineBlock> block(Proto p) {
        DeferredBlock<MachineBlock> b = BLOCKS.register(p.name(), () -> new MachineBlock(p, machineProperties().lightLevel(s -> light(p, s))));
        MACHINES.put(p.name(), b);
        return b;
    }

    /** A block that comes with a machine that is a single item. There is no item for it. */
    private static void brought(Proto p) {
        block(p);
    }

    private static void machine(Proto p) {
        DeferredBlock<MachineBlock> b = block(p);
        TAB.add(ITEMS.register(p.name(), () -> new MachineItem(b.get(), new Item.Properties())));
    }

    private static void card(String name, Card c) {
        CARDS.put(ITEMS.register(name, () -> new CardItem(new Item.Properties(), c)), c);
    }

    private static void skitter(Species s, float width, float height, int color) {
        String name = name(s);
        Supplier<EntityType<Skitter>> type = ENTITIES.register(name, () -> EntityType.Builder.<Skitter>of((t, l) -> new Skitter(t, l, s), MobCategory.MISC)
                .sized(width, height).clientTrackingRange(8).build(name));
        SKITTERS.put(s, type);
        TAB.add(ITEMS.register(name + "_spawn_egg", () -> new DeferredSpawnEggItem(type, color, s.spits() ? 0x8C9A34 : 0xB4A078, new Item.Properties())));
    }

    /** The name of an enemy in the registry and of its picture. */
    public static String name(Species s) {
        String name = s.name().toLowerCase(Locale.ROOT);
        return s.spits() ? name : name + "_skitter";
    }

    private static void floor(String name, float speed) {
        TAB.add(ITEMS.registerSimpleBlockItem(BLOCKS.registerSimpleBlock(name,
                BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2, 9).requiresCorrectToolForDrops().speedFactor(speed))));
    }

    private static Item ITEMS_BY_NAME(String name) {
        return BuiltInRegistries.ITEM.get(Ferroworks.id(name));
    }

    /** Harder than obsidian with every tool, and as safe from explosions. */
    private static BlockBehaviour.Properties depositRock(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(60, 1200).requiresCorrectToolForDrops().sound(SoundType.STONE).noLootTable()
                .pushReaction(PushReaction.BLOCK);
    }

    private static void outpost(String name, Supplier<? extends Item> gives, MapColor color, int light) {
        DeferredBlock<DepositBlock> b = BLOCKS.register(name, () -> new DepositBlock(gives::get, depositRock(color).lightLevel(s -> light)));
        OUTPOSTS.add(b);
        TAB.add(ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties())));
    }

    private static void deposit(String name, Supplier<? extends Item> gives, MapColor color) {
        boolean glows = gives == RAW_URANIUM;
        DeferredBlock<DepositBlock> b = BLOCKS.register(name, () -> new DepositBlock(gives::get, depositRock(color).lightLevel(s -> glows ? 5 : 0)));
        DEPOSITS.put(b, gives::get);
        TAB.add(ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties())));
    }

    static void register(IEventBus bus) {
        for (DeferredRegister<?> r : List.of(BLOCKS, ITEMS, TABS, MENUS, RECIPE_TYPES, SERIALIZERS, COMPONENTS, FEATURES, STRUCTURE_TYPES, STRUCTURE_PIECES, PARTICLES, SOUNDS, ENTITIES, FLUID_TYPES, PIPED)) r.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> SKITTERS.forEach((s, t) -> e.put(t.get(), Skitter.attributes(s).build())));
        bus.addListener((EntityAttributeCreationEvent e) -> WORMS.forEach((w, t) -> e.put(t.get(), WormMob.attributes(w).build())));
    }

    /** A catalog with all machines and stack sizes but without recipes. */
    public static Catalog newCatalog() {
        Catalog c = new Catalog();
        for (DeferredBlock<MachineBlock> b : MACHINES.values()) c.add(b.get().proto);
        c.add(Proto.rolling("locomotive", Kind.LOCOMOTIVE, 3).health(600));
        c.add(Proto.rolling("cargo_wagon", Kind.CARGO_WAGON, 40).health(600));
        c.add(Proto.rolling("fluid_wagon", Kind.FLUID_WAGON, 25).health(600));
        c.packs = PACKS.stream().mapToInt(p -> id(c, p.get())).toArray();
        c.oil = id(c, OIL_SEEP.asItem());
        c.uranium = id(c, RAW_URANIUM.get());
        c.fuelCell = id(c, FUEL_CELL.get());
        c.usedCell = id(c, USED_CELL.get());
        AMMO.forEach((item, damage) -> c.ammo(id(c, item.get()), damage));
        CARDS.forEach((item, card) -> c.cards.put(id(c, item.get()), card));
        c.logisticRobot = id(c, Robots.LOGISTIC.get());
        c.constructionRobot = id(c, Robots.CONSTRUCTION.get());
        c.repairKit = id(c, REPAIR_KIT.get());
        c.kitPoints = REPAIR_KIT.get().points();
        return c;
    }

    // Machines and pipes of other mods ask for these all the time, and building names is slow.
    private static final Map<String, Item> BY_NAME = new ConcurrentHashMap<>();
    private static final Map<Item, String> NAMES = new ConcurrentHashMap<>();

    public static Item item(Catalog c, int id) {
        return id == 0 ? Items.AIR : BY_NAME.computeIfAbsent(c.items.name(id), n -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(n)));
    }

    /** Splits an amount into stacks. */
    public static void stacks(Catalog c, int item, int count, Consumer<ItemStack> to) {
        while (count > 0) {
            ItemStack s = new ItemStack(item(c, item));
            s.setCount(Math.min(count, s.getMaxStackSize()));
            count -= s.getCount();
            to.accept(s);
        }
    }

    public static int id(Catalog c, Item item) {
        if (item == Items.AIR) return 0;
        int id = c.items.id(NAMES.computeIfAbsent(item, i -> BuiltInRegistries.ITEM.getKey(i).toString()));
        c.stackSize(id, item.getDefaultMaxStackSize());
        return id;
    }
}
