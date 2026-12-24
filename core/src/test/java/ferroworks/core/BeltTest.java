package ferroworks.core;

import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.core.belt.Lane;
import ferroworks.core.belt.Line;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BeltTest {
    final Factory f = new Factory(TestCatalog.create());
    final int iron = f.catalog.items.id("iron_ore"), copper = f.catalog.items.id("copper_ore");
    int spilled;

    {
        f.spill = (pos, item) -> spilled++;
    }

    long p(int x, int z) {
        return Pos.of(x, 64, z);
    }

    void row(String belt, int x0, int x1, int z) {
        for (int x = x0; x <= x1; x++) f.place(belt, p(x, z), Dir.EAST);
    }

    /** Keeps both lanes of a belt as full as they go. */
    void feed(long pos, int item) {
        for (int l = 0; l < 2; l++) f.belts.put(f.belts.at(pos), l, item);
    }

    /** Removes everything that reaches a belt and returns how much it was. */
    int drain(long pos) {
        int n = 0;
        while (f.belts.take(f.belts.at(pos), i -> true) != 0) n++;
        return n;
    }

    void checkSpacing() {
        for (Line line : f.belts.lines()) {
            for (Lane lane : line.lanes) {
                int d = 0;
                for (int i = 0; i < lane.size(); i++) {
                    assertTrue(lane.gap(i) >= 0, "items overlap: " + lane);
                    d += lane.gap(i) + (i == 0 ? 0 : Belts.SPACING);
                }
                assertEquals(d, lane.tailDist());
                assertTrue(d <= line.length + line.speed, "item before the start of its line");
            }
        }
    }

    @Test
    void straightBeltsBecomeOneLine() {
        row("belt", 0, 9, 0);
        assertEquals(1, f.belts.lines().size());
        assertEquals(2560, f.belts.lines().get(0).length);
        f.remove(f.at(p(5, 0)), (i, n) -> {});
        assertEquals(2, f.belts.lines().size());
        f.place("belt", p(5, 0), Dir.EAST);
        assertEquals(1, f.belts.lines().size());
    }

    @Test
    void deadEndHoldsEightItemsPerBlock() {
        row("belt", 0, 4, 0);
        for (int t = 0; t < 2000; t++) {
            feed(p(0, 0), iron);
            f.tick();
        }
        checkSpacing();
        // The last block is where items are put in the middle, so only the other four are certain to be full.
        int n = 0;
        for (int x = 1; x <= 4; x++) for (int[] lane : f.belts.tileItems(f.belts.at(p(x, 0)))) n += lane.length / 2;
        assertEquals(4 * 8, n);
    }

    /** Lets a full belt flow, over a distance that needs several lines. */
    void throughput(String belt, double perSecond) {
        row(belt, 0, 199, 0);
        for (int t = 0; t < 4000; t++) {
            for (int x = 0; x < 200; x += 20) feed(p(x, 0), iron);
            f.tick();
        }
        int out = 0;
        for (int t = 0; t < 200; t++) {
            f.tick();
            int n = drain(p(199, 0));
            if (t >= 100) out += n;
        }
        checkSpacing();
        assertEquals(perSecond * 5, out, 3);
    }

    @Test
    void basicBeltMovesFifteenPerSecond() {
        throughput("belt", 15);
    }

    @Test
    void expressBeltMovesFortyFivePerSecond() {
        throughput("express_belt", 45);
    }

    @Test
    void curveKeepsLanes() {
        f.place("belt", p(0, 0), Dir.EAST);
        f.place("belt", p(1, 0), Dir.SOUTH);
        f.place("belt", p(1, 1), Dir.SOUTH);
        assertEquals(1, f.belts.lines().size());
        f.belts.put(f.belts.at(p(0, 0)), 0, iron);
        for (int t = 0; t < 100; t++) f.tick();
        assertEquals(1, f.belts.tileItems(f.belts.at(p(1, 1)))[0].length / 2);
        assertEquals(0, f.belts.tileItems(f.belts.at(p(1, 1)))[1].length);
    }

    @Test
    void sideLoadFillsOnlyTheNearLane() {
        row("belt", 0, 5, 0);
        f.place("belt", p(2, 1), Dir.NORTH); // comes from the right-hand side
        for (int t = 0; t < 600; t++) {
            feed(p(2, 1), copper);
            f.tick();
        }
        checkSpacing();
        int[][] end = f.belts.tileItems(f.belts.at(p(5, 0)));
        assertEquals(0, end[0].length);
        assertEquals(4, end[1].length / 2);
    }

    @Test
    void sideLoadReachesFullLaneSpeed() {
        row("belt", 0, 5, 0);
        for (int z = 10; z >= 1; z--) f.place("belt", p(2, z), Dir.NORTH);
        int out = 0;
        for (int t = 0; t < 1000; t++) {
            feed(p(2, 10), copper);
            feed(p(2, 8), copper);
            f.tick();
            int n = drain(p(5, 0));
            if (t >= 600) out += n;
        }
        assertEquals(7.5 * 20, out, 5);
    }

    @Test
    void undergroundPassesBelowOtherThings() {
        f.place("belt", p(0, 0), Dir.EAST);
        f.place("underground", p(1, 0), Dir.EAST, false);
        f.place("chest", p(3, 0), Dir.NORTH);
        f.place("underground", p(6, 0), Dir.EAST, true);
        f.place("belt", p(7, 0), Dir.EAST);
        assertEquals(1, f.belts.lines().size());
        f.belts.put(f.belts.at(p(0, 0)), 0, iron);
        for (int t = 0; t < 200; t++) f.tick();
        assertEquals(1, drain(p(7, 0)));
    }

    @Test
    void undergroundDoesNotReachTooFar() {
        f.place("underground", p(1, 0), Dir.EAST, false);
        f.place("underground", p(7, 0), Dir.EAST, true);
        assertEquals(2, f.belts.lines().size());
    }

    @Test
    void splitterSharesEvenly() {
        row("belt", 0, 3, 0);
        f.place("splitter", p(4, 0), Dir.EAST);
        f.place("splitter", p(4, 1), Dir.EAST);
        row("belt", 5, 8, 0);
        row("belt", 5, 8, 1);
        int a = 0, b = 0;
        for (int t = 0; t < 1000; t++) {
            feed(p(0, 0), iron);
            f.tick();
            a += drain(p(8, 0));
            b += drain(p(8, 1));
        }
        assertTrue(a > 100, "only " + a);
        assertTrue(Math.abs(a - b) <= 2, a + " and " + b);
    }

    @Test
    void oneSplitterBlockIsAPlainBelt() {
        row("belt", 0, 3, 0);
        f.place("splitter", p(4, 0), Dir.EAST);
        row("belt", 5, 8, 0);
        int n = 0;
        for (int t = 0; t < 1000; t++) {
            feed(p(0, 0), iron);
            f.tick();
            n += drain(p(8, 0));
        }
        assertTrue(n > 200, "only " + n);
    }

    @Test
    void splitterUsesTheFreeSideWhenOneIsBlocked() {
        row("belt", 0, 3, 0);
        f.place("splitter", p(4, 0), Dir.EAST);
        f.place("splitter", p(4, 1), Dir.EAST);
        row("belt", 5, 8, 0);
        row("belt", 5, 8, 1);
        int late = 0;
        for (int t = 0; t < 2000; t++) {
            feed(p(0, 0), iron);
            f.tick();
            int n = drain(p(8, 0));
            if (t >= 1600) late += n;
        }
        checkSpacing();
        assertTrue(late > 200, "only " + late);
    }

    /** Two belts into a splitter at x = 4 and two out of it, in rows 0 (left) and 1 (right). */
    Belt[] cross(boolean out0, boolean out1) {
        row("belt", 0, 3, 0);
        row("belt", 0, 3, 1);
        f.place("splitter", p(4, 0), Dir.EAST);
        f.place("splitter", p(4, 1), Dir.EAST);
        if (out0) row("belt", 5, 8, 0);
        if (out1) row("belt", 5, 8, 1);
        return new Belt[]{f.belts.at(p(4, 0)), f.belts.at(p(4, 1))};
    }

    /** Feeds one item per input, or 0 for none, and counts iron and copper at the end of each output. */
    int[][] flow(int ticks, int in0, int in1) {
        int[][] n = new int[2][2];
        for (int t = 0; t < ticks; t++) {
            if (in0 != 0) feed(p(0, 0), in0);
            if (in1 != 0) feed(p(0, 1), in1);
            f.tick();
            for (int z = 0; z < 2; z++) {
                Belt b = f.belts.at(p(8, z));
                if (b == null) continue;
                while (f.belts.take(b, i -> i == iron) != 0) n[z][0]++;
                while (f.belts.take(b, i -> i == copper) != 0) n[z][1]++;
            }
        }
        checkSpacing();
        return n;
    }

    @Test
    void filterSortsItems() {
        Belt[] s = cross(true, true);
        s[1].setFilter(copper);
        int[][] n = flow(1500, iron, copper);
        assertTrue(n[0][0] > 400 && n[1][1] > 400, n[0][0] + " iron and " + n[1][1] + " copper");
        assertEquals(0, n[0][1] + n[1][0]);
        // On the other half instead. Only one of them has a filter.
        s[0].setFilter(copper);
        assertEquals(0, s[1].filter());
        flow(200, iron, copper);
        n = flow(1500, iron, copper);
        assertTrue(n[1][0] > 400 && n[0][1] > 400, n[1][0] + " iron and " + n[0][1] + " copper");
        assertEquals(0, n[0][0] + n[1][1]);
    }

    @Test
    void filterHoldsItemsBackWhenTheirSideIsFull() {
        Belt[] s = cross(true, false);
        s[1].setFilter(copper);
        flow(300, copper, iron);
        // The copper has nowhere to go. The iron from the other side still passes.
        int[][] n = flow(1000, copper, iron);
        assertEquals(0, n[0][1]);
        assertTrue(n[0][0] > 300, "only " + n[0][0]);
    }

    @Test
    void bothInputsGetTheSameShareOfOneOutput() {
        cross(true, false);
        flow(300, iron, copper);
        int[][] n = flow(3000, iron, copper);
        int full = 3000 * 24 / Belts.SPACING * 2;
        assertTrue(n[0][0] + n[0][1] > full * 0.98, "only " + (n[0][0] + n[0][1]) + " of " + full);
        assertTrue(Math.abs(n[0][0] - n[0][1]) <= 4, n[0][0] + " and " + n[0][1]);
    }

    @Test
    void outputPriorityFillsOneSideFirst() {
        Belt[] s = cross(true, true);
        s[1].setFirst(Belt.FIRST_OUT);
        flow(300, iron, 0);
        int[][] n = flow(1000, iron, 0);
        assertEquals(0, n[0][0]);
        assertTrue(n[1][0] > 700, "only " + n[1][0]);
        // Two full belts are more than one side can take, so the rest goes to the other.
        n = flow(1000, iron, iron);
        assertTrue(n[1][0] > 700 && n[0][0] > 600, n[1][0] + " and " + n[0][0]);
        // The same on both sides is the same as none.
        s[0].setFirst(Belt.FIRST_OUT);
        flow(300, iron, 0);
        n = flow(1000, iron, 0);
        assertTrue(Math.abs(n[0][0] - n[1][0]) <= 4, n[0][0] + " and " + n[1][0]);
    }

    @Test
    void inputPriorityEmptiesOneSideFirst() {
        Belt[] s = cross(true, false);
        for (int z = 0; z < 2; z++) {
            s[z].setFirst(Belt.FIRST_IN);
            s[1 - z].setFirst(0);
            flow(300, iron, copper);
            int[][] n = flow(1000, iron, copper);
            assertTrue(n[0][z] > 700, "only " + n[0][z]);
            assertTrue(n[0][1 - z] <= 4, n[0][1 - z] + " from the other side");
            // Without items on the preferred side, the other one is used.
            flow(300, z == 0 ? 0 : iron, z == 0 ? copper : 0);
            n = flow(1000, z == 0 ? 0 : iron, z == 0 ? copper : 0);
            assertTrue(n[0][1 - z] > 700, "only " + n[0][1 - z]);
        }
    }

    @Test
    void beltsClimbAndDescend() {
        f.place("belt", Pos.of(0, 64, 0), Dir.EAST);
        f.place("belt", Pos.of(1, 65, 0), Dir.EAST);
        f.place("belt", Pos.of(2, 64, 0), Dir.EAST);
        assertEquals(1, f.belts.lines().size());
    }

    @Test
    void loopKeepsMoving() {
        f.place("belt", p(0, 0), Dir.EAST);
        f.place("belt", p(1, 0), Dir.SOUTH);
        f.place("belt", p(1, 1), Dir.WEST);
        f.place("belt", p(0, 1), Dir.NORTH);
        for (int t = 0; t < 40; t++) {
            if (t % 5 == 0) f.belts.put(f.belts.at(p(0, 0)), 0, iron);
            f.tick();
        }
        int n = f.belts.itemCount();
        assertTrue(n > 3);
        int seen = 0;
        for (int t = 0; t < 1000; t++) {
            f.tick();
            checkSpacing();
            if (f.belts.tileItems(f.belts.at(p(1, 1)))[0].length > 0) seen++;
        }
        assertEquals(n, f.belts.itemCount());
        assertTrue(seen > 200);
    }

    /** Random building and removing must never lose, duplicate or overlap items. */
    @Test
    void randomEditsKeepEveryItem() {
        for (int seed = 0; seed < 60; seed++) {
            Random r = new Random(seed);
            Factory f = new Factory(TestCatalog.create());
            int[] out = {0};
            f.spill = (pos, item) -> out[0]++;
            int in = 0;
            for (int step = 0; step < 1500; step++) {
                long pos = Pos.of(r.nextInt(7), 64 + r.nextInt(2), r.nextInt(7));
                switch (r.nextInt(6)) {
                    case 0, 1 -> {
                        String kind = switch (r.nextInt(8)) {
                            case 0 -> "underground";
                            case 1 -> "splitter";
                            case 2 -> "fast_belt";
                            default -> "belt";
                        };
                        Dir dir = Dir.ALL[r.nextInt(4)];
                        if (f.at(pos) == null) f.place(kind, pos, dir, r.nextBoolean());
                    }
                    case 2 -> {
                        if (r.nextInt(3) == 0 && f.at(pos) != null) f.remove(f.at(pos), (i, n) -> out[0] += n);
                    }
                    case 3, 4 -> {
                        Belt b = f.belts.at(pos);
                        if (b != null && f.belts.put(b, r.nextInt(2), 1 + r.nextInt(3))) in++;
                    }
                    default -> {
                        Belt b = f.belts.at(pos);
                        if (b != null && r.nextInt(8) == 0) b.setFilter(r.nextInt(4));
                        if (b != null && r.nextInt(8) == 0) b.setFirst(r.nextInt(4));
                        if (b != null && r.nextInt(4) == 0 && f.belts.take(b, i -> true) != 0) out[0]++;
                    }
                }
                f.tick();
                assertEquals(in, f.belts.itemCount() + out[0], "seed " + seed + " step " + step);
                for (Line line : f.belts.lines()) {
                    for (Lane lane : line.lanes) {
                        for (int i = 0; i < lane.size(); i++) assertTrue(lane.gap(i) >= 0, "seed " + seed + " step " + step + lane);
                    }
                }
            }
        }
    }
}
