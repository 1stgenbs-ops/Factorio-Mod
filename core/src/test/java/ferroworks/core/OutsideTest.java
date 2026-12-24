package ferroworks.core;

import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import org.junit.jupiter.api.Test;

import java.util.function.IntPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Inserters and drills next to blocks that are not part of the factory. */
class OutsideTest {
    /** A box of another mod. It never tells anyone when it changes. */
    private static final class Strange extends Node {
        int item, count, room = 1000, looks;

        Strange() {
            super(0, null, 0, Dir.NORTH);
        }

        @Override
        public boolean silent() {
            return true;
        }

        @Override
        public int accepts(int id) {
            looks++;
            return room - count;
        }

        @Override
        public void insert(int id, int n) {
            item = id;
            count += n;
        }

        @Override
        public int offers(IntPredicate wanted) {
            looks++;
            return count > 0 && wanted.test(item) ? item : 0;
        }

        @Override
        public int extract(int id, int max) {
            int n = Math.min(max, count);
            count -= n;
            return n;
        }
    }

    private final Factory f = new Factory(TestCatalog.create());
    private final Strange strange = new Strange();
    private final int plate = f.catalog.items.id("iron_plate"), coal = f.catalog.items.id("coal");

    private Inserter arm(long pos, Dir dir) {
        Inserter i = (Inserter) f.place("burner_inserter", pos, dir);
        i.insert(coal, 5);
        return i;
    }

    private void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    @Test
    void inserterTakesFromOutsideWhenSomethingAppears() {
        f.outside = (pos, side) -> pos == Pos.of(0, 0, 0) && side == Dir.EAST ? strange : null;
        arm(Pos.of(1, 0, 0), Dir.EAST);
        Chest chest = (Chest) f.place("chest", Pos.of(2, 0, 0), Dir.NORTH);
        run(100);
        assertTrue(strange.looks < 30, "it looks only now and then, not " + strange.looks + " times");
        strange.insert(plate, 3);
        run(120);
        assertEquals(3, chest.count[0]);
        assertEquals(0, strange.count);
    }

    @Test
    void inserterWaitsWhileTheOutsideIsFull() {
        f.outside = (pos, side) -> pos == Pos.of(2, 0, 0) && side == Dir.WEST ? strange : null;
        Chest chest = (Chest) f.place("chest", Pos.of(0, 0, 0), Dir.NORTH);
        chest.insert(plate, 5);
        arm(Pos.of(1, 0, 0), Dir.EAST);
        strange.room = 2;
        run(200);
        assertEquals(2, strange.count);
        strange.room = 1000;
        run(120);
        assertEquals(5, strange.count);
    }

    @Test
    void drillFillsAnOutsideBox() {
        f.outside = (pos, side) -> pos == Pos.of(1, 0, 0) ? strange : null;
        f.deposits.set(Pos.of(0, -1, 0), f.catalog.items.id("iron_ore"), 3);
        f.place("burner_drill", Pos.of(0, 0, 0), Dir.EAST).insert(coal, 5);
        run(300);
        assertEquals(3, strange.count);
    }

    @Test
    void beltItemsCanBeSeenAndTakenOneByOne() {
        Belt b = null;
        for (int x = 0; x < 2; x++) {
            f.place("belt", Pos.of(x, 0, 0), Dir.EAST);
            b = f.belts.at(Pos.of(x, 0, 0));
        }
        assertTrue(f.belts.put(b, 0, plate, true), "there is room");
        assertEquals(0, f.belts.itemCount(), "asking adds nothing");
        assertTrue(f.belts.put(b, 0, plate));
        assertTrue(!f.belts.put(b, 0, coal, true), "the place is taken");
        run(2);
        for (int i = 0; i < 20 && !f.belts.put(b, 0, coal); i++) f.tick();
        assertEquals(plate, f.belts.peek(b, 0, 0));
        assertEquals(coal, f.belts.peek(b, 0, 1));
        assertEquals(0, f.belts.peek(b, 0, 2));
        assertEquals(0, f.belts.peek(b, 1, 0));
        assertEquals(coal, f.belts.takeAt(b, 0, 1));
        assertEquals(plate, f.belts.peek(b, 0, 0));
        assertEquals(1, f.belts.itemCount());
        assertTrue(Belts.PER_LANE == 4);
    }
}
