package ferroworks.core;

import ferroworks.core.circuit.Circuits;
import ferroworks.core.circuit.Signals;
import ferroworks.core.node.Body;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Node;
import ferroworks.core.node.RocketSilo;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rocket silos: a 5 x 4 x 5 casing machine that builds rockets, launches them and brings back space science. */
class RocketTest {
    @TempDir
    Path dir;
    final Catalog c = catalog();
    final Factory f = new Factory(c);
    final int structure = c.items.id(RocketSilo.LIGHT_STRUCTURE_ITEM), fuel = c.items.id(RocketSilo.ROCKET_FUEL_ITEM),
            unit = c.items.id(RocketSilo.CONTROL_UNIT_ITEM), satellite = c.items.id(RocketSilo.SATELLITE_ITEM),
            science = c.items.id(RocketSilo.SCIENCE_ITEM);

    static Catalog catalog() {
        Catalog c = TestCatalog.create();
        c.add(Proto.rocketSilo("rocket_silo", 400_000));
        c.packs = new int[]{c.items.id("red"), c.items.id("green"), c.items.id(RocketSilo.SCIENCE_ITEM)};
        return c;
    }

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) {
            // The boiler of the power plant must not run out of coal.
            if (f.at(FactoryTest.p(4, 1)) instanceof ferroworks.core.fluid.Boiler b && i % 100 == 0) b.insert(c.items.id("coal"), 20);
            f.tick();
        }
    }

    /** A silo with all its walls, an input block and an output block, and power from a steam plant. */
    RocketSilo silo(boolean whole) {
        FactoryTest.powerPlant(f, 4, 1);
        f.place("pole", Pos.of(4, 64, 3), Dir.NORTH);
        RocketSilo s = (RocketSilo) f.place("rocket_silo", Pos.of(4, 64, 4), Dir.NORTH);
        Body b = s.body();
        Shape.Size size = b.size();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    Shape.Cell cell = b.shape.cell(size, x, y, z);
                    if (cell == Shape.Cell.CONTROL || cell == Shape.Cell.OPEN) continue;
                    if (!whole && x == 0 && y == 2 && z == 2) continue;
                    String block = "casing";
                    if (x == 0 && y == 1 && z == 0) block = "input";
                    if (x == size.width() - 1 && y == 1 && z == size.depth() - 1) block = "output";
                    f.place(block, b.at(x, y, z), Dir.NORTH);
                }
            }
        }
        f.segments();
        return s;
    }

    void fill(RocketSilo s, int n) {
        s.insert(structure, n);
        s.insert(fuel, n);
        s.insert(unit, n);
    }

    @Test
    void aRocketSiloIsFiveByFourByFiveWithAnOpenLaunchBayAndFormsByItself() {
        RocketSilo s = silo(true);
        Body b = s.body();
        assertEquals(new Shape.Size(5, 4, 5), b.size());
        assertTrue(b.complete(), "formed by itself: " + b.fault());
        assertEquals(Shape.Cell.OPEN, b.shape.cell(b.size(), 2, 3, 2), "the middle of the roof is open");
        assertEquals(Shape.Cell.EDGE, b.shape.cell(b.size(), 2, 3, 0), "the rim of the roof is a wall");
        assertEquals(2, b.ports().size());
        assertTrue(b.gaps(f).isEmpty());
    }

    @Test
    void anIncompleteSiloShowsItsGapsAndBuildsNothing() {
        RocketSilo s = silo(false);
        assertFalse(s.body().complete());
        assertFalse(s.body().gaps(f).isEmpty(), "the hologram has something to show");
        fill(s, 10);
        run(200);
        assertEquals(0, s.parts());
        assertEquals(Node.Status.INCOMPLETE, s.status);
    }

    @Test
    void itBuildsARocketFromHundredParts() {
        RocketSilo s = silo(true);
        assertTrue(s.body().complete(), "" + s.body().fault());
        fill(s, 100);
        run(60);
        assertTrue(s.parts() > 0 && s.parts() < 100, "building: " + s.parts());
        assertTrue(s.percent() > 0 && s.percent() < 100, "percent " + s.percent() + " parts " + s.parts());
        run(2200);
        assertEquals(100, s.parts());
        assertEquals(100, s.percent());
        assertTrue(s.ready());
        assertEquals(0, s.count(RocketSilo.LIGHT_STRUCTURE));
        assertEquals(0, s.count(RocketSilo.ROCKET_FUEL));
        assertEquals(0, s.count(RocketSilo.CONTROL_UNIT));
    }

    @Test
    void aLaunchWithASatelliteBringsBackSpaceScience() {
        RocketSilo s = silo(true);
        fill(s, 100);
        s.insert(satellite, 1);
        run(2300);
        assertTrue(s.ready());
        assertTrue(s.launch());
        assertTrue(s.launching());
        assertEquals(0, s.count(RocketSilo.PAYLOAD));
        run(RocketSilo.LAUNCH_TICKS + 1);
        assertFalse(s.launching());
        assertEquals(1, s.launched());
        assertEquals(1, f.rocketsLaunched());
        assertEquals(RocketSilo.SCIENCE, s.count(RocketSilo.OUTPUT));
        assertEquals(RocketSilo.SCIENCE, s.extract(science, 5000));
        assertEquals(0, s.parts());
    }

    @Test
    void aLaunchWithoutASatelliteBringsNoSpaceScience() {
        RocketSilo s = silo(true);
        fill(s, 100);
        run(2300);
        assertTrue(s.launch());
        run(RocketSilo.LAUNCH_TICKS + 1);
        assertEquals(1, s.launched());
        assertEquals(0, s.count(RocketSilo.OUTPUT));
    }

    @Test
    void autoLaunchOnlyLaunchesWithASatellite() {
        RocketSilo s = silo(true);
        s.setAutoLaunch(true);
        fill(s, 100);
        run(2400);
        assertTrue(s.ready(), "waits without a satellite");
        assertEquals(0, s.launched());
        s.insert(satellite, 1);
        run(RocketSilo.LAUNCH_TICKS + 5);
        assertEquals(1, s.launched(), "launches by itself once a satellite is there");
    }

    @Test
    void autoLaunchLaunchesAFinishedRocketWithASatellite() {
        RocketSilo s = silo(true);
        s.setAutoLaunch(true);
        fill(s, 100);
        s.insert(satellite, 2);
        run(2300 + RocketSilo.LAUNCH_TICKS + 5);
        assertEquals(1, s.launched());
        assertEquals(1, s.count(RocketSilo.PAYLOAD));
        assertEquals(RocketSilo.SCIENCE, s.count(RocketSilo.OUTPUT));
    }

    @Test
    void labsUseSpaceScienceForEndlessResearch() {
        f.research.setTechs(List.of(
                new Research.Tech("silo", List.of(), new int[]{1, 0, 0}, 1, 1, 0, List.of()),
                new Research.Tech("mining_space", List.of("silo"), new int[]{1, 1, 1}, 2, 1, 0, 0, 0, 0, 10, true, List.of())));
        f.research.finish("silo");
        assertTrue(f.research.enqueue("mining_space"));
        FactoryTest.powerPlant(f, 0, 0);
        f.place("pole", FactoryTest.p(1, 1), Dir.NORTH);
        Lab lab = (Lab) f.place("lab", FactoryTest.p(2, 2), Dir.NORTH);
        lab.set(0, 5);
        lab.set(1, 5);
        run(100);
        assertEquals(0, f.research.level("mining_space"), "needs space science");
        assertEquals(science, lab.missing());
        lab.set(2, 5);
        run(200);
        assertTrue(f.research.level("mining_space") >= 1, "researched with space science: " + f.research.level("mining_space"));
        assertTrue(f.research.miningBonus() >= 10);
        assertTrue(f.research.enqueue("mining_space"), "endless");
    }

    @Test
    void aWiredSiloGivesOutItsProgressAndItsLaunches() {
        RocketSilo s = silo(true);
        f.place("chest", Pos.of(0, 64, 0), Dir.NORTH);
        assertTrue(Circuits.connects(s));
        assertTrue(f.circuits.connect(s.pos, 0, Pos.of(0, 64, 0), 0, 0));
        fill(s, 100);
        run(2300);
        assertEquals(100, f.circuits.signal(Pos.of(0, 64, 0), Signals.VIRTUAL + "r"));
        s.launch();
        run(RocketSilo.LAUNCH_TICKS + 2);
        assertEquals(1, f.circuits.signal(Pos.of(0, 64, 0), Signals.VIRTUAL + "l"));
    }

    @Test
    void silosAreSavedAndLoaded() throws IOException {
        RocketSilo s = silo(true);
        fill(s, 40);
        s.insert(satellite, 1);
        s.setAutoLaunch(true);
        run(300);
        int parts = s.parts();
        assertTrue(parts > 0);
        RegionStore store = new RegionStore(dir);
        store.save(f);
        Factory loaded = new Factory(catalog());
        assertTrue(new RegionStore(dir).load(loaded).problems().isEmpty());
        RocketSilo again = (RocketSilo) loaded.at(s.pos);
        assertEquals(parts, again.parts());
        assertEquals(1, again.count(RocketSilo.PAYLOAD));
        assertTrue(again.autoLaunch());
        loaded.tick();
        assertTrue(again.body().complete());
        assertEquals(14, RegionStore.VERSION);
    }
}
