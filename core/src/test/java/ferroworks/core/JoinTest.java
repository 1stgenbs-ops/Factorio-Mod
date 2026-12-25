package ferroworks.core;

import ferroworks.core.Shape.Size;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Body.Fault;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.node.Port;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Blocks become one machine when a player joins them, and furnaces can be joined around a control block in any place. */
class JoinTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);
    final int ore = c.items.id("iron_ore"), plate = c.items.id("iron_plate"), coal = c.items.id("coal");

    /** Eight blocks from this corner on. The order of the names is x, then y, then z. */
    static Body eight(Factory f, long corner, String... blocks) {
        Body b = null;
        for (int i = 0; i < 8; i++) {
            if (blocks[i] == null) continue;
            Node n = f.place(blocks[i], Pos.add(corner, i & 1, i >> 1 & 1, i >> 2), Dir.NORTH);
            if (n instanceof Big g && g.body() != null) b = g.body();
        }
        f.segments();
        return b;
    }

    /** Furnaces with the control, input and output blocks at these three places. */
    static Body furnaces(Factory f, long corner, String furnace, int control, int in, int out) {
        String[] blocks = new String[8];
        for (int i = 0; i < 8; i++) blocks[i] = i == control ? "furnace_control" : i == in ? "input" : i == out ? "output" : furnace;
        return eight(f, corner, blocks);
    }

    void break_(long pos) {
        f.remove(f.at(pos), (item, n) -> {});
        f.segments();
    }

    void put(String block, long pos) {
        f.place(block, pos, Dir.NORTH);
        f.segments();
    }

    @Test
    void nothingIsJoinedByAccident() {
        Body b = BigTest.place(f, "vat", 0, Dir.NORTH, new Size(3, 3, 3));
        assertFalse(b.complete());
        assertEquals(Fault.APART, b.fault());
        assertTrue(f.join(b.control));
        assertTrue(b.complete());
        assertTrue(f.join(b.control), "once more does no harm");
        long wall = b.at(0, 1, 1);
        break_(wall);
        assertFalse(b.complete());
        assertFalse(f.join(b.control));
        assertEquals(Fault.MISSING, b.fault());
        put("glass", wall);
        assertTrue(b.complete(), "it goes on by itself after a repair");
        b.resize(f, new Size(3, 4, 3));
        b.resize(f, new Size(3, 3, 3));
        f.segments();
        assertEquals(Fault.APART, b.fault(), "another size is another machine");
    }

    /** Robots build one block after the other, and nobody stands there with a tool. */
    @Test
    void aCopyWorksAsSoonAsAllBlocksAreThere() {
        Body b = eight(f, 0, "furnace_control", "input", "output", "stone_furnace", "stone_furnace", "stone_furnace", "stone_furnace", null);
        f.expect(b.control);
        f.segments();
        assertFalse(b.complete());
        put("stone_furnace", Pos.of(1, 1, 1));
        assertTrue(b.complete());
    }

    /** In a row of them, each control block could also join half of the next machine. */
    @Test
    void rowsAreJoinedInTheRightPairs() {
        // Built one after the other, and joined from the middle outwards.
        List<Body> row = new ArrayList<>();
        for (int i = 0; i < 4; i++) row.add(furnaces(f, Pos.of(2 * i, 0, 0), "stone_furnace", 1, 0, 5));
        for (int i : new int[] {2, 1, 3, 0}) assertTrue(f.join(row.get(i).control), "machine " + i);
        for (int i = 0; i < 4; i++) assertEquals(Pos.of(2 * i, 0, 0), row.get(i).at(0, 0, 0));
    }

    /** What a blueprint knows about joined blocks is seen from the control block, so it can be turned. */
    @Test
    void aCopyKnowsWhichBlocksBelongTogether() {
        for (Dir d : new Dir[] {Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST}) {
            for (int i = 0; i < 8; i++) {
                Factory g = new Factory(c);
                Body b = ((Big) g.place("furnace_control", Pos.of(0, 0, 0), d)).body(), same = ((Big) g.place("furnace_control", Pos.of(9, 0, 0), d)).body();
                b.show(new Size(2, 2, 2), i);
                int[] r = b.reach();
                same.setReach(g, r[0], r[1], r[2]);
                g.segments();
                assertEquals(i, same.corner());
                // The block to the right of the control block, or to its left.
                Dir side = r[0] > 0 ? d.right() : d.left();
                assertTrue(b.covers(Pos.step(0, side)) && !b.covers(Pos.step(0, side.opposite())));
                assertTrue(b.covers(Pos.step(0, r[2] > 0 ? d.opposite() : d)));
            }
        }
    }

    @Test
    void theToolFindsTheControlBlockFromEveryPart() {
        Body b = BigTest.place(f, "vat", 0, Dir.NORTH, new Size(3, 3, 3));
        long corner = b.at(2, 2, 2);
        assertSame(b.control, f.controlFor(corner));
        f.join(b.control);
        assertSame(b.control, f.controlFor(corner));
        assertNull(f.controlFor(Pos.of(9, 9, 9)));
        Body furnaces = furnaces(f, Pos.of(20, 0, 0), "stone_furnace", 7, 0, 1);
        assertSame(furnaces.control, f.controlFor(Pos.of(20, 0, 0)), "an input block");
        assertSame(furnaces.control, f.controlFor(Pos.of(20, 1, 0)), "a furnace");
    }

    @Test
    void aHallHasToBeJoinedToo() {
        List<Long> frames = new ArrayList<>();
        Crafter hall = null;
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    long pos = Pos.of(x, y, z);
                    switch (Halls.part(x, y, z, Dir.EAST)) {
                        case FRAME -> frames.add(f.place("frame", pos, Dir.NORTH).pos);
                        case CONTROL -> hall = (Crafter) f.place("hall", pos, Dir.EAST);
                        case MACHINE -> f.place("assembler", pos, Dir.NORTH);
                    }
                }
            }
        }
        f.tick();
        assertTrue(hall.machines().isEmpty());
        assertTrue(Halls.gaps(f, hall).none());
        break_(frames.get(3));
        assertFalse(f.join(hall));
        assertEquals(new Halls.Gaps(1, 0, frames.get(3)), Halls.gaps(f, hall));
        put("frame", frames.get(3));
        assertTrue(hall.machines().isEmpty(), "that click did not count");
        assertSame(hall, f.controlFor(frames.get(5)));
        assertTrue(f.join(hall));
        assertEquals(18, hall.machines().size());
        break_(frames.get(3));
        assertTrue(hall.machines().isEmpty());
        put("frame", frames.get(3));
        assertEquals(18, hall.machines().size());
    }

    @Test
    void theControlBlockMayBeAnywhere() {
        for (int control = 0; control < 8; control++) {
            for (int in = 0; in < 8; in++) {
                for (int out = 0; out < 8; out++) {
                    if (control == in || in == out || control == out) continue;
                    Factory f = new Factory(TestCatalog.create());
                    Body b = furnaces(f, Pos.of(-1, 5, -1), "stone_furnace", control, in, out);
                    assertEquals(Fault.APART, b.fault());
                    assertTrue(f.join(b.control));
                    assertEquals(5, b.members().size());
                    assertEquals(5000, ((Crafter) b.control).speed());
                }
            }
        }
    }

    @Test
    void fiveFurnacesWorkAsOneForLessFuel() {
        Body b = furnaces(f, 0, "stone_furnace", 2, 0, 1);
        f.join(b.control);
        Crafter k = (Crafter) b.control;
        assertEquals(5 * 90_000 * 4 / 5, k.watts());
        Node in = f.at(0), out = f.at(Pos.of(1, 0, 0));
        assertSame(k, f.at(Pos.of(0, 0, 1)).master());
        in.insert(coal, in.accepts(coal));
        assertEquals(5, k.burner.count);
        int made = 0;
        // Five at 3.2 seconds each.
        for (int i = 0; i < 640; i++) {
            if (in.accepts(ore) > 0) in.insert(ore, in.accepts(ore));
            f.tick();
            made += out.extract(plate, 100);
        }
        assertEquals(50, made);
        // 32 seconds at 360 kW are 11.5 MJ, almost three pieces of coal.
        assertEquals(2, k.burner.count);
        assertEquals(2000, ((Crafter) f.at(Pos.of(0, 0, 1))).pollution());
        assertEquals(0, k.pollution());
    }

    @Test
    void insertersUseTheTwoBlocks() {
        Body b = furnaces(f, 0, "stone_furnace", 2, 0, 1);
        f.join(b.control);
        // West of the input block, east of the output block, and one at a furnace, which is shut now.
        Chest from = (Chest) f.place("chest", Pos.of(-2, 0, 0), Dir.NORTH), to = (Chest) f.place("chest", Pos.of(3, 0, 0), Dir.NORTH);
        Chest shut = (Chest) f.place("chest", Pos.of(-2, 0, 1), Dir.NORTH);
        for (long p : new long[]{Pos.of(-1, 0, 0), Pos.of(2, 0, 0), Pos.of(-1, 0, 1)}) f.place("burner_inserter", p, Dir.EAST).insert(coal, 5);
        from.insert(coal, 5);
        from.insert(ore, 20);
        shut.insert(ore, 20);
        for (int i = 0; i < 1000; i++) f.tick();
        assertEquals(20, FactoryTest.count(to, plate));
        assertEquals(20, FactoryTest.count(shut, ore));
    }

    @Test
    void theClickSaysWhatIsMissing() {
        String s = "stone_furnace";
        Body b = eight(f, 0, s, s, "furnace_control", s, s, s, "input", null);
        assertFalse(f.join(b.control));
        assertEquals(Fault.NO_OUTPUT, b.fault());
        assertEquals(Pos.of(1, 1, 1), b.faultAt());
        put("input", Pos.of(1, 1, 1));
        assertEquals(Fault.PORTS, b.fault());
        break_(Pos.of(1, 1, 1));
        put("output", Pos.of(1, 1, 1));
        assertEquals(Fault.APART, b.fault(), "a click that failed does not count");
        break_(0);
        assertFalse(f.join(b.control));
        assertEquals(Fault.MISSING, b.fault());
        assertEquals(1, b.missing());
        put("electric_furnace", 0);
        assertEquals(Fault.WRONG, b.fault(), "it burns nothing");
        break_(0);
        put("steel_furnace", 0);
        assertEquals(Fault.MIXED, b.fault());
        assertEquals(0, b.faultAt());
    }

    @Test
    void rowsOfFurnacesInOldWorldsStaySingle() {
        for (int x = 0; x < 6; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) f.place("stone_furnace", Pos.of(x, y, z), Dir.NORTH);
        f.segments();
        assertNull(f.controlFor(0));
        assertSame(f.at(0), f.masterAt(0));
    }

    @Test
    void itWaitsUntilAllFurnacesAreSteel() {
        Body b = furnaces(f, 0, "stone_furnace", 2, 0, 1);
        f.join(b.control);
        Crafter k = (Crafter) b.control;
        k.insert(ore, 4);
        List<Crafter> old = b.members();
        for (int i = 0; i < 5; i++) {
            f.swap(old.get(i), c.protos.get("steel_furnace"), Dir.NORTH, false, (item, n) -> {});
            f.tick();
            assertEquals(i == 4, b.complete());
            if (i < 4) assertEquals(Fault.MIXED, b.fault());
        }
        assertEquals(10_000, k.speed());
        assertEquals(4, k.inputCount(0));
    }

    @Test
    void itCanBeBuiltAgainOnAnotherSide() {
        Body b = furnaces(f, 0, "stone_furnace", 0, 1, 2);
        f.join(b.control);
        for (int i = 1; i < 8; i++) break_(Pos.add(0, i & 1, i >> 1 & 1, i >> 2));
        assertFalse(b.complete());
        for (int i = 1; i < 8; i++) put(i == 1 ? "input" : i == 2 ? "output" : "stone_furnace", Pos.add(0, -(i & 1), i >> 1 & 1, i >> 2));
        assertFalse(b.complete(), "these are other blocks");
        assertTrue(f.join(b.control));
        assertTrue(b.complete());
        assertTrue(b.covers(Pos.of(-1, 1, 1)));
        assertFalse(b.covers(Pos.of(1, 1, 1)));
    }

    @Test
    void neighboursDoNotShareFurnaces() {
        Body a = furnaces(f, 0, "stone_furnace", 0, 1, 2);
        f.join(a.control);
        Body b = furnaces(f, Pos.of(2, 0, 0), "stone_furnace", 0, 1, 2);
        assertEquals(Fault.APART, b.fault(), "it finds its own, not those of its neighbour");
        assertTrue(f.join(b.control));
        assertTrue(a.complete());
        for (Crafter m : a.members()) assertFalse(b.members().contains(m));
    }

    @Test
    void joinedKilnsMixMetals() {
        String s = "kiln";
        Body b = eight(f, 0, s, s, s, "input", "kiln_control", s, s, "output");
        assertTrue(f.join(b.control));
        Crafter k = (Crafter) b.control;
        k.setRecipe(c.recipes.get("bronze"), (item, n) -> {});
        Port in = (Port) f.at(Pos.of(1, 1, 0));
        in.insert(coal, 5);
        int made = 0;
        for (int i = 0; i < 130; i++) {
            made += f.at(Pos.of(1, 1, 1)).extract(c.items.id("bronze"), 100);
            for (String m : new String[]{"copper_plate", "tin_plate"}) if (in.accepts(c.items.id(m)) > 0) in.insert(c.items.id(m), in.accepts(c.items.id(m)));
            f.tick();
        }
        // Five times four in 6.4 seconds.
        assertEquals(20, made);
        assertEquals(Status.WORKING, f.at(0).status);
    }

    @Test
    void goesOnAfterLoading(@TempDir Path dir) throws IOException {
        Body b = furnaces(f, Pos.of(-1, 0, -1), "stone_furnace", 7, 1, 2);
        f.join(b.control);
        ((Crafter) b.control).insert(ore, 9);
        b.control.insert(coal, 3);
        Body half = furnaces(f, Pos.of(20, 0, 0), "steel_furnace", 3, 1, 2);
        Body vat = BigTest.build(f, "vat", Pos.of(40, 0, 0), Dir.NORTH, new Size(3, 3, 3));
        Crafter hall = FactoryTest.hall(f);
        for (int i = 0; i < 20; i++) f.tick();
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        assertTrue(new RegionStore(dir).load(g).problems().isEmpty());
        for (int i = 0; i < 100; i++) for (Factory h : new Factory[]{f, g}) h.tick();
        Crafter was = (Crafter) b.control, now = (Crafter) g.at(b.control.pos);
        assertTrue(now.body().complete());
        assertEquals(was.progress(), now.progress());
        assertEquals(was.outputCount(0), now.outputCount(0));
        assertTrue(((Big) g.at(vat.control.pos)).body().complete());
        assertEquals(18, ((Crafter) g.at(hall.pos)).machines().size());
        assertEquals(Fault.APART, ((Big) g.at(half.control.pos)).body().fault());
        // What was joined and then broken still knows its place.
        for (Factory h : new Factory[]{f, g}) h.remove(h.at(Pos.of(-1, 0, -1)), (item, n) -> {});
        f.segments();
        new RegionStore(dir).save(f);
        Factory k = new Factory(TestCatalog.create());
        new RegionStore(dir).load(k);
        k.place("stone_furnace", Pos.of(-1, 0, -1), Dir.NORTH);
        k.segments();
        assertTrue(((Big) k.at(b.control.pos)).body().complete());
    }
}
