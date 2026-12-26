package ferroworks.mod;

import ferroworks.core.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The pages of the Ferroworks Field Manual. Each page has a short title, a few short lines, a strip of key items and a
 * live 3D scene of real blocks, see {@link ManualScene}. This is plain game data, so the tests can check it on a server.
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

    public static final List<String> CHAPTERS = List.of("start", "multiblocks", "nuclear", "oil", "trains", "worlds");

    private static List<Page> pages;

    /** The pages, built once the blocks are registered. */
    public static List<Page> pages() {
        if (pages == null) pages = List.of(start(), multiblocks(), reactor(), steam(), safety(), oil(), trains(), worlds());
        return pages;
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

    /** Builds a big machine from its {@link Shape}: casing on the shell, its inner parts, ports where asked. */
    private static void big(ManualScene.Builder b, Shape shape, Shape.Size s, String control, String casing, String inner, int dx, int dy, int dz,
                            boolean cutFront, Map<BlockPos, String> ports) {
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
            // Cut the front wall away above the floor so the inside can be seen.
            if (cutFront && z == 0 && y > 0 && port == null && cell != Shape.Cell.CONTROL && (cell == Shape.Cell.EDGE || cell == Shape.Cell.WALL)
                    && x > 0 && x < s.width() - 1) continue;
            b.set(dx + x, dy + y, dz + z, face(state, Direction.NORTH));
        }
    }

    private static BlockState innerFor(Shape.Cell cell, String fallback) {
        return switch (cell) {
            case FUEL -> ours("fuel_channel");
            case ROD -> ours("control_rod");
            case FIN -> ours("cooling_fins");
            case HEATER -> ours("heating_core");
            default -> ours(fallback);
        };
    }

    // ---- Pages ----

    private static Page start() {
        ManualScene.Builder b = new ManualScene.Builder();
        BlockState belt = face(ours("transport_belt"), Direction.EAST);
        b.set(0, 0, 1, ours("iron_deposit"));
        b.set(0, 1, 1, face(ours("burner_drill"), Direction.EAST));
        for (int x = 1; x <= 3; x++) b.set(x, 1, 1, belt);
        b.set(4, 1, 1, face(ours("stone_furnace"), Direction.NORTH));
        b.set(5, 1, 1, belt);
        b.set(6, 1, 1, belt);
        b.set(7, 1, 1, face(ours("assembler"), Direction.NORTH));
        b.set(7, 1, 3, ours("small_pole"));
        b.set(4, 1, 3, ours("small_pole"));
        for (int x = 0; x <= 7; x++) for (int z = 0; z <= 3; z++) if (b.isEmpty(x, 0, z)) b.set(x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
        return new Page("getting_started", "start", 4, items("burner_drill", "transport_belt", "stone_furnace", "assembler", "small_pole"), true, b.build());
    }

    private static Page multiblocks() {
        ManualScene.Builder b = new ManualScene.Builder();
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(0, 1, 1), "input_block");
        ports.put(new BlockPos(2, 1, 1), "output_block");
        big(b, Shape.OVEN, new Shape.Size(3, 3, 3), "large_electric_furnace", "steel_casing", "heating_core", 0, 0, 0, true, ports);
        return new Page("multiblocks", "multiblocks", 4, items("large_electric_furnace", "steel_casing", "heating_core", "input_block", "output_block"), false, b.build());
    }

    private static Page reactor() {
        ManualScene.Builder b = new ManualScene.Builder();
        Shape.Size s = Shape.REACTOR.first;
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(0, 1, 3), "input_block");
        ports.put(new BlockPos(s.width() - 1, 1, 3), "output_block");
        big(b, Shape.REACTOR, s, "nuclear_reactor", "reactor_casing", "fuel_channel", 0, 0, 0, true, ports);
        return new Page("reactor_core", "nuclear", 4, items("nuclear_reactor", "reactor_casing", "fuel_channel", "control_rod", "fuel_cell", "input_block", "output_block"), false, b.build());
    }

    private static Page steam() {
        ManualScene.Builder b = new ManualScene.Builder();
        // The chain runs along the front (low z), in front of the turbine, so nothing hides it:
        // reactor Output Block, Heat Pipe, Heat Exchanger, steam pipe up and over into the turbine.
        int cz = -3;
        b.set(0, 0, cz, ours("output_block"));
        b.set(1, 0, cz, ours("heat_pipe"));
        b.set(2, 0, cz, face(ours("heat_exchanger"), Direction.NORTH));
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

    private static Page safety() {
        ManualScene.Builder b = new ManualScene.Builder();
        Shape.Size s = Shape.COOLER.first;
        big(b, Shape.COOLER, s, "cooling_tower", "concrete_casing", "cooling_fins", 0, 0, 0, true, Map.of());
        return new Page("safety", "nuclear", 4, items("cooling_tower", "concrete_casing", "cooling_fins", "control_rod"), false, b.build());
    }

    private static Page oil() {
        ManualScene.Builder b = new ManualScene.Builder();
        b.set(0, 0, 1, Content.OIL_SEEP.get().defaultBlockState());
        b.set(0, 1, 1, face(ours("pumpjack"), Direction.SOUTH));
        for (int x = 1; x <= 2; x++) b.set(x, 1, 1, ours("pipe"));
        b.set(3, 1, 1, face(ours("oil_refinery"), Direction.NORTH));
        b.set(4, 1, 1, ours("pipe"));
        b.set(5, 1, 1, face(ours("chemical_plant"), Direction.NORTH));
        b.set(6, 1, 1, ours("pipe"));
        b.set(7, 1, 1, ours("storage_tank"));
        for (int x = 0; x <= 7; x++) for (int z = 0; z <= 2; z++) if (b.isEmpty(x, 0, z)) b.set(x, 0, z, Blocks.SAND.defaultBlockState());
        return new Page("oil", "oil", 4, items("oil_seep", "pumpjack", "pipe", "oil_refinery", "chemical_plant", "storage_tank"), true, b.build());
    }

    private static Page trains() {
        ManualScene.Builder b = new ManualScene.Builder();
        for (int x = 0; x <= 7; x++) {
            b.set(x, 1, 1, ours("rail"));
            for (int z = 0; z <= 3; z++) b.set(x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
        }
        b.set(1, 1, 2, face(ours("train_stop"), Direction.NORTH));
        b.set(4, 1, 0, face(ours("rail_signal"), Direction.SOUTH));
        b.set(6, 1, 2, face(ours("inserter"), Direction.SOUTH));
        b.set(6, 1, 3, ours("iron_chest"));
        b.set(3, 1, 3, face(ours("arithmetic_combinator"), Direction.NORTH));
        b.set(5, 1, 3, ours("small_pole"));
        return new Page("trains", "trains", 4, items("rail", "train_stop", "rail_signal", "arithmetic_combinator", "red_wire"), false, b.build());
    }

    private static Page worlds() {
        ManualScene.Builder b = new ManualScene.Builder();
        Shape.Size s = Shape.SILO.first;
        Map<BlockPos, String> ports = new LinkedHashMap<>();
        ports.put(new BlockPos(0, 1, 2), "input_block");
        ports.put(new BlockPos(s.width() - 1, 1, 2), "output_block");
        big(b, Shape.SILO, s, "rocket_silo", "steel_casing", null, 0, 0, 0, false, ports);
        // Dimensional deposits beside the silo.
        b.set(-2, 0, 1, Blocks.NETHERRACK.defaultBlockState());
        b.set(-2, 1, 1, ours("nether_quartz_deposit"));
        b.set(-2, 0, 3, Blocks.NETHERRACK.defaultBlockState());
        b.set(-2, 1, 3, ours("brimstone_deposit"));
        b.set(s.width() + 1, 0, 2, Blocks.END_STONE.defaultBlockState());
        b.set(s.width() + 1, 1, 2, ours("void_crystal_deposit"));
        return new Page("dimensions", "worlds", 4, items("void_crystal", "minecraft:nether_star", "minecraft:dragon_breath", "satellite", "space_science_pack"), false, b.build());
    }
}
