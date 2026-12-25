package ferroworks.core;

import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Body.Fault;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Larger machines form by themselves from casing, ports and a control block. */
class JoinTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);
    final int ore = c.items.id("iron_ore"), plate = c.items.id("iron_plate"), coal = c.items.id("coal");

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    /** Builds every cell except the control, which is placed first and faces north. */
    Body bank(String control, String casing, boolean ports) {
        Crafter made = (Crafter) f.place(control, Pos.of(0, 64, 0), Dir.NORTH);
        Body b = made.body();
        Shape.Size size = b.size();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    if (b.shape.cell(size, x, y, z) == Shape.Cell.CONTROL) continue;
                    String block = casing;
                    if (ports && x == 0 && y == 0 && z == 0) block = "input";
                    if (ports && x == 0 && y == 1 && z == 1) block = "output";
                    f.place(block, b.at(x, y, z), Dir.NORTH);
                }
            }
        }
        f.segments();
        return b;
    }

    Body hall() {
        Crafter made = (Crafter) f.place("hall", Pos.of(0, 64, 0), Dir.NORTH);
        Body b = made.body();
        Shape.Size size = b.size();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    Shape.Cell cell = b.shape.cell(size, x, y, z);
                    if (cell == Shape.Cell.CONTROL || cell == Shape.Cell.OPEN) continue;
                    String block = "casing";
                    if (x == 0 && y == 0 && z == 0) block = "input";
                    if (x == size.width() - 1 && y == size.height() - 1 && z == size.depth() - 1) block = "output";
                    f.place(block, b.at(x, y, z), Dir.NORTH);
                }
            }
        }
        f.segments();
        return b;
    }

    @Test
    void aFurnaceBankIsTwoByTwoByTwoAndFormsWithoutAWrench() {
        Body b = bank("furnace_control", "casing", true);
        assertEquals(new Shape.Size(2, 2, 2), b.size());
        assertTrue(b.complete(), "formed by itself: " + b.fault());
        assertEquals(Shape.MEMBERS, b.units());
        assertFalse(b.steel());
    }

    @Test
    void steelCasingMakesASteelFurnaceBank() {
        Body b = bank("furnace_control", "casing", true);
        assertTrue(b.complete());
        Crafter k = (Crafter) b.control;
        int stone = k.speed();
        for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) for (int x = 0; x < 2; x++) {
            Node n = f.at(b.at(x, y, z));
            if (n == null || n == b.control || n instanceof Port) continue;
            f.remove(n, (i, c) -> {});
            f.place("steel_casing", b.at(x, y, z), Dir.NORTH);
        }
        run(1);
        assertTrue(b.complete(), "still formed: " + b.fault());
        assertTrue(b.steel());
        assertTrue(k.speed() > stone, "steel bank is faster, " + k.speed() + " vs " + stone);
    }

    @Test
    void breakingAWallDissolvesTheBankAndItFormsAgain() {
        Body b = bank("furnace_control", "casing", true);
        assertTrue(b.complete());
        long wall = b.at(0, 1, 0);
        f.remove(f.at(wall), (i, n) -> {});
        run(1);
        assertFalse(b.complete());
        assertEquals(Fault.MISSING, b.fault());
        assertFalse(b.gaps(f).isEmpty());
        f.place("casing", wall, Dir.NORTH);
        run(1);
        assertTrue(b.complete(), "forms again: " + b.fault());
        assertTrue(b.gaps(f).isEmpty());
    }

    @Test
    void portsMayStandOnAnyBlockOfTheBank() {
        Body b = bank("furnace_control", "casing", false);
        // A corner that is not beside the control block.
        long corner = b.at(0, 1, 1);
        f.remove(f.at(corner), (i, n) -> {});
        f.place("input", corner, Dir.NORTH);
        long other = b.at(1, 1, 1);
        f.remove(f.at(other), (i, n) -> {});
        f.place("output", other, Dir.NORTH);
        run(1);
        assertTrue(b.complete(), "ports on corners: " + b.fault());
        assertEquals(2, b.ports().size());
        assertTrue(b.outwards(corner).size() >= 2, "a corner port looks out on more than one side");
    }

    @Test
    void aWrongBlockIsReportedForTheHologram() {
        Body b = bank("furnace_control", "casing", true);
        long wall = b.at(0, 0, 1);
        f.remove(f.at(wall), (i, n) -> {});
        f.place("chest", wall, Dir.NORTH);
        run(1);
        assertFalse(b.complete());
        assertEquals(Fault.WRONG, b.fault());
        assertTrue(b.gaps(f).stream().anyMatch(g -> g.pos() == wall && g.fault() == Fault.WRONG));
    }

    @Test
    void anAssemblyHallIsAThreeByThreeByThreeCasingMachine() {
        Body b = hall();
        assertEquals(new Shape.Size(3, 3, 3), b.size());
        assertTrue(b.complete(), "hall formed: " + b.fault());
        assertEquals(18, b.units());
        assertEquals(Shape.HALL, b.shape);
        // Ports on opposite corners, which used to be the only allowed places, still work, and so do edge ports.
        assertEquals(2, b.ports().size());
    }

    @Test
    void aHallPortOnAWallFaceWorks() {
        Body b = hall();
        long face = b.at(0, 1, 1);
        Node there = f.at(face);
        if (there != null) f.remove(there, (i, n) -> {});
        f.place("input", face, Dir.NORTH);
        run(1);
        assertTrue(b.complete(), "port on a wall face: " + b.fault());
        assertTrue(b.ports().stream().anyMatch(p -> p.pos == face));
    }

    @Test
    void aKilnBankFormsAsCasing() {
        Body b = bank("kiln_control", "casing", true);
        assertTrue(b.complete(), "kiln bank: " + b.fault());
        assertEquals(new Shape.Size(2, 2, 2), b.size());
    }

    @Test
    void bigMachinesNoLongerWaitToBeJoined() {
        Body b = BigTest.place(f, "vat", 0, Dir.NORTH, new Shape.Size(3, 3, 3));
        assertTrue(b.complete(), "tank forms by itself: " + b.fault());
    }

    @Test
    void goesOnAfterLoading(@TempDir Path dir) throws IOException {
        Body b = bank("furnace_control", "casing", true);
        assertTrue(b.complete());
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        Body loaded = ((Big) g.at(b.control.pos)).body();
        g.tick();
        assertTrue(loaded.complete());
        assertEquals(Shape.MEMBERS, loaded.units());
    }
}
