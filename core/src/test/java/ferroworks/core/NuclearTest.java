package ferroworks.core;

import ferroworks.core.Shape.Cell;
import ferroworks.core.Shape.Size;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.node.Body;
import ferroworks.core.node.Body.Fault;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reactor, heat pipes, heat exchangers, cooling tower and the way from uranium ore to fuel. */
class NuclearTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);

    static final Size SMALL = new Size(7, 10, 7);

    Body reactor(Size size) {
        return BigTest.build(f, "reactor", Pos.of(0, 0, 0), Dir.NORTH, size);
    }

    void port(Body b, int x, int y, int z, String kind) {
        f.remove(f.at(b.at(x, y, z)), (i, n) -> {});
        f.place(kind, b.at(x, y, z), Dir.NORTH);
        f.segments();
    }

    /** A tank in front of a wall block. */
    Node outside(Body b, int x, int y, int z, String kind) {
        long p = b.at(x, y, z);
        Node n = f.place(kind, Pos.step(p, b.outward(p)), Dir.NORTH);
        f.segments();
        return n;
    }

    void fill(Node tank, String fluid) {
        f.segments();
        tank.boxes()[0].segment.fill(c.fluids.id(fluid), 25_000 * FluidNode.UNIT);
    }

    void drain(Node tank) {
        f.segments();
        tank.boxes()[0].segment.drain(Long.MAX_VALUE);
    }

    void ticks(int n) {
        for (int i = 0; i < n; i++) f.tick();
    }

    @Test
    void reactorsAreWorthMoreWithNeighbours() {
        assertEquals(48, reactor(SMALL).units());
        assertEquals(4, ((Reactor) f.at(0)).body().groups());
        int[][] sizes = {{9, 10, 132}, {11, 10, 256}, {15, 18, 1248}};
        for (int[] s : sizes) {
            Factory g = new Factory(TestCatalog.create());
            assertEquals(s[2], BigTest.build(g, "reactor", 0, Dir.WEST, new Size(s[0], s[1], s[0])).units());
        }
    }

    @Test
    void turbinesTakeBothKindsOfSteamAndNothingElse() {
        Body t = BigTest.build(f, "turbine", Pos.of(0, 0, 0), Dir.NORTH, new Size(7, 7, 5));
        port(t, 0, 1, 2, "input");
        Node pipe = outside(t, 0, 1, 2, "pipe");
        assertEquals(0, pipe.boxes()[0].segment.fill(c.fluids.id("water"), 1000), "not even through a pipe");
        assertEquals(1000, pipe.boxes()[0].segment.fill(c.fluids.id("hot_steam"), 1000));
        f.remove(pipe, (i, n) -> {});
        Node tank = outside(t, 0, 1, 2, "tank");
        fill(tank, "water");
        f.remove(f.at(tank.pos), (i, n) -> {});
        tank = f.place("tank", Pos.step(tank.pos, Dir.WEST), Dir.NORTH);
        fill(tank, "water");
        Node between = outside(t, 0, 1, 2, "pipe");
        assertTrue(between.boxes()[0].segment != tank.boxes()[0].segment || between.boxes()[0].segment != t.ports().get(0).box().segment, "water stays out");
    }

    @Test
    void sizesFit() {
        assertEquals(new Size(9, 12, 9), Shape.REACTOR.fit(new Size(9, 13, 7)));
        assertEquals(SMALL, Shape.REACTOR.fit(new Size(1, 1, 1)));
        assertEquals(new Size(15, 24, 15), Shape.COOLER.fit(new Size(99, 99, 1)));
    }

    @Test
    void reactorNeedsItsOwnCasingAndFullColumns() {
        Body b = reactor(SMALL);
        f.remove(f.at(b.at(0, 0, 0)), (i, n) -> {});
        f.place("casing", b.at(0, 0, 0), Dir.NORTH);
        f.segments();
        assertEquals(Fault.WRONG, b.fault());
        f.remove(f.at(b.at(0, 0, 0)), (i, n) -> {});
        f.place("shield", b.at(0, 0, 0), Dir.NORTH);
        // One rod less, and that column does not count: three columns, of which one has two neighbours.
        f.remove(f.at(b.at(2, 8, 2)), (i, n) -> {});
        f.segments();
        assertTrue(b.complete());
        assertEquals(3, b.groups());
        assertEquals((3 + 4) * 4, b.units());
    }

    @Test
    void makesSteamAtFullPowerForTheFuelOfFourReactors() {
        Body b = reactor(SMALL);
        Reactor r = (Reactor) b.control;
        port(b, 1, 1, 0, "input");
        port(b, 5, 1, 0, "output");
        Node water = outside(b, 1, 1, 0, "tank"), steam = outside(b, 5, 1, 0, "tank");
        assertEquals(8, r.accepts(c.fuelCell));
        r.insert(c.fuelCell, 8);
        long made = 0;
        // It needs some time to warm up. After that, 480 MW give 4,948 units of steam each second.
        for (int i = 0; i < 2400; i++) {
            fill(water, "water");
            drain(steam);
            f.tick();
            if (i >= 1400) made += steam.boxes()[0].segment.amount;
        }
        assertEquals(480_000_000 / 97, made / 50, 480_000_000 / 97 / 50);
        assertEquals(Reactor.UP, r.rods());
        assertEquals(Status.WORKING, r.status);
        assertTrue(r.degrees() >= 500 && r.degrees() < 620, "" + r.degrees());
        // 40 MW for each column, so four of them burn a cell in 50 seconds. This is two minutes, less the start.
        assertEquals(2, r.used());
        assertEquals(5, r.cells());
    }

    @Test
    void rodsFollowDemandAndNothingIsWasted() {
        Body b = reactor(SMALL);
        Reactor r = (Reactor) b.control;
        port(b, 1, 1, 0, "input");
        port(b, 5, 1, 0, "output");
        r.insert(c.fuelCell, 5);
        ticks(6000);
        assertTrue(r.degrees() > 900 && r.degrees() < 1000, "" + r.degrees());
        assertTrue(r.rods() < 50, "" + r.rods());
        assertFalse(r.tripped());
        int cells = r.cells(), left = r.burning(), hot = r.degrees();
        ticks(6000);
        assertEquals(cells, r.cells());
        assertTrue(left - r.burning() < 30);
        assertTrue(r.degrees() - hot < 20);
    }

    @Test
    void shutsDownWhenRodsAreHeldTooHigh() {
        Body b = reactor(SMALL);
        Reactor r = (Reactor) b.control;
        port(b, 1, 1, 0, "input");
        port(b, 5, 1, 0, "output");
        r.insert(c.fuelCell, 8);
        r.setMode(Reactor.UP);
        ticks(4000);
        assertTrue(r.tripped());
        assertEquals(Status.OVERHEATED, r.status);
        assertEquals(0, r.rods());
        assertFalse(r.restart());
        // Water cools it down.
        Node water = outside(b, 1, 1, 0, "tank"), steam = outside(b, 5, 1, 0, "tank");
        for (int i = 0; i < 1000; i++) {
            fill(water, "water");
            drain(steam);
            f.tick();
        }
        assertTrue(r.degrees() < 520);
        assertTrue(r.restart());
        r.setMode(Reactor.AUTO);
        ticks(5);
        assertEquals(Status.WORKING, r.status);
    }

    @Test
    void meltsOnlyWhereItMay() {
        int[] melted = new int[1];
        f.watcher = new Factory.Watcher() {
            @Override
            public void inserterTurned(ferroworks.core.node.Inserter i) {}

            @Override
            public void melted(Reactor r) {
                melted[0]++;
            }
        };
        f.meltdown = true;
        Reactor r = (Reactor) reactor(SMALL).control;
        r.insert(c.fuelCell, 8);
        ticks(4000);
        assertEquals(0, melted[0]);
        r.setMode(Reactor.UP);
        ticks(2000);
        assertTrue(melted[0] > 0);
    }

    @Test
    void heatPipesFeedExchangers() {
        Body b = reactor(SMALL);
        Reactor r = (Reactor) b.control;
        port(b, 1, 1, 0, "input");
        port(b, 5, 1, 0, "output");
        r.insert(c.fuelCell, 8);
        // The block opens to steam until there is a heat pipe in front of it.
        assertEquals(c.fluids.id("hot_steam"), ((ferroworks.core.node.Port) f.at(b.at(5, 1, 0))).box().only());
        Node pipe = outside(b, 5, 1, 0, "heat_pipe");
        assertEquals(c.fluids.id(Heat.NAME), ((ferroworks.core.node.Port) f.at(b.at(5, 1, 0))).box().only());
        long end = Pos.step(pipe.pos, Dir.NORTH);
        f.place("heat_pipe", end, Dir.NORTH);
        // Its front faces the heat pipe.
        Exchanger e = (Exchanger) f.place("exchanger", Pos.step(end, Dir.EAST), Dir.WEST);
        Node water = f.place("tank", Pos.step(e.pos, Dir.NORTH), Dir.NORTH), steam = f.place("tank", Pos.step(e.pos, Dir.UP), Dir.NORTH);
        // An ordinary pipe takes no heat.
        Node other = f.place("pipe", Pos.step(end, Dir.WEST), Dir.NORTH);
        fill(water, "water");
        ticks(20);
        assertEquals(Status.TOO_COLD, e.status);
        long made = 0;
        for (int i = 0; i < 4000; i++) {
            fill(water, "water");
            drain(steam);
            f.tick();
            if (i >= 3000) made += steam.boxes()[0].segment.amount;
        }
        assertEquals(Status.WORKING, e.status);
        // 10 MW for 50 seconds.
        assertEquals(10_000_000L * 50 / 97, made, 10_000);
        assertEquals(r.degrees(), e.degrees(), 3);
        assertEquals(0, other.boxes()[0].segment.amount);
    }

    @Test
    void hotSteamGivesMoreThanThreeTimesThePower() {
        Body b = BigTest.build(f, "turbine", 0, Dir.NORTH, new Size(7, 7, 5));
        Turbine t = (Turbine) b.control;
        port(b, 3, 1, 0, "input");
        port(b, 1, 1, 0, "output");
        Node steam = outside(b, 3, 1, 0, "tank"), used = outside(b, 1, 1, 0, "tank");
        f.place("pole", Pos.of(2, 0, -2), Dir.NORTH);
        Node load = f.place("coupler", Pos.of(3, 0, -2), Dir.NORTH, true);
        ticks(5);
        fill(steam, "steam");
        assertEquals(6 * 1_800_000 / 20, reserve(t));
        assertEquals(6 * 1_800_000 / 20, t.most());
        drain(steam);
        fill(steam, "hot_steam");
        assertEquals(6 * 5_820_000 / 20, reserve(t));
        assertEquals(6 * 5_820_000 / 20, t.most());
        t.reserve();
        t.produce(6 * 5_820_000 / 20);
        // 60 units a second for each of the six turbines, and all of it comes out as used steam.
        assertEquals(6 * 60 / 20, used.boxes()[0].segment.amount / 1000);
        assertEquals(c.fluids.id("used_steam"), used.boxes()[0].segment.fluid);
        // Water in the pipe is no steam.
        drain(steam);
        fill(steam, "water");
        assertEquals(0, reserve(t));
    }

    long reserve(Turbine t) {
        long n = t.reserve();
        t.produce(0);
        return n;
    }

    @Test
    void coolingTowerIsRoundAndClosed() {
        for (Size s : new Size[]{new Size(7, 10, 7), new Size(11, 16, 11), new Size(15, 24, 15)}) {
            int fins = 0, walls = 0;
            for (int y = 0; y < s.height(); y++) {
                for (int z = 0; z < s.depth(); z++) {
                    for (int x = 0; x < s.width(); x++) {
                        Cell cell = Shape.COOLER.cell(s, x, y, z);
                        if (cell == Cell.FIN) fins++;
                        if (cell == Cell.WALL) walls++;
                        assertEquals(cell, Shape.COOLER.cell(s, s.width() - 1 - x, y, s.depth() - 1 - z) == Cell.CONTROL ? cell
                                : cell == Cell.CONTROL ? Cell.CONTROL : Shape.COOLER.cell(s, s.width() - 1 - x, y, s.depth() - 1 - z), "looks the same from behind");
                        if (cell != Cell.OPEN && cell != Cell.FIN) continue;
                        // Nothing gets out but at the top.
                        for (Dir d : Dir.values()) {
                            int nx = x + d.dx, ny = y + d.dy, nz = z + d.dz;
                            if (ny == s.height()) continue;
                            assertTrue(Shape.COOLER.cell(s, nx, ny, nz) != Cell.OUTSIDE, s + " at " + x + " " + y + " " + z);
                        }
                    }
                }
            }
            assertTrue(walls >= 12, "room for ports in " + s);
            assertEquals(fins, BigTest.build(new Factory(TestCatalog.create()), "cooler", 0, Dir.EAST, s).units());
        }
    }

    @Test
    void coolingTowerGivesTheWaterBack() {
        Body b = BigTest.build(f, "cooler", 0, Dir.NORTH, new Size(11, 16, 11));
        assertTrue(b.complete(), b.fault() + " " + Pos.str(b.faultAt()));
        Cooler t = (Cooler) b.control;
        // Trees may stand beside the round wall.
        assertEquals(Cell.OUTSIDE, b.cell(b.at(0, 5, 0)));
        port(b, 4, 1, 0, "input");
        port(b, 6, 1, 0, "output");
        Node steam = outside(b, 4, 1, 0, "tank"), water = outside(b, 6, 1, 0, "tank");
        fill(steam, "used_steam");
        ticks(20);
        assertEquals(60 * b.units() / 10, water.boxes()[0].segment.amount / 1000, 1);
        assertEquals(t.most(), t.cooled());
        ticks(200);
        assertEquals(2500, water.boxes()[0].segment.amount / 1000);
        assertEquals(Status.NO_INPUT, t.status);
    }

    static int count(Chest chest) {
        return java.util.Arrays.stream(chest.count).sum();
    }

    @Test
    void uraniumNeedsAcid() {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) f.deposits.set(Pos.of(x, -1, z), c.uranium, 100);
        Drill d = (Drill) f.place("electric_drill", 0, Dir.NORTH);
        Chest chest = (Chest) f.place("chest", Pos.of(0, 0, -1), Dir.NORTH);
        f.place("pole", Pos.of(1, 0, -1), Dir.NORTH);
        for (int i = 0; i < 100; i++) {
            f.feed(d, d.intakeLimit() - d.intake());
            f.tick();
        }
        assertEquals(Status.NO_INPUT, d.status);
        assertTrue(d.needsAcid());
        Node tank = f.place("tank", Pos.of(0, 0, 1), Dir.NORTH);
        f.segments();
        tank.boxes()[0].segment.fill(c.fluids.id("sulfuric_acid"), 100_000);
        for (int i = 0; i < 1601; i++) {
            f.feed(d, d.intakeLimit() - d.intake());
            f.tick();
        }
        // Half of the usual half item a second.
        assertEquals(20, count(chest), 1);
        assertEquals(100 - count(chest), tank.boxes()[0].segment.amount / 1000);
        Drill burner = (Drill) f.place("burner_drill", Pos.of(-1, 0, 0), Dir.WEST);
        assertEquals(0, burner.left(f));
    }

    @Test
    void anEmptyPipeBesideAnIronDrillStaysFree() {
        f.deposits.set(Pos.of(0, -1, 0), c.items.id("iron_ore"), 100);
        f.place("electric_drill", 0, Dir.NORTH);
        Node pipe = f.place("pipe", Pos.of(0, 0, 1), Dir.NORTH);
        f.segments();
        assertEquals(1, pipe.boxes()[0].segment.boxes.size());
    }

    @Test
    void chancesComeOutAsOftenAsTheyShould() {
        Crafter a = (Crafter) f.place("assembler", 0, Dir.NORTH);
        a.setRecipe(c.recipes.get("uranium"), (i, n) -> {});
        assertEquals(60_000L * a.proto.speed() / 500, a.rate(f), "the screen counts both kinds together");
        int light = c.items.id("light"), heavy = c.items.id("heavy"), lights = 0, heavies = 0;
        for (int i = 0; i < 80_000; i++) {
            if (a.accepts(c.uranium) > 0) a.insert(c.uranium, 1);
            f.feed(a, a.intakeLimit() - a.intake());
            f.tick();
            lights += a.extract(light, 9);
            heavies += a.extract(heavy, 9);
        }
        int crafts = 80_000 / 20;
        assertEquals(crafts / 10.0, lights, crafts * 0.02);
        assertEquals(crafts * 0.9, heavies, crafts * 0.02);
    }

    @Test
    void everyCraftOfUraniumProcessingMakesExactlyOneItem() {
        Crafter a = (Crafter) f.place("assembler", 0, Dir.NORTH);
        a.setRecipe(c.recipes.get("uranium"), (i, n) -> {});
        int light = c.items.id("light"), heavy = c.items.id("heavy"), lights = 0, heavies = 0, crafts = 0;
        for (int i = 0; i < 200_000; i++) {
            if (a.accepts(c.uranium) > 0) a.insert(c.uranium, 1);
            f.feed(a, a.intakeLimit() - a.intake());
            boolean wasRunning = a.running();
            int had = a.inputCount(0);
            f.tick();
            // A craft that has ended either stops, or starts the next one and uses up its ingredient for it.
            if (wasRunning && (!a.running() || a.inputCount(0) < had)) {
                crafts++;
                int made = a.outputCount(0) + a.outputCount(1);
                assertEquals(1, made, "craft " + crafts + " made " + made + " items");
            }
            lights += a.extract(light, 9);
            heavies += a.extract(heavy, 9);
        }
        assertTrue(crafts > 9_000, "only " + crafts + " crafts");
        assertEquals(crafts, lights + heavies, "every craft made exactly one item");
        assertEquals(crafts / 10.0, lights, crafts * 0.02);
        assertEquals(crafts * 0.9, heavies, crafts * 0.02);
    }

    @Test
    void aReactorIsTheSameAfterLoading(@TempDir Path dir) throws IOException {
        Body b = reactor(SMALL);
        Reactor r = (Reactor) b.control;
        port(b, 1, 1, 0, "input");
        port(b, 5, 1, 0, "output");
        outside(b, 5, 1, 0, "heat_pipe");
        r.insert(c.fuelCell, 5);
        r.setMode(400);
        ticks(700);
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        for (int i = 0; i < 300; i++) {
            f.tick();
            g.tick();
        }
        Reactor q = (Reactor) g.at(0);
        assertEquals(r.degrees(), q.degrees());
        assertEquals(r.burning(), q.burning());
        assertEquals(r.rods(), q.rods());
        assertEquals(400, q.mode());
        assertEquals(r.cells(), q.cells());
        assertTrue(q.degrees() > 100);
    }
}
