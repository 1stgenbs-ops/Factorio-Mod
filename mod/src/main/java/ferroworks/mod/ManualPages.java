package ferroworks.mod;

import ferroworks.core.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The pages of the Ferroworks Field Manual, one chapter each, in the order a factory grows: from drilling ore and steam
 * power to robots, trains, circuits, defence, armour, ruins, other worlds and the rocket silo. Each page has a short
 * title, a few short lines, a strip of key items and a live 3D scene of real blocks, see {@link ManualScene}. This is
 * plain game data, so the tests can check it on a server.
 */
public final class ManualPages {
    private ManualPages() {}

    /**
     * @param id      the language key suffix: manual.ferroworks.<id>.title, .head and .1 .. .lines
     * @param chapter the chapter this page belongs to
     * @param lines   how many bullet lines the page has
     * @param flow    key items shown in a strip, arrows between them when {@code arrows}
     * @param scene   the 3D blocks on the right page
     */
    public record Page(String id, String chapter, int lines, List<Item> flow, boolean arrows, ManualScene scene) {}

    public static final List<String> CHAPTERS = List.of("mining", "logistics", "smelting", "power", "production", "oil", "multiblocks",
            "nuclear", "robots", "rails", "circuits", "defence", "equipment", "worlds", "space");

    /** How many chapter cards one spread of the table of contents holds: four columns and two rows. */
    public static final int TOC_PER_SPREAD = 8;

    private static List<Page> pages;

    /** The pages, built once the blocks are registered. */
    public static List<Page> pages() {
        if (pages == null) pages = List.of(drilling(), belts(), smelting(), steamPower(), solar(), assemblers(), modules(), oil(), multiblocks(),
                reactor(), steam(), safety(), robots(), trains(), circuits(), defence(), armour(), ruins(), outposts(), silo());
        return pages;
    }

    /** How many spreads the table of contents has. */
    public static int tocSpreads() {
        return (pages().size() + TOC_PER_SPREAD - 1) / TOC_PER_SPREAD;
    }

    /** The spread of the table of contents that shows this page. */
    public static int tocSpreadOf(int page) {
        return Math.max(0, page) / TOC_PER_SPREAD;
    }

    // ---- Blocks ----

    static BlockState ours(String name) {
        Block b = BuiltInRegistries.BLOCK.get(Ferroworks.id(name));
        if (b == Blocks.AIR) throw new IllegalStateException("No Ferroworks block " + name);
        return b.defaultBlockState();
    }

    static Item item(String name) {
        Item i = BuiltInRegistries.ITEM.get(name.contains(":") ? net.minecraft.resources.ResourceLocation.parse(name) : Ferroworks.id(name));
        if (i == net.minecraft.world.item.Items.AIR) throw new IllegalStateException("No item " + name);
        return i;
    }

    private static List<Item> items(String... names) {
        List<Item> out = new ArrayList<>();
        for (String n : names) out.add(item(n));
        return out;
    }

    private static BlockState face(BlockState s, Direction d) {
        return s.hasProperty(ferroworks.mod.block.MachineBlock.FACING) ? s.setValue(ferroworks.mod.block.MachineBlock.FACING, d) : s;
    }

    private static BlockState ours(String name, Direction d) {
        return face(ours(name), d);
    }

