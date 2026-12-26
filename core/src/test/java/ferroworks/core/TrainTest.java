package ferroworks.core;

import ferroworks.core.circuit.Circuits;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Segment;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.rail.RailSignal;
import ferroworks.core.rail.Railway;
import ferroworks.core.rail.RollingStock;
import ferroworks.core.rail.Train;
import ferroworks.core.rail.TrainStop;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainTest {
    final Factory f = new Factory(TestCatalog.create());
    final int iron = f.catalog.items.id("iron_ore"), coal = f.catalog.items.id("coal");

    static long p(int x, int z) {
        return Pos.of(x, 64, z);
    }

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    void track(int x0, int x1, int z) {
        for (int x = x0; x <= x1; x++) f.place("rail", p(x, z), Dir.EAST);
    }

    TrainStop stop(String name, int x, int z) {
        TrainStop s = (TrainStop) f.place("train_stop", p(x, z), Dir.NORTH);
        s.name(name);
        return s;
    }

    RollingStock loco(int x, int z) {
        RollingStock l = f.railway.place("locomotive", p(x, z), Dir.EAST);
        l.burner.insert(coal, 20);
        return l;
    }

    @Test
    void trackGraphJoinsStraightsCornersAndJunctions() {
        track(0, 4, 0);
        f.place("rail", p(4, 1), Dir.NORTH);
        f.place("rail", p(4, 2), Dir.NORTH);
        f.place("rail", p(3, 1), Dir.EAST);
        f.place("rail", p(5, 0), Dir.EAST);
        assertEquals(3, f.railway.links(p(4, 0)).size(), "T junction");
        assertEquals(3, f.railway.links(p(4, 1)).size(), "corner with branch");
        assertEquals(1, f.railway.links(p(0, 0)).size());
        assertEquals(5, f.railway.route(p(0, 0), p(3, 1)).size(), "0,0 -> 4,0 -> 4,1 -> 3,1");
        assertTrue(f.railway.route(p(0, 0), p(0, 5)).isEmpty());
        f.remove(f.at(p(2, 0)), (i, n) -> {});
        assertTrue(f.railway.route(p(0, 0), p(4, 2)).isEmpty(), "broken track");
    }

    @Test
    void locomotiveBurnsFuelAndMovesBetweenStops() {
        track(0, 10, 0);
        RollingStock l = f.railway.place("locomotive", p(0, 0), Dir.EAST);
        stop("A", 0, 1);
        stop("B", 10, 1);
        Train t = l.train;
        t.schedule.add(new Train.Stop("B", Train.Wait.TIME, 600));
        t.automatic = true;
        run(20);
        assertEquals(p(0, 0), l.cell, "without fuel it stays");
        assertEquals(Train.State.NO_FUEL, t.state);
        l.burner.insert(coal, 1);
        long before = l.burner.energy + l.burner.count * 4_000_000L;
        run(10);
        assertTrue(l.burner.energy + l.burner.count * 4_000_000L < before || l.cell != p(0, 0), "fuel is burned");
        run(200);
        assertEquals(p(10, 0), l.cell, "arrives at B: " + Pos.str(l.cell) + " " + t.state);
        assertTrue(t.waiting);
        assertTrue(l.parked(), "parked at the stop");
        assertTrue(l.burner.energy + l.burner.count * 4_000_000L < 4_000_000L, "burned fuel on the way");
    }

    @Test
    void coupledWagonsFollowAndWaitForEmptyAndFullCargo() {
        track(0, 12, 0);
        RollingStock fluid = f.railway.place("fluid_wagon", p(1, 0), Dir.EAST);
        RollingStock wagon = f.railway.place("cargo_wagon", p(2, 0), Dir.EAST);
        RollingStock l = loco(3, 0);
        assertEquals(3, l.train.cars.size(), "coupled");
        assertEquals(wagon.train, l.train);
        assertEquals(fluid.train, l.train);
        stop("Load", 3, 1);
        stop("Unload", 11, 1);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Unload", Train.Wait.EMPTY, 5));
        t.schedule.add(new Train.Stop("Load", Train.Wait.TIME, 600));
        t.automatic = true;
        wagon.set(0, iron, 64);
        run(300);
        assertEquals(p(11, 0), l.cell, "at unload: " + Pos.str(l.cell) + " " + t.state);
        assertEquals(p(10, 0), wagon.cell, "wagon follows: " + Pos.str(wagon.cell));
        assertEquals(p(9, 0), fluid.cell, "fluid wagon follows: " + Pos.str(fluid.cell));
        assertTrue(wagon.parked());
        assertTrue(t.waiting, "waits until empty");
        assertEquals(64, wagon.extract(iron, 64));
        run(5);
        assertFalse(t.waiting, "leaves when empty");
        run(300);
        assertEquals(p(5, 0), l.cell, "back at load: " + Pos.str(l.cell) + " " + t.state);
        assertTrue(t.waiting);
    }

    @Test
    void fullCargoCondition() {
        track(0, 6, 0);
        RollingStock wagon = f.railway.place("cargo_wagon", p(1, 0), Dir.EAST);
        RollingStock l = loco(2, 0);
        stop("Load", 2, 1);
        stop("Away", 6, 1);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Load", Train.Wait.FULL, 5));
        t.schedule.add(new Train.Stop("Away", Train.Wait.TIME, 600));
        t.automatic = true;
        run(20);
        assertTrue(t.waiting && l.parked());
        for (int i = 0; i < 40; i++) wagon.set(i, iron, 64);
        run(5);
        assertFalse(t.waiting, "leaves when full");
        run(200);
        assertEquals(p(6, 0), l.cell, Pos.str(l.cell) + " " + t.state);
    }

    @Test
    void insertersLoadAndUnloadParkedCargoWagons() {
        track(0, 6, 0);
        RollingStock wagon = f.railway.place("cargo_wagon", p(2, 0), Dir.EAST);
        RollingStock l = loco(3, 0);
        stop("Load", 3, 1);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Load", Train.Wait.TIME, 3000));
        t.automatic = true;
        Chest from = (Chest) f.place("chest", p(2, -2), Dir.NORTH);
        Inserter in = (Inserter) f.place("burner_inserter", p(2, -1), Dir.SOUTH);
        in.insert(coal, 5);
        from.insert(iron, 40);
        run(400);
        assertTrue(wagon.parked(), "parked " + t.state);
        int loaded = 0;
        for (int c : wagon.count) loaded += c;
        assertTrue(loaded > 0, "inserter loaded the wagon: " + loaded + " from " + from.count(iron));
        assertEquals(40, loaded + from.count(iron));
    }

    @Test
    void pumpsAndPipesFillAndEmptyParkedFluidWagons() {
        track(0, 6, 0);
        RollingStock w = f.railway.place("fluid_wagon", p(2, 0), Dir.EAST);
        RollingStock l = loco(3, 0);
        stop("Load", 3, 1);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Load", Train.Wait.TIME, 3000));
        t.automatic = true;
        // A tank next to the wagon.
        Node tank = f.place("tank", p(2, -1), Dir.NORTH);
        f.segments();
        int water = f.catalog.fluids.id("water");
        tank.boxes()[0].segment.fill(water, 20_000 * FluidNode.UNIT);
        run(600);
        assertTrue(w.parked(), "parked " + t.state);
        assertTrue(w.fluidAmount > 0, "pipe filled the wagon: " + w.fluidAmount);
        assertEquals(water, w.fluid);
    }

    @Test
    void railSignalsKeepTwoTrainsApart() {
        track(0, 20, 0);
        // Signal beside the track at x = 10, looking east.
        RailSignal s = (RailSignal) f.place("rail_signal", p(10, 1), Dir.EAST);
        RollingStock first = loco(14, 0);
        // The first train stands in the block behind the signal.
        RollingStock second = loco(2, 0);
        stop("End", 19, 1);
        Train t = second.train;
        t.schedule.add(new Train.Stop("End", Train.Wait.TIME, 600));
        t.automatic = true;
        run(300);
        assertTrue(Pos.x(second.cell) < 10, "stops before the signal: " + Pos.str(second.cell) + " " + t.state);
        assertFalse(s.green, "signal is red");
        // The first train leaves the block.
        f.railway.remove(first, (i, n) -> {});
        run(400);
        assertEquals(p(19, 0), second.cell, "goes on: " + Pos.str(second.cell) + " " + t.state);
    }

    @Test
    void trainStopsReadParkedTrainsOnCircuitWires() {
        track(0, 6, 0);
        RollingStock wagon = f.railway.place("cargo_wagon", p(2, 0), Dir.EAST);
        RollingStock l = loco(3, 0);
        TrainStop s = stop("Load", 3, 1);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Load", Train.Wait.TIME, 3000));
        t.automatic = true;
        wagon.set(0, iron, 12);
        Chest c = (Chest) f.place("chest", p(6, 3), Dir.NORTH);
        f.circuits.toggle(s.pos, 0, c.pos, 0, Circuits.RED);
        run(20);
        assertTrue(wagon.parked());
        assertEquals(12, f.circuits.input(c.pos, Circuits.IN).getOrDefault("iron_ore", 0), "stop reads the train " + wagon.parked() + " " + wagon.count[0] + " " + f.circuits.wiresAt(s.pos) + " " + Pos.str(wagon.cell) + " " + Pos.str(l.cell) + " " + t.state);
    }

    @Test
    void savingAndLoadingKeepsTrainsAndSchedules(@TempDir Path dir) throws Exception {
        track(0, 10, 0);
        RollingStock wagon = f.railway.place("cargo_wagon", p(2, 0), Dir.EAST);
        RollingStock l = loco(3, 0);
        stop("Load", 3, 1);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Load", Train.Wait.FULL, 7));
        t.automatic = true;
        wagon.set(0, iron, 9);
        run(30);
        RegionStore store = new RegionStore(dir);
        store.save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        assertEquals(2, g.railway.stock().size());
        assertEquals(1, g.railway.trains().size());
        RollingStock gl = g.railway.stock().stream().filter(RollingStock::locomotive).findFirst().orElseThrow();
        assertEquals(l.cell, gl.cell);
        assertTrue(gl.train.automatic);
        assertEquals(Train.Wait.FULL, gl.train.schedule.get(0).condition());
        assertEquals(7, gl.train.schedule.get(0).seconds());
        assertEquals("Load", ((TrainStop) g.at(p(3, 1))).name());
        RollingStock gw = g.railway.stock().stream().filter(RollingStock::cargo).findFirst().orElseThrow();
        assertEquals(9, gw.count[0]);
        assertEquals(gl.train, gw.train, "still coupled");
        assertEquals(20, gl.burner.count);
    }

    // ---- Signals between several trains ----

    void column(int x, int z0, int z1) {
        for (int z = z0; z <= z1; z++) f.place("rail", p(x, z), Dir.SOUTH);
    }

    RailSignal signal(int x, int z, Dir dir) {
        return (RailSignal) f.place("rail_signal", p(x, z), dir);
    }

    /** Sends the train of this locomotive round these stops, a second at each. */
    static Train shuttle(RollingStock l, String... stops) {
        for (String s : stops) l.train.schedule.add(new Train.Stop(s, Train.Wait.TIME, 1));
        l.train.automatic = true;
        return l.train;
    }

    /** How often each train arrives at a stop within these ticks. */
    int[] arrivals(int ticks, Train... trains) {
        int[] n = new int[trains.length];
        boolean[] was = new boolean[trains.length];
        for (int i = 0; i < ticks; i++) {
            for (RollingStock c : f.railway.stock()) if (c.burner != null && c.burner.count < 10) c.burner.insert(coal, 10);
            f.tick();
            for (int k = 0; k < trains.length; k++) {
                if (trains[k].waiting && !was[k]) n[k]++;
                was[k] = trains[k].waiting;
            }
        }
        return n;
    }

    @Test
    void trainsOnTwoTracksThatJoinDoNotWaitForEachOther() {
        track(0, 24, 0);
        track(0, 10, 3);
        column(0, 1, 2);
        column(10, 1, 2);
        signal(7, -1, Dir.EAST);
        signal(7, 4, Dir.EAST);
        stop("End", 24, 1);
        RollingStock a = loco(3, 0), b = loco(3, 3);
        shuttle(a, "End");
        shuttle(b, "End");
        run(400);
        RollingStock first = a.cell == p(24, 0) ? a : b, second = first == a ? b : a;
        assertEquals(p(24, 0), first.cell, "one of them goes: " + Pos.str(a.cell) + " " + a.train.state + ", " + Pos.str(b.cell) + " " + b.train.state);
        assertEquals(6, Pos.x(second.cell), "the other waits right before its signal");
        assertEquals(Train.State.RED_SIGNAL, second.train.state);
        f.railway.remove(first, (i, n) -> {});
        run(400);
        assertEquals(p(24, 0), second.cell, "then the other goes: " + second.train.state);
    }

    @Test
    void trainsKeepRunningRoundALoopWithOneWaySignals() {
        // Eastwards on z = 0 and back on z = 6.
        track(0, 40, 0);
        track(0, 40, 6);
        column(0, 1, 5);
        column(40, 1, 5);
        for (int x = 6; x <= 36; x += 10) {
            signal(x, 1, Dir.EAST);
            signal(x, 5, Dir.WEST);
        }
        stop("North", 20, -1);
        stop("South", 20, 7);
        Train a = shuttle(loco(2, 0), "North", "South"), b = shuttle(loco(12, 0), "South", "North"), c = shuttle(loco(30, 6), "North", "South");
        int[] n = arrivals(6000, a, b, c);
        for (int k : n) assertTrue(k >= 20, "all three keep running: " + java.util.Arrays.toString(n) + " " + a.state + " " + b.state + " " + c.state);
    }

    @Test
    void trainsTakeTurnsOnASingleTrackBetweenTwoStations() {
        track(0, 40, 0);
        track(0, 8, 3);
        track(32, 40, 3);
        column(8, 1, 2);
        column(32, 1, 2);
        signal(6, -1, Dir.EAST);
        signal(6, 4, Dir.EAST);
        signal(34, -1, Dir.WEST);
        signal(34, 4, Dir.WEST);
        stop("West 1", 1, -1);
        stop("West 2", 1, 4);
        stop("East 1", 39, -1);
        stop("East 2", 39, 4);
        Train a = shuttle(loco(1, 0), "East 1", "West 1"), b = shuttle(loco(39, 3), "West 2", "East 2");
        int[] n = arrivals(6000, a, b);
        for (int k : n) assertTrue(k >= 10, "both keep running: " + java.util.Arrays.toString(n) + " " + a.state + " " + b.state);
    }

    @Test
    void signalsForBothWaysAtOneRailGuardTheTrackBeyondThem() {
        track(0, 24, 0);
        RailSignal east = signal(10, 1, Dir.EAST), west = signal(10, -1, Dir.WEST);
        stop("End", 24, 1);
        RollingStock parked = loco(16, 0), l = loco(2, 0);
        shuttle(l, "End");
        run(300);
        assertEquals(p(9, 0), l.cell, "waits before the pair: " + l.train.state);
        assertEquals(Train.State.RED_SIGNAL, l.train.state);
        assertFalse(east.green, "a train stands to the east");
        assertFalse(west.green, "the waiting train stands to the west");
        f.railway.remove(parked, (i, n) -> {});
        run(2);
        assertTrue(east.green, "free");
        run(300);
        assertEquals(p(24, 0), l.cell);
        assertTrue(west.green, "free after the train has left");
    }

    @Test
    void aSignalIgnoresTheTrackBeforeIt() {
        track(0, 20, 0);
        RailSignal s = signal(10, 1, Dir.EAST);
        loco(5, 0);
        run(2);
        assertTrue(s.green, "the train stands before the signal, not behind it");
        // Track that is laid or taken away changes the stretches.
        loco(15, 0);
        run(1);
        assertFalse(s.green);
        f.remove(f.at(p(12, 0)), (i, n) -> {});
        run(1);
        assertTrue(s.green, "the stretch ends at the gap");
        f.place("rail", p(12, 0), Dir.EAST);
        run(1);
        assertFalse(s.green, "joined again");
    }

    @Test
    void aTrainBrakesForARedSignalAndWaitsWithoutBurningFuel() {
        track(0, 40, 0);
        signal(30, 1, Dir.EAST);
        stop("End", 40, 1);
        loco(35, 0);
        RollingStock l = loco(2, 0);
        Train t = shuttle(l, "End");
        int fastest = 0, last = 0;
        while (l.cell != p(29, 0)) {
            last = t.speed;
            fastest = Math.max(fastest, last);
            run(1);
            assertTrue(f.time() < 1000, "gets there: " + Pos.str(l.cell) + " " + t.state);
        }
        assertEquals(Railway.TOP_SPEED, fastest);
        assertTrue(last < Railway.TOP_SPEED / 3, "has slowed down: " + last);
        run(5);
        long fuel = l.burner.energy + l.burner.count * 4_000_000L;
        for (int i = 0; i < 100; i++) {
            run(1);
            assertEquals(Train.State.RED_SIGNAL, t.state);
            assertEquals(0, t.speed);
        }
        assertEquals(fuel, l.burner.energy + l.burner.count * 4_000_000L, "burns nothing while it waits");
    }

    @Test
    void aRunningTrainForgetsTheRailsFarBehindIt() {
        track(0, 30, 0);
        stop("A", 0, -1);
        stop("B", 30, -1);
        track(0, 30, 4);
        column(0, 1, 3);
        column(30, 1, 3);
        for (int x : new int[]{10, 20}) {
            signal(x, -1, Dir.EAST);
            signal(x, 5, Dir.WEST);
        }
        f.railway.place("cargo_wagon", p(4, 0), Dir.EAST);
        Train t = shuttle(loco(5, 0), "B", "A");
        int longest = 0;
        for (int i = 0; i < 40; i++) {
            arrivals(100, t);
            longest = Math.max(longest, t.path.size());
        }
        assertTrue(longest < 150, "path of " + longest + " rails");
    }

    @Test
    void carsGlideFromRailToRailAlsoRoundCorners() {
        track(0, 15, 0);
        column(15, 1, 15);
        stop("End", 16, 15);
        RollingStock wagon = f.railway.place("cargo_wagon", p(1, 0), Dir.EAST), l = loco(2, 0);
        shuttle(l, "End");
        for (RollingStock c : List.of(l, wagon)) assertEquals(l.train, c.train);
        double[][] was = {f.railway.pose(l, 0), f.railway.pose(wagon, 0)};
        for (int i = 0; i < 300; i++) {
            run(1);
            double[][] now = {f.railway.pose(l, 0), f.railway.pose(wagon, 0)};
            for (int k = 0; k < 2; k++) {
                double moved = Math.hypot(now[k][0] - was[k][0], now[k][2] - was[k][2]);
                assertTrue(moved < 0.5, "car " + k + " jumps from " + was[k][0] + "," + was[k][2] + " to " + now[k][0] + "," + now[k][2]);
            }
            was = now;
        }
        assertEquals(p(15, 15), l.cell);
    }
}
