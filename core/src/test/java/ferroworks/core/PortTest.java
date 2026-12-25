package ferroworks.core;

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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Input and output blocks on the walls of the assembly hall from {@link FactoryTest#hall}. */
class PortTest {
    final Factory f = new Factory(TestCatalog.create());
    final int plate = f.catalog.items.id("iron_plate"), gear = f.catalog.items.id("gear");
    final Crafter hall = FactoryTest.hall(f);

    Port port(boolean gives) {
        for (Port p : hall.body().ports()) if (p.gives() == gives) return p;
        throw new AssertionError(gives ? "no output" : "no input");
    }

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    @Test
    void portsBelongToTheHall() {
        assertEquals(Halls.MACHINES, hall.worth());
        assertSame(hall, port(false).control());
        assertSame(hall, port(true).control());
        assertTrue(port(false).accepts(plate) > 0);
    }

    @Test
    void wallsAreShut() {
        for (int y = 0; y < 3; y++) {
            for (int z = 0; z < 3; z++) {
                for (int x = 0; x < 3; x++) {
                    Node n = f.at(hall.body().at(x, y, z));
                    if (n == null || n == hall || n instanceof Port) continue;
                    assertTrue(n.shut(), "wall is shut");
                }
            }
        }
    }

    @Test
    void aMissingOutputPortIsReported() {
        Port out = port(true);
        long pos = out.pos;
        f.remove(out, (item, n) -> {});
        f.place("casing", pos, Dir.NORTH);
        for (int t = 0; t < 80; t++) {
            if (hall.accepts(plate) > 0) hall.insert(plate, hall.accepts(plate));
            f.tick();
        }
        assertEquals(Node.Status.NO_OUTPUT_BLOCK, hall.status);
        f.remove(f.at(pos), (item, n) -> {});
        f.place("output", pos, Dir.NORTH);
        run(2);
        assertTrue(hall.body().complete());
        assertSame(hall, port(true).control());
    }

    @Test
    void worksOnlyInAFinishedMachine() {
        Port in = port(false);
        assertSame(hall, in.control());
        long wall = hall.body().at(1, 2, 1);
        f.remove(f.at(wall), (item, n) -> {});
        run(1);
        assertFalse(hall.body().complete());
        assertNull(in.control());
        f.place("casing", wall, Dir.NORTH);
        run(1);
        assertSame(hall, port(false).control());
    }

    @Test
    void goesOnAfterLoading(@TempDir Path dir) throws IOException {
        hall.setRecipe(f.catalog.recipes.get("gear"), (i, n) -> {});
        for (int t = 0; t < 40; t++) {
            if (hall.accepts(plate) > 0) hall.insert(plate, hall.accepts(plate));
            f.tick();
        }
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        g.tick();
        Crafter loaded = (Crafter) g.at(hall.pos);
        assertTrue(loaded.body().complete());
        assertEquals(Halls.MACHINES, loaded.worth());
        assertEquals(hall.speed(), loaded.speed());
    }
}