    /** A floor of one block under the rectangle from (x0, z0) to (x1, z1), where nothing stands yet. */
    private static void floor(ManualScene.Builder b, int x0, int z0, int x1, int z1, BlockState ground) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (b.isEmpty(x, 0, z)) b.set(x, 0, z, ground);
    }

    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();

    /** Builds a big machine from its {@link Shape}: casing on the shell, its inner parts, ports where asked. */
    private static void big(ManualScene.Builder b, Shape shape, Shape.Size s, String control, String casing, String inner, int dx, int dy, int dz,
                            boolean cutFront, Map<BlockPos, String> ports) {
        big(b, shape, s, control, casing, inner, dx, dy, dz, cutFront, ports, false);
    }

    /** As above; {@code openRoof} also takes the roof off, so a shallow machine shows its inside from above. */
    private static void big(ManualScene.Builder b, Shape shape, Shape.Size s, String control, String casing, String inner, int dx, int dy, int dz,
                            boolean cutFront, Map<BlockPos, String> ports, boolean openRoof) {
        for (int x = 0; x < s.width(); x++) for (int y = 0; y < s.height(); y++) for (int z = 0; z < s.depth(); z++) {
            Shape.Cell cell = shape.cell(s, x, y, z);
            String port = ports.get(new BlockPos(x, y, z));
            BlockState state;
            if (cell == Shape.Cell.OUTSIDE) continue;
            if (port != null) state = ours(port);
            else if (cell == Shape.Cell.CONTROL) state = ours(control);
            else if (cell == Shape.Cell.EDGE || cell == Shape.Cell.WALL) state = ours(casing);
            else if (cell == Shape.Cell.OPEN) continue;
            else state = inner == null ? null : innerFor(cell, inner);
            if (state == null) continue;
            boolean shell = cell == Shape.Cell.EDGE || cell == Shape.Cell.WALL;
            // Cut the front wall away above the floor so the inside can be seen.
            if (cutFront && z == 0 && y > 0 && port == null && cell != Shape.Cell.CONTROL && shell
                    && x > 0 && x < s.width() - 1) continue;
            if (openRoof && y == s.height() - 1 && shell && x > 0 && x < s.width() - 1 && z > 0 && z < s.depth() - 1) continue;
            b.set(dx + x, dy + y, dz + z, face(state, Direction.NORTH));
        }
    }

    private static BlockState innerFor(Shape.Cell cell, String fallback) {
        return switch (cell) {
            case FUEL -> ours("fuel_channel");
            case ROD -> ours("control_rod");
            case FIN -> ours("cooling_fins");
            case HEATER -> ours("heating_core");
            case BIT -> ours("drill_head");
            case LENS -> ours("research_lens");
            case PLUNGER -> ours("pump_plunger");
            case ROTOR -> ours("centrifuge_rotor");
            case FIREBOX -> ours("firebox");
            case CRANK -> ours("crankshaft");
            case TUBES -> ours("tube_bundle");
            case CELL -> ours("battery_cell");
            default -> ours(fallback);
        };
    }

    // ---- Pages ----

    /** 1. Deposits in a row, a burner drill and an electric drill on them, and the large electric drill behind. */
    private static Page drilling() {
        ManualScene.Builder b = new ManualScene.Builder();
        String[] deposits = {"iron_deposit", "copper_deposit", "coal_deposit", "stone_deposit", "tin_deposit", "uranium_deposit"};
        for (int x = 0; x < deposits.length; x++) b.set(x, 0, 0, ours(deposits[x]));
        b.set(0, 1, 0, ours("burner_drill", Direction.SOUTH));
        b.set(2, 1, 0, ours("electric_drill", Direction.SOUTH));
        b.set(1, 1, 1, ours("transport_belt", Direction.EAST));
        b.set(2, 1, 1, ours("transport_belt", Direction.EAST));
        b.set(3, 1, 1, ours("transport_belt", Direction.EAST));
        b.set(4, 1, 1, ours("iron_chest"));
        // Large electric drill, 3 x 3 x 3, behind the deposits, its front to the viewer, cut open.
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(2, 1, 1), "output_block");
        big(b, Shape.MINE, Shape.MINE.first, "large_electric_drill", "steel_casing", "drill_head", 6, 0, 0, true, ports);
        b.set(3, 1, 3, ours("small_pole"));
        floor(b, 0, 0, 8, 3, GRASS);
        return new Page("drilling", "mining", 4, items("burner_drill", "electric_drill", "large_electric_drill", "iron_deposit", "uranium_deposit"), false, b.build());
    }

    /** 2. Three belt tiers, an underground belt, a splitter, the inserters and the chests. */
    private static Page belts() {
        ManualScene.Builder b = new ManualScene.Builder();
        for (int x = 0; x <= 7; x++) {
            b.set(x, 1, 0, ours("transport_belt", Direction.EAST));
            b.set(x, 1, 2, ours("fast_transport_belt", Direction.EAST));
            b.set(x, 1, 4, ours("express_transport_belt", Direction.EAST));
        }
        // Underground belts dive under the ground between their two ends.
        b.set(2, 1, 0, ours("underground_belt", Direction.EAST));
        b.set(5, 1, 0, ours("underground_belt", Direction.WEST));
        b.set(4, 1, 2, ours("fast_splitter", Direction.EAST));
        // Inserters between the lanes and chests behind them.
        b.set(1, 1, 1, ours("burner_inserter", Direction.SOUTH));
        b.set(3, 1, 1, ours("inserter", Direction.SOUTH));
        b.set(6, 1, 1, ours("long_inserter", Direction.SOUTH));
        b.set(1, 1, 3, ours("fast_inserter", Direction.SOUTH));
        b.set(6, 1, 3, ours("bulk_inserter", Direction.SOUTH));
        b.set(0, 1, 5, ours("wooden_chest"));
        b.set(2, 1, 5, ours("iron_chest"));
        b.set(4, 1, 5, ours("steel_chest"));
        floor(b, 0, 0, 7, 5, GRASS);
        return new Page("belts", "logistics", 4, items("transport_belt", "underground_belt", "splitter", "inserter", "bulk_inserter", "iron_chest"), false, b.build());
    }

    /** 3. Stone, steel and electric furnaces, a 2 x 2 x 2 furnace bank, and the 3 x 3 x 3 large electric furnace cut open. */
    private static Page smelting() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(0, 1, 0, ours("stone_furnace", Direction.NORTH));
        b.set(2, 1, 0, ours("steel_furnace", Direction.NORTH));
        b.set(4, 1, 0, ours("electric_furnace", Direction.NORTH));
        b.set(0, 1, 1, ours("transport_belt", Direction.EAST));
        b.set(1, 1, 1, ours("inserter", Direction.NORTH));
        // Furnace bank of 2 x 2 x 2: the control block at the bottom right of the front.
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
            boolean control = x == 1 && y == 0 && z == 0;
            b.set(6 + x, 1 + y, z, ours(control ? "furnace_bank" : "firebrick_casing"));
        }
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(0, 1, 1), "input_block");
        ports.put(new BlockPos(2, 1, 1), "output_block");
        big(b, Shape.OVEN, Shape.OVEN.first, "large_electric_furnace", "steel_casing", "heating_core", 2, 1, 3, true, ports);
        b.set(6, 1, 4, ours("small_pole"));
        floor(b, 0, 0, 7, 5, GRASS);
        return new Page("smelting", "smelting", 4, items("stone_furnace", "steel_furnace", "electric_furnace", "furnace_bank", "large_electric_furnace"), false, b.build());
    }

    /** 4. Offshore pump in the water, boiler, steam engine, and poles that carry the power on. */
    private static Page steamPower() {
        ManualScene.Builder b = new ManualScene.Builder();
        for (int x = 0; x <= 1; x++) for (int z = 0; z <= 3; z++) b.set(x, 0, z, Blocks.WATER.defaultBlockState());
        b.set(1, 0, 1, ours("offshore_pump", Direction.EAST));
        b.set(2, 1, 1, ours("pipe"));
        b.set(3, 1, 1, ours("boiler", Direction.EAST));
        b.set(4, 1, 1, ours("pipe"));
        b.set(5, 1, 1, ours("steam_engine", Direction.EAST));
        b.set(3, 1, 0, ours("iron_chest"));
        b.set(6, 1, 2, ours("small_pole"));
        b.set(7, 1, 0, ours("medium_pole"));
        b.set(8, 1, 3, ours("big_pole"));
        b.set(6, 1, 0, ours("substation"));
        floor(b, 2, 0, 8, 3, GRASS);
        return new Page("steam_power", "power", 4, items("offshore_pump", "boiler", "steam_engine", "small_pole", "substation"), true, b.build());
    }

    /** 5. Solar panels in rows, accumulators and a battery bank for the night, and poles. */
    private static Page solar() {
        ManualScene.Builder b = new ManualScene.Builder();
        for (int x = 0; x <= 4; x++) for (int z : new int[] {0, 2}) b.set(x, 1, z, ours("solar_panel"));
        b.set(6, 1, 0, ours("accumulator"));
        b.set(7, 1, 0, ours("accumulator"));
        b.set(6, 1, 2, ours("accumulator"));
        b.set(2, 1, 1, ours("small_pole"));
        b.set(6, 1, 1, ours("medium_pole"));
        floor(b, 0, 0, 7, 2, GRASS);
        return new Page("solar", "power", 4, items("solar_panel", "accumulator", "battery_bank", "medium_pole"), false, b.build());
    }

    /** 6. Assemblers of all three tiers, labs, and a large lab cut open, with science packs in the key items. */
    private static Page assemblers() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(0, 1, 0, ours("assembler", Direction.NORTH));
        b.set(2, 1, 0, ours("assembler_2", Direction.NORTH));
        b.set(4, 1, 0, ours("assembler_3", Direction.NORTH));
        for (int x = 0; x <= 4; x++) b.set(x, 1, 1, ours("transport_belt", Direction.EAST));
        b.set(1, 1, 2, ours("inserter", Direction.NORTH));
        b.set(6, 1, 0, ours("lab", Direction.NORTH));
        b.set(6, 1, 2, ours("lab", Direction.NORTH));
        big(b, Shape.STUDY, Shape.STUDY.first, "large_lab", "steel_casing", "research_lens", 1, 1, 3, true, Map.of(new BlockPos(0, 1, 1), "input_block"));
        b.set(5, 1, 4, ours("small_pole"));
        floor(b, 0, 0, 7, 5, GRASS);
        return new Page("assemblers", "production", 4, items("assembler", "assembler_3", "lab", "red_science", "green_science", "blue_science"), true, b.build());
    }

    /** 7. A beacon among assemblers and an electric drill, which it speeds up. */
    private static Page modules() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(3, 1, 3, ours("beacon"));
        b.set(1, 1, 3, ours("assembler_2", Direction.NORTH));
        b.set(5, 1, 3, ours("assembler_3", Direction.NORTH));
        b.set(3, 1, 1, ours("assembler", Direction.NORTH));
        b.set(3, 1, 5, ours("electric_furnace", Direction.NORTH));
        for (int x = 0; x <= 6; x++) b.set(x, 1, 2, ours("transport_belt", Direction.EAST));
        b.set(0, 1, 5, ours("electric_drill", Direction.SOUTH));
        b.set(0, 0, 5, ours("iron_deposit"));
        b.set(6, 1, 5, ours("small_pole"));
        b.set(0, 1, 0, ours("medium_pole"));
        floor(b, 0, 0, 6, 6, GRASS);
        return new Page("modules", "production", 4, items("speed_card", "efficiency_card", "productivity_card", "beacon"), false, b.build());
    }

    /** 8. Oil seep, pumpjack, pipes, refinery, chemical plant and storage tank. */
    private static Page oil() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(0, 0, 1, Content.OIL_SEEP.get().defaultBlockState());
        b.set(0, 1, 1, ours("pumpjack", Direction.SOUTH));
        for (int x = 1; x <= 2; x++) b.set(x, 1, 1, ours("pipe"));
        b.set(3, 1, 1, ours("oil_refinery", Direction.NORTH));
        b.set(4, 1, 1, ours("pipe"));
        b.set(5, 1, 1, ours("chemical_plant", Direction.NORTH));
        b.set(6, 1, 1, ours("pipe"));
        b.set(7, 1, 1, ours("storage_tank"));
        b.set(3, 1, 3, ours("fluid_pump", Direction.NORTH));
        b.set(5, 1, 3, ours("small_pole"));
        floor(b, 0, 0, 7, 3, Blocks.SAND.defaultBlockState());
        return new Page("oil", "oil", 4, items("oil_seep", "pumpjack", "pipe", "oil_refinery", "chemical_plant", "storage_tank"), true, b.build());
    }

    /** 9. A 3 x 3 x 3 large electric furnace cut open: controller, steel casing, heating core, input and output blocks. */
    private static Page multiblocks() {
        ManualScene.Builder b = new ManualScene.Builder();
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(0, 1, 1), "input_block");
        ports.put(new BlockPos(2, 1, 1), "output_block");
        big(b, Shape.OVEN, Shape.OVEN.first, "large_electric_furnace", "steel_casing", "heating_core", 0, 0, 0, true, ports);
        return new Page("multiblocks", "multiblocks", 4, items("large_electric_furnace", "steel_casing", "heating_core", "input_block", "output_block", "blueprint"), false, b.build());
    }

    /** 10. The smallest nuclear reactor, 7 x 10 x 7, cut open. */
    private static Page reactor() {
        ManualScene.Builder b = new ManualScene.Builder();
        Shape.Size s = Shape.REACTOR.first;
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(0, 1, 3), "input_block");
        ports.put(new BlockPos(s.width() - 1, 1, 3), "output_block");
        big(b, Shape.REACTOR, s, "nuclear_reactor", "reactor_casing", "fuel_channel", 0, 0, 0, true, ports);
        return new Page("reactor_core", "nuclear", 4, items("nuclear_reactor", "reactor_casing", "fuel_channel", "control_rod", "fuel_cell", "input_block", "output_block"), false, b.build());
    }

    /** 11. Heat from the reactor output through a heat pipe and a heat exchanger, steam out of its top into the turbine. */
    private static Page steam() {
        ManualScene.Builder b = new ManualScene.Builder();
        // The chain runs along the front (low z), in front of the turbine, so nothing hides it:
        // reactor Output Block, Heat Pipe, Heat Exchanger, steam pipe up and over into the turbine.
        int cz = -3;
        b.set(0, 0, cz, ours("output_block"));
        b.set(1, 0, cz, ours("heat_pipe"));
        b.set(2, 0, cz, ours("heat_exchanger", Direction.NORTH));
        // Water comes in from the side.
        b.set(2, 0, cz - 1, ours("pipe"));
        b.set(2, 0, cz - 2, ours("pipe"));
        // Steam leaves from the top.
        b.set(2, 1, cz, ours("pipe"));
        b.set(3, 1, cz, ours("pipe"));
        b.set(4, 1, cz, ours("pipe"));
        b.set(5, 1, cz, ours("pipe"));
        b.set(5, 0, cz, ours("pipe"));
        Shape.Size t = Shape.TURBINE.first;
        // Turbine behind the chain, its front (control block) facing the viewer at z = 0.
        int tx = 4, tz = 0;
        for (int x = 0; x < t.width(); x++) for (int y = 0; y < t.height(); y++) for (int z = 0; z < t.depth(); z++) {
            Shape.Cell cell = Shape.TURBINE.cell(t, x, y, z);
            BlockState state;
            if (cell == Shape.Cell.CONTROL) state = ours("steam_turbine");
            else if (cell == Shape.Cell.EDGE || cell == Shape.Cell.WALL) state = ours("steel_casing");
            else if (cell == Shape.Cell.SHAFT) state = ours("turbine_shaft");
            else if (cell == Shape.Cell.BLADE) state = ours("turbine_blade");
            else continue;
            // Open the roof so the shaft and blades can be seen.
            if (y == t.height() - 1 && x > 0 && x < t.width() - 1 && z > 0 && z < t.depth() - 1) continue;
            b.set(tx + x, y, tz + z, face(state, Direction.NORTH));
        }
        // Pole right beside the turbine control block.
        b.set(tx + t.width() / 2 + 1, 0, tz - 1, ours("small_pole"));
        return new Page("steam_turbines", "nuclear", 4, items("output_block", "heat_pipe", "heat_exchanger", "steam_turbine", "small_pole"), true, b.build());
    }

    /** 12. The cooling tower, cut open. */
    private static Page safety() {
        ManualScene.Builder b = new ManualScene.Builder();
        Shape.Size s = Shape.COOLER.first;
        big(b, Shape.COOLER, s, "cooling_tower", "concrete_casing", "cooling_fins", 0, 0, 0, true, Map.of());
        return new Page("safety", "nuclear", 4, items("cooling_tower", "concrete_casing", "cooling_fins", "control_rod"), false, b.build());
    }

    /** 13. A roboport with the five logistic chests, poles and repair kits. */
    private static Page robots() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(3, 1, 2, ours("roboport"));
        b.set(0, 1, 0, ours("passive_provider_chest"));
        b.set(2, 1, 0, ours("active_provider_chest"));
        b.set(4, 1, 0, ours("logistic_storage_chest"));
        b.set(6, 1, 0, ours("buffer_chest"));
        b.set(6, 1, 4, ours("requester_chest"));
        b.set(0, 1, 4, ours("iron_chest"));
        b.set(1, 1, 2, ours("medium_pole"));
        b.set(5, 1, 2, ours("medium_pole"));
        b.set(2, 1, 4, ours("assembler_2", Direction.NORTH));
        b.set(4, 1, 4, ours("steel_chest"));
        floor(b, 0, 0, 6, 4, GRASS);
        return new Page("robots", "robots", 4, items("roboport", "logistic_robot", "construction_robot", "passive_provider_chest", "requester_chest", "repair_kit"), false, b.build());
    }

    /** 14. Rails with a train stop, a rail signal, and an inserter and chest beside the stop. */
    private static Page trains() {
        ManualScene.Builder b = new ManualScene.Builder();
        for (int x = 0; x <= 8; x++) b.set(x, 1, 1, ours("rail"));
        b.set(1, 1, 2, ours("train_stop", Direction.NORTH));
        b.set(4, 1, 0, ours("rail_signal", Direction.SOUTH));
        b.set(7, 1, 0, ours("rail_signal", Direction.SOUTH));
        b.set(5, 1, 2, ours("inserter", Direction.SOUTH));
        b.set(5, 1, 3, ours("steel_chest"));
        b.set(6, 1, 2, ours("inserter", Direction.SOUTH));
        b.set(6, 1, 3, ours("iron_chest"));
        b.set(2, 1, 3, ours("small_pole"));
        floor(b, 0, 0, 8, 3, GRASS);
        return new Page("trains", "rails", 4, items("rail", "train_stop", "rail_signal", "locomotive", "cargo_wagon", "fluid_wagon"), false, b.build());
    }

    /** 15. Combinators between chests, a pole and an inserter, which wires can switch. */
    private static Page circuits() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(1, 1, 1, ours("constant_combinator", Direction.NORTH));
        b.set(3, 1, 1, ours("arithmetic_combinator", Direction.NORTH));
        b.set(5, 1, 1, ours("decider_combinator", Direction.NORTH));
        b.set(0, 1, 1, ours("iron_chest"));
        b.set(6, 1, 1, ours("steel_chest"));
        b.set(3, 1, 3, ours("medium_pole"));
        b.set(1, 1, 3, ours("inserter", Direction.SOUTH));
        b.set(5, 1, 3, ours("storage_tank"));
        for (int x = 0; x <= 6; x++) b.set(x, 1, 2, ours("transport_belt", Direction.EAST));
        floor(b, 0, 0, 6, 3, GRASS);
        return new Page("circuits", "circuits", 4, items("red_wire", "green_wire", "constant_combinator", "arithmetic_combinator", "decider_combinator"), false, b.build());
    }

    /** 16. A wall with the three turrets behind it, fed by an ammo belt, a pole and an oil pipe. */
    private static Page defence() {
        ManualScene.Builder b = new ManualScene.Builder();
        // The wall stands at the back, so it does not hide the turrets in front of it.
        for (int x = 0; x <= 8; x++) {
            b.set(x, 1, 4, ours("wall"));
            b.set(x, 2, 4, ours("wall"));
        }
        b.set(1, 1, 2, ours("gun_turret", Direction.NORTH));
        b.set(4, 1, 2, ours("laser_turret", Direction.NORTH));
        b.set(7, 1, 2, ours("flamethrower_turret", Direction.NORTH));
        for (int x = 0; x <= 2; x++) b.set(x, 1, 0, ours("transport_belt", Direction.EAST));
        b.set(2, 1, 1, ours("inserter", Direction.NORTH));
        b.set(4, 1, 3, ours("medium_pole"));
        b.set(7, 1, 3, ours("pipe"));
        b.set(8, 1, 3, ours("pipe"));
        b.set(8, 1, 1, ours("storage_tank"));
        floor(b, 0, 0, 8, 4, GRASS);
        return new Page("defence", "defence", 4, items("wall", "gun_turret", "magazine", "laser_turret", "flamethrower_turret"), false, b.build());
    }

    /** 17. An armoury: assemblers, chests of gear, and the weapons' supplies. */
    private static Page armour() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(1, 1, 1, ours("assembler_2", Direction.NORTH));
        b.set(3, 1, 1, ours("assembler_3", Direction.NORTH));
        b.set(5, 1, 1, ours("chemical_plant", Direction.NORTH));
        for (int x = 0; x <= 6; x++) b.set(x, 1, 2, ours("transport_belt", Direction.EAST));
        b.set(0, 1, 3, ours("steel_chest"));
        b.set(2, 1, 3, ours("iron_chest"));
        b.set(4, 1, 3, ours("steel_chest"));
        b.set(6, 1, 3, ours("gun_turret", Direction.SOUTH));
        b.set(6, 1, 0, ours("small_pole"));
        b.set(0, 1, 0, ours("small_pole"));
        floor(b, 0, 0, 6, 3, Blocks.SMOOTH_STONE.defaultBlockState());
        return new Page("armour", "equipment", 4, items("modular_armor", "power_armor", "energy_shield", "exoskeleton", "personal_roboport", "submachine_gun", "grenade"), false, b.build());
    }

    /** 18. A weathered mining outpost like the abandoned ruins: cracked walls, iron bars, cobwebs, a chest and old machines. */
    private static Page ruins() {
        ManualScene.Builder b = new ManualScene.Builder();
        BlockState cracked = Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), bricks = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState mossy = Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), cobble = Blocks.COBBLESTONE.defaultBlockState();
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 5; z++) b.set(x, 0, z, (x + z) % 3 == 0 ? cobble : Blocks.GRAVEL.defaultBlockState());
        // Back wall and side walls, broken at the top.
        for (int x = 0; x <= 6; x++) {
            b.set(x, 1, 5, x % 2 == 0 ? cracked : bricks);
            if (x != 2 && x != 5) b.set(x, 2, 5, x % 3 == 0 ? mossy : cracked);
        }
        for (int z = 1; z <= 4; z++) {
            b.set(0, 1, z, z == 2 ? mossy : bricks);
            if (z != 3) b.set(6, 1, z, cracked);
        }
        b.set(0, 2, 4, cracked);
        b.set(0, 2, 1, Blocks.IRON_BARS.defaultBlockState());
        b.set(6, 2, 4, Blocks.IRON_BARS.defaultBlockState());
        b.set(1, 1, 4, Blocks.CHEST.defaultBlockState());
        b.set(5, 1, 4, ours("wooden_chest"));
        b.set(3, 1, 4, ours("stone_furnace", Direction.NORTH));
        b.set(2, 1, 2, ours("transport_belt", Direction.EAST));
        b.set(3, 1, 2, ours("transport_belt", Direction.EAST));
        b.set(1, 2, 4, Blocks.COBWEB.defaultBlockState());
        b.set(5, 2, 5, Blocks.COBWEB.defaultBlockState());
        b.set(4, 1, 1, ours("burner_drill", Direction.SOUTH));
        b.set(4, 0, 1, ours("iron_deposit"));
        b.set(6, 1, 1, ours("steel_casing"));
        return new Page("ruins", "worlds", 4, items("wooden_chest", "burner_drill", "iron_plate", "circuit", "steel_casing"), false, b.build());
    }

    /** 19. Nether quartz, brimstone and ancient debris deposits, and a void crystal deposit of the outer End. */
    private static Page outposts() {
        ManualScene.Builder b = new ManualScene.Builder();
        BlockState netherrack = Blocks.NETHERRACK.defaultBlockState();
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) b.set(x, 0, z, netherrack);
        b.set(1, 0, 1, ours("nether_quartz_deposit"));
        b.set(3, 0, 1, ours("brimstone_deposit"));
        b.set(1, 0, 3, ours("ancient_debris_vein"));
        b.set(3, 1, 3, ours("electric_drill", Direction.SOUTH));
        b.set(3, 0, 3, ours("nether_quartz_deposit"));
        b.set(0, 1, 4, ours("small_pole"));
        // Outer End island.
        for (int x = 6; x <= 9; x++) for (int z = 1; z <= 4; z++) if (!(x == 6 && (z == 1 || z == 4)) && !(x == 9 && z == 1)) b.set(x, 0, z, Blocks.END_STONE.defaultBlockState());
        b.set(7, 1, 2, ours("void_crystal_deposit"));
        b.set(8, 1, 3, ours("electric_drill", Direction.WEST));
        return new Page("outposts", "worlds", 4, items("nether_quartz_deposit", "brimstone_deposit", "ancient_debris_vein", "void_crystal_deposit", "void_crystal"), false, b.build());
    }

    /** 20. The 5 x 4 x 5 rocket silo with its open 3 x 3 launch bay, input and output blocks. */
    private static Page silo() {
        ManualScene.Builder b = new ManualScene.Builder();
        Shape.Size s = Shape.SILO.first;
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(0, 1, 2), "input_block");
        ports.put(new BlockPos(s.width() - 1, 1, 2), "output_block");
        big(b, Shape.SILO, s, "rocket_silo", "steel_casing", null, 0, 0, 0, false, ports);
        b.set(-2, 0, 2, ours("small_pole"));
        b.set(s.width() + 1, 0, 2, ours("medium_pole"));
        floor(b, -2, 0, s.width() + 1, s.depth() - 1, Blocks.SMOOTH_STONE.defaultBlockState());
        return new Page("rocket_silo", "space", 4, items("rocket_silo", "light_structure", "rocket_fuel", "rocket_control_unit", "satellite", "space_science_pack"), true, b.build());
    }
}
