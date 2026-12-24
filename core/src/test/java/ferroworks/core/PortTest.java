package ferroworks.core;

import ferroworks.core.fluid.Boiler;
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

    @Test
    void carriesFromChestToChest() {
        Port in = port("input", 5, 64, 2), out = port("output", 5, 64, 0);
        Node from = f.place("chest", Pos.of(6, 64, 2), Dir.NORTH), to = f.place("chest", Pos.of(6, 64, 0), Dir.NORTH);
        from.insert(plate, 400);
        from.insert(circuit, 5);
        run(300);
        assertEquals(Halls.MACHINES, hall.machines().size());
        assertSame(hall, in.control());
        assertEquals(200, count(to, gear));
        assertEquals(0, count(from, plate));
        assertEquals(5, count(from, circuit), "what the recipe does not need stays");
        assertEquals(0, count(from, gear));
        assertSame(hall, out.control());
    }

    @Test
    void oneBlockKeepsUpWithAFastBelt() {
        port("input", 5, 64, 2);
        port("output", 5, 64, 0);
        for (int x = 14; x > 5; x--) f.place("fast_belt", Pos.of(x, 64, 2), Dir.WEST);
        for (int x = 6; x < 15; x++) f.place("fast_belt", Pos.of(x, 64, 0), Dir.EAST);
        for (int z = 0; z <= 3; z += 3) ((Boiler) f.at(Pos.of(0, 64, z))).insert(f.catalog.items.id("coal"), 45);
        int in = 0, made = 0;
        for (int t = 0; t < 1200; t++) {
            for (int l = 0; l < 2; l++) if (f.belts.put(f.belts.at(Pos.of(14, 64, 2)), l, plate)) in++;
            f.tick();
            if (f.belts.take(f.belts.at(Pos.of(14, 64, 0)), i -> i == gear) != 0 && t >= 600) made++;
        }
        // 30 plates a second make 15 gears.
        assertEquals(450, made, 15);
        assertTrue(in > 1700, "the belt keeps moving, " + in);
    }

    @Test
    void aFilterLetsOnlyOneItemThrough() {
        Port in = port("input", 5, 64, 2);
        in.setFilter(circuit);
        Node from = f.place("chest", Pos.of(6, 64, 2), Dir.NORTH);
        from.insert(plate, 50);
        run(40);
        assertEquals(50, count(from, plate));
        assertEquals(0, in.accepts(plate));
        in.setFilter(plate);
        run(40);
        assertTrue(count(from, plate) < 50);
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
        f.place("chest", Pos.of(6, 64, 2), Dir.NORTH).insert(plate, 900);
        f.place("chest", Pos.of(6, 64, 0), Dir.NORTH);
        run(77);
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        assertEquals(plate, ((Port) g.at(Pos.of(5, 64, 2))).filter());
        for (int i = 0; i < 100; i++) {
            f.tick();
            g.tick();
            assertEquals(count(f.at(Pos.of(6, 64, 0)), gear), count(g.at(Pos.of(6, 64, 0)), gear));
            assertEquals(count(f.at(Pos.of(6, 64, 2)), plate), count(g.at(Pos.of(6, 64, 2)), plate));
        }
    }
}
