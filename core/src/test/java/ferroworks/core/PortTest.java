package ferroworks.core;

import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Input and output blocks in the corners of the hall from {@link FactoryTest#hall}, whose centre is at (4, 65, 1). */
class PortTest {
    final Factory f = new Factory(TestCatalog.create());
    final int plate = f.catalog.items.id("iron_plate"), gear = f.catalog.items.id("gear"), circuit = f.catalog.items.id("circuit");
    final Crafter hall = FactoryTest.hall(f);

    Port port(String kind, int x, int y, int z) {
        f.remove(f.at(Pos.of(x, y, z)), (item, n) -> {});
        return (Port) f.place(kind, Pos.of(x, y, z), Dir.NORTH);
    }

    static int count(Node chest, int item) {
        Chest c = (Chest) chest;
        int n = 0;
        for (int i = 0; i < c.item.length; i++) if (c.item[i] == item) n += c.count[i];
        return n;
    }

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    /** An inserter on the east side of the hall between a chest and the block of the hall in the same row. */
    Chest arm(int z, boolean into) {
        f.place("inserter", Pos.of(6, 64, z), into ? Dir.WEST : Dir.EAST);
        return (Chest) f.place("chest", Pos.of(7, 64, z), Dir.NORTH);
    }

    @Test
    void insertersUseTheBlocks() {
        Port in = port("input", 5, 64, 2), out = port("output", 5, 64, 0);
        f.place("pole", Pos.of(6, 64, 1), Dir.NORTH);
        Chest from = arm(2, true), to = arm(0, false);
        from.insert(plate, 20);
        from.insert(circuit, 5);
        run(900);
        assertEquals(Halls.MACHINES, hall.machines().size());
        assertSame(hall, in.control());
        assertSame(hall, out.control());
        assertEquals(10, count(to, gear));
        assertEquals(0, count(from, plate));
        assertEquals(5, count(from, circuit), "what the recipe does not need stays");
    }

    @Test
    void nothingMovesWithoutInserters() {
        port("input", 5, 64, 2);
        port("output", 5, 64, 0);
        Node from = f.place("chest", Pos.of(6, 64, 2), Dir.NORTH), to = f.place("chest", Pos.of(6, 64, 0), Dir.NORTH);
        from.insert(plate, 20);
        hall.insert(plate, 4);
        run(100);
        assertEquals(20, count(from, plate));
        assertEquals(0, count(to, gear));
        assertEquals(2, hall.outputCount(0));
    }

    @Test
    void allOtherBlocksAreShut() {
        f.place("pole", Pos.of(6, 64, 3), Dir.NORTH);
        // The middle of the side is one of the machines, the corner a frame.
        Chest machine = arm(1, true), corner = arm(2, true);
        machine.insert(plate, 20);
        corner.insert(plate, 20);
        run(200);
        assertEquals(20, count(machine, plate));
        assertEquals(20, count(corner, plate));
        assertEquals(Node.Status.NO_INPUT_BLOCK, hall.status);
        port("input", 5, 64, 2);
        run(200);
        assertEquals(20, count(machine, plate));
        assertTrue(count(corner, plate) < 20);
        // By themselves the machines take items as usual.
        f.remove(hall, (item, n) -> {});
        run(200);
        assertTrue(count(machine, plate) < 20);
    }

    @Test
    void aFullMachineAsksForAnOutputBlock() {
        for (int t = 0; t < 100; t++) {
            if (hall.accepts(plate) > 0) hall.insert(plate, hall.accepts(plate));
            f.tick();
        }
        assertEquals(Node.Status.NO_OUTPUT_BLOCK, hall.status);
        port("output", 5, 64, 0);
        run(2);
        assertEquals(Node.Status.OUTPUT_FULL, hall.status);
    }

    @Test
    void aFilterLetsOnlyOneItemThrough() {
        Port in = port("input", 5, 64, 2);
        in.setFilter(circuit);
        f.place("pole", Pos.of(6, 64, 3), Dir.NORTH);
        Chest from = arm(2, true);
        from.insert(plate, 50);
        run(100);
        assertEquals(50, count(from, plate));
        assertEquals(0, in.accepts(plate));
        in.setFilter(plate);
        run(100);
        assertTrue(count(from, plate) < 50, "the change wakes the inserter");
    }

    @Test
    void worksOnlyInAFinishedMachine() {
        Port in = port("input", 5, 64, 2);
        run(1);
        assertSame(hall, in.control());
        f.remove(f.at(Pos.of(3, 64, 0)), (item, n) -> {});
        run(1);
        assertNull(in.control());
        assertEquals(Node.Status.INCOMPLETE, in.status);
        f.place("output", Pos.of(3, 64, 0), Dir.NORTH);
        run(1);
        assertSame(hall, in.control());
        f.remove(hall, (item, n) -> {});
        run(1);
        assertNull(in.control());
    }

    @Test
    void goesOnAfterLoading(@TempDir Path dir) throws IOException {
        Port in = port("input", 5, 64, 2);
        port("output", 5, 64, 0);
        in.setFilter(plate);
        f.place("pole", Pos.of(6, 64, 1), Dir.NORTH);
        arm(2, true).insert(plate, 900);
        arm(0, false);
        run(177);
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        assertEquals(plate, ((Port) g.at(Pos.of(5, 64, 2))).filter());
        for (int i = 0; i < 100; i++) {
            f.tick();
            g.tick();
            assertEquals(count(f.at(Pos.of(7, 64, 0)), gear), count(g.at(Pos.of(7, 64, 0)), gear));
            assertEquals(count(f.at(Pos.of(7, 64, 2)), plate), count(g.at(Pos.of(7, 64, 2)), plate));
        }
        assertTrue(count(g.at(Pos.of(7, 64, 0)), gear) > 0);
    }
}
