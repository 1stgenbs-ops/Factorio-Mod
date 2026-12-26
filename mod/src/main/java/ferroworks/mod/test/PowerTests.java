package ferroworks.mod.test;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.core.power.Battery;
import ferroworks.core.power.Solar;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Reason;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static ferroworks.mod.test.BigTests.body;
import static ferroworks.mod.test.BigTests.build;
import static ferroworks.mod.test.BigTests.fill;
import static ferroworks.mod.test.BigTests.pipe;
import static ferroworks.mod.test.BigTests.port;
import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.node;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Sunlight, batteries, blue belts, barrels and the two big machines that make things out of parts and fluids. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class PowerTests {
    private static final String HALL = "large";

    private PowerTests() {}

    private static void choose(GameTestHelper h, Crafter c, String recipe) {
        var r = factory(h).catalog.recipes.get("ferroworks:" + recipe);
        h.assertTrue(r != null, "there is a recipe " + recipe);
        c.setRecipe(r, (i, n) -> {});
    }

    private static IEnergyStorage cable(GameTestHelper h, Node n, Direction side) {
        IEnergyStorage e = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(n.pos), side);
        h.assertTrue(e != null, "a cable can be connected to " + n.proto.name());
        return e;
    }

    /** By day a panel under the open sky fills an accumulator, whose lights show it. A roof stops the panel. */
    @GameTest(template = ROOM, batch = "sun", timeoutTicks = 400)
    public static void sunFillsAnAccumulator(GameTestHelper h) {
        h.getLevel().setDayTime(6000);
        h.getLevel().setWeatherParameters(10_000, 0, false, false);
        Solar s = (Solar) put(h, "solar_panel", 2, 1, 2, Direction.NORTH), dark = (Solar) put(h, "solar_panel", 2, 1, 4, Direction.NORTH);
        h.setBlock(2, 3, 4, Blocks.STONE);
        put(h, "small_pole", 3, 1, 3, Direction.NORTH);
        BlockPos at = new BlockPos(4, 1, 2);
        Battery b = (Battery) put(h, "accumulator", 4, 1, 2, Direction.NORTH);
        h.succeedWhen(() -> {
            h.assertTrue(s.output * 20 == 60_000, "full sunlight, not " + s.output * 20 + ", open " + s.open());
            h.assertTrue(!dark.open() && dark.output == 0, "nothing under a roof");
            h.assertTrue(b.charge() > 100_000, "charged, not " + b.charge());
            h.assertTrue(h.getBlockState(at).getValue(MachineBlock.CHARGE) == 1, "the first light is on");
        });
    }

    /** The window of an accumulator tells how full it is and what goes in or out. */
    @GameTest(template = ROOM, timeoutTicks = 100)
    public static void windowOfAnAccumulator(GameTestHelper h) {
        Battery b = (Battery) put(h, "accumulator", 4, 1, 2, Direction.NORTH);
        b.add(1_250_000);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), b);
        h.assertTrue(menu.data.get(NodeMenu.PROGRESS) == 250 && menu.largeNumber() == 1250, "a quarter full, not " + menu.data.get(NodeMenu.PROGRESS));
        h.assertTrue(menu.data.get(NodeMenu.UNITS) == 1, "one accumulator is worth one, so that the window knows how much fits in");
        h.runAfterDelay(5, () -> {
            h.assertTrue(menu.reason() == Reason.NO_POLE, "no pole reaches it, but it says " + menu.reason());
            put(h, "small_pole", 3, 1, 3, Direction.NORTH);
            put(h, "assembler", 1, 1, 2, Direction.NORTH);
        });
        h.runAfterDelay(15, () -> {
            h.assertTrue(b.moved < 0 && menu.data.get(NodeMenu.CURRENT) < 0, "it gives power to the assembler, but moved " + b.moved);
            h.succeed();
        });
    }

    /** The window of a tank tells what is in it and how much, with all that is joined to it. */
    @GameTest(template = ROOM)
    public static void windowOfATank(GameTestHelper h) {
        Factory f = factory(h);
        FluidNode tank = (FluidNode) put(h, "storage_tank", 2, 1, 2, Direction.NORTH);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), f, tank);
        h.assertTrue(menu.gauges.size() == 1, "one gauge, not " + menu.gauges.size());
        h.assertTrue(menu.data.get(NodeMenu.FLUIDS) == 0 && menu.largeNumber() == 0 && menu.number(NodeMenu.LEFT) == 25_000, "empty, and 25,000 units fit in");
        f.segments();
        IFluidHandler side = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, BlockPos.of(tank.pos), Direction.UP);
        h.assertTrue(side != null && fill(side, "light_oil", 10_000) == 10_000, "takes 10,000 units");
        h.assertTrue(menu.data.get(NodeMenu.FLUIDS) == Content.FLUIDS.indexOf("light_oil") + 1, "light oil, not " + menu.data.get(NodeMenu.FLUIDS));
        h.assertTrue(menu.data.get(NodeMenu.FLUIDS + 1) == 400 && menu.largeNumber() == 10_000, "10,000 units, not " + menu.largeNumber());
        put(h, "storage_tank", 2, 2, 2, Direction.NORTH);
        f.segments();
        h.assertTrue(menu.largeNumber() == 10_000 && menu.number(NodeMenu.LEFT) == 50_000, "two tanks share it, not " + menu.number(NodeMenu.LEFT));
        h.succeed();
    }

    /** A blueprint fills the bank with cells. Cables bring power in and take it out again. */
    @GameTest(template = HALL, timeoutTicks = 400)
    public static void batteryBankStoresPower(GameTestHelper h) {
        Battery b = (Battery) put(h, "battery_bank", 6, 1, 2, Direction.NORTH);
        h.assertTrue(Blueprint.needed(h.getLevel(), BlockPos.of(b.pos)).get(ours("battery_cell")) == 27, "needs 27 cells");
        build(h, b);
        h.assertTrue(b.capacity() == 135_000_000, "holds 135 MJ, not " + b.capacity());
        IEnergyStorage wall = cable(h, b, Direction.NORTH);
        int in = wall.receiveEnergy(10_000, false);
        h.assertTrue(in > 0 && b.charge() == in * 100L, "took " + in + " FE and holds " + b.charge() + " J");
        int out = wall.extractEnergy(in, false);
        h.assertTrue(out > 0 && b.charge() == (in - out) * 100L, "gave " + out + " FE and holds " + b.charge() + " J");
        h.succeed();
    }

    @GameTest(template = HALL, timeoutTicks = 400)
    public static void chemicalReactorMakesPlastic(GameTestHelper h) {
        Crafter c = (Crafter) put(h, "chemical_reactor", 6, 1, 2, Direction.NORTH);
        h.assertTrue(Blueprint.needed(h.getLevel(), BlockPos.of(c.pos)).get(ours("stirrer")) == 3, "needs 3 stirrers");
        build(h, c);
        h.assertTrue(body(c).units() == 12, "is worth 12 plants, not " + body(c).units());
        choose(h, c, "chemistry/plastic");
        factory(h).segments();
        h.assertTrue(fill(pipe(h, c, port(h, c, false, 0)), "petroleum_gas", 1000) == 1000, "takes gas");
        Port in = port(h, c, false, 0);
        in.insert(id(h, Items.COAL), 12);
        IEnergyStorage wall = cable(h, c, Direction.NORTH);
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
        h.succeedWhen(() -> h.assertTrue(c.outputCount(0) >= 24, "no plastic, status " + c.status));
    }

    /** The line takes items and a fluid through its walls. */
    @GameTest(template = HALL, timeoutTicks = 400)
    public static void assemblyLineMakesProcessingUnits(GameTestHelper h) {
        Crafter c = (Crafter) put(h, "assembly_line", 6, 1, 1, Direction.NORTH);
        build(h, c);
        h.assertTrue(body(c).units() == 60, "is worth 60 assemblers, not " + body(c).units());
        choose(h, c, "crafting/processing_unit");
        factory(h).segments();
        Port in = port(h, c, false, 0);
        h.assertTrue(fill(pipe(h, c, in), "sulfuric_acid", 1000) == 1000, "takes acid");
        in.insert(id(h, ours("circuit")), 200);
        in.insert(id(h, ours("advanced_circuit")), 20);
        in.insert(id(h, Items.QUARTZ), 50);
        IEnergyStorage wall = cable(h, c, Direction.NORTH);
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
        h.succeedWhen(() -> h.assertTrue(c.outputCount(0) >= 4, "made " + c.outputCount(0) + ", status " + c.status));
    }

    /** An assembler of the second level gets lubricant from a pipe behind it. It needs no other machine for that. */
    @GameTest(template = ROOM, timeoutTicks = 400)
    public static void assemblerTakesLubricant(GameTestHelper h) {
        Crafter a = (Crafter) put(h, "assembler_2", 2, 1, 2, Direction.NORTH);
        choose(h, a, "crafting/express_transport_belt");
        FluidNode pipe = (FluidNode) put(h, "pipe", 2, 1, 3, Direction.NORTH);
        factory(h).segments();
        pipe.boxes()[0].segment.fill(factory(h).catalog.fluids.id("lubricant"), 20_000);
        give(h, a, ours("iron_gear"), 10);
        give(h, a, ours("fast_transport_belt"), 1);
        IEnergyStorage wall = cable(h, a, Direction.NORTH);
        h.onEachTick(() -> wall.receiveEnergy(10_000, false));
        h.succeedWhen(() -> h.assertTrue(a.outputCount(0) == 1, "no blue belt, status " + a.status));
    }

    /** Water goes into a barrel, and out of it again in the next plant. */
    @GameTest(template = ROOM, timeoutTicks = 400)
    public static void barrelsCarryFluids(GameTestHelper h) {
        Crafter in = (Crafter) put(h, "chemical_plant", 1, 2, 2, Direction.NORTH), out = (Crafter) put(h, "chemical_plant", 5, 2, 2, Direction.NORTH);
        choose(h, in, "chemistry/fill_water_barrel");
        choose(h, out, "chemistry/empty_water_barrel");
        give(h, in, ours("barrel"), 1);
        FluidNode pipe = (FluidNode) put(h, "pipe", 1, 1, 2, Direction.NORTH), to = (FluidNode) put(h, "storage_tank", 5, 3, 2, Direction.NORTH);
        FluidNode back = (FluidNode) put(h, "pipe", 1, 2, 3, Direction.NORTH);
        Factory f = factory(h);
        f.segments();
        for (FluidNode p : new FluidNode[]{pipe, back}) p.boxes()[0].segment.fill(f.catalog.fluids.id("water"), 50_000);
        put(h, "inserter", 2, 2, 2, Direction.EAST);
        put(h, "transport_belt", 3, 2, 2, Direction.EAST);
        put(h, "inserter", 4, 2, 2, Direction.EAST);
        for (int x = 1; x < 6; x++) {
            Node n = node(h, new BlockPos(x, 2, 2));
            IEnergyStorage e = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(n.pos), Direction.UP);
            if (e != null) h.onEachTick(() -> e.receiveEnergy(10_000, false));
        }
        h.succeedWhen(() -> {
            f.segments();
            h.assertTrue(out.outputCount(0) == 1, "the barrel is empty again, statuses " + in.status + " and " + out.status);
            h.assertTrue(to.boxes()[0].segment.amount == 50_000, "50 water in the tank, not " + to.boxes()[0].segment.amount);
        });
    }

    /** A pump empties the pipe behind it into the pipe in front, and not the other way. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void pumpMovesFluid(GameTestHelper h) {
        FluidNode from = (FluidNode) put(h, "storage_tank", 2, 1, 4, Direction.NORTH), to = (FluidNode) put(h, "storage_tank", 2, 1, 2, Direction.NORTH);
        FluidNode pump = (FluidNode) put(h, "fluid_pump", 2, 1, 3, Direction.NORTH);
        Factory f = factory(h);
        f.segments();
        from.boxes()[0].segment.fill(f.catalog.fluids.id("crude_oil"), 100_000);
        IEnergyStorage wall = cable(h, pump, Direction.UP);
        h.onEachTick(() -> wall.receiveEnergy(10_000, false));
        h.succeedWhen(() -> h.assertTrue(to.boxes()[0].segment.amount == 100_000, "moved " + to.boxes()[0].segment.amount + ", status " + pump.status));
    }

    /** Blue belts, tunnels and splitters are three times as fast as the first ones. */
    @GameTest(template = HALL, timeoutTicks = 200)
    public static void blueBeltsCarryItems(GameTestHelper h) {
        give(h, put(h, "iron_chest", 1, 1, 3, Direction.NORTH), ours("iron_gear"), 1);
        give(h, put(h, "burner_inserter", 1, 1, 2, Direction.NORTH), Items.COAL, 1);
        put(h, "express_transport_belt", 1, 1, 1, Direction.EAST);
        put(h, "express_underground_belt", 2, 1, 1, Direction.EAST);
        h.setBlock(11, 1, 1, Content.MACHINES.get("express_underground_belt").get().defaultBlockState()
                .setValue(MachineBlock.FACING, h.getTestRotation().rotate(Direction.EAST)).setValue(MachineBlock.EXIT, true));
        put(h, "express_transport_belt", 12, 1, 1, Direction.EAST);
        give(h, put(h, "burner_inserter", 13, 1, 1, Direction.EAST), Items.COAL, 1);
        Node chest = put(h, "steel_chest", 14, 1, 1, Direction.NORTH);
        h.succeedWhen(() -> h.assertTrue(count(h, chest, ours("iron_gear")) == 1, "no gear came through the tunnel of eight blocks"));
    }

    /** A steel chest has 48 slots, and a substation serves everything within eight blocks. */
    @GameTest(template = HALL, batch = "substation", timeoutTicks = 200)
    public static void substationServesFarMachines(GameTestHelper h) {
        Node chest = put(h, "steel_chest", 1, 1, 1, Direction.NORTH);
        give(h, chest, ours("iron_gear"), 64);
        h.assertTrue(count(h, chest, ours("iron_gear")) == 64 && chest.accepts(id(h, ours("iron_gear"))) > 0, "holds gears");
        Battery b = (Battery) put(h, "accumulator", 0, 1, 7, Direction.NORTH);
        b.add(1_000_000);
        put(h, "substation", 7, 1, 7, Direction.NORTH);
        Crafter a = (Crafter) put(h, "assembler", 14, 1, 14, Direction.NORTH);
        choose(h, a, "crafting/iron_gear");
        give(h, a, ours("iron_plate"), 4);
        h.succeedWhen(() -> h.assertTrue(a.outputCount(0) == 2, "no gears at " + Pos.x(a.pos) + ", status " + a.status));
    }
}
