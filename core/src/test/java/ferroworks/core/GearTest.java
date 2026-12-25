package ferroworks.core;

import ferroworks.core.gear.Gear;
import ferroworks.core.gear.Train;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GearTest {
    private final Factory f = new Factory(TestCatalog.create());

    private Gear gear(int teeth, int x, int y, int z, Dir dir) {
        return (Gear) f.place("gear_" + teeth, Pos.of(x, y, z), dir);
    }

    private Train only() {
        List<Train> all = f.trains();
        assertEquals(1, all.size());
        return all.get(0);
    }

    /** How far the nearest tooth of a wheel is from this direction, in teeth from -0.5 to 0.5. */
    private static double tooth(Gear g, double direction) {
        double t = (direction - g.angle(g.train().angle)) * g.teeth() / (2 * Math.PI);
        return t - Math.round(t);
    }

    @Test
    void wheelsThatMeetTurnAgainstEachOther() {
        Gear a = gear(8, 0, 0, 0, Dir.SOUTH), b = gear(24, 2, 0, 0, Dir.NORTH), c = gear(40, 2, 4, 0, Dir.SOUTH);
        Train t = only();
        assertFalse(t.stuck());
        assertEquals(-1.0 / 3, b.ratio() / a.ratio(), 1e-9);
        assertEquals(1.0 / 5, c.ratio() / a.ratio(), 1e-9);
    }

    @Test
    void teethMeetGapsAllTheTime() {
        for (Dir axis : new Dir[]{Dir.EAST, Dir.UP, Dir.SOUTH}) {
            Factory f = new Factory(TestCatalog.create());
            // Three to the one side and four to the other is five in between.
            int[] at = switch (axis) {
                case EAST -> new int[]{0, 3, 4};
                case UP -> new int[]{4, 0, 3};
                default -> new int[]{3, 4, 0};
            };
            Gear a = (Gear) f.place("gear_40", Pos.of(0, 0, 0), axis), b = (Gear) f.place("gear_40", Pos.of(at[0], at[1], at[2]), axis);
            assertEquals(1, f.trains().size());
            double to = Math.atan2(4, 3);
            for (int i = 0; i < 100; i++) {
                a.train().tick(0.1);
                assertEquals(0.5, Math.abs(tooth(a, to) + tooth(b, to + Math.PI)), 1e-6);
            }
        }
    }

    @Test
    void axlesCarryTheTurningOn() {
        Gear a = gear(24, 0, 0, 0, Dir.UP), b = gear(0, 0, 1, 0, Dir.UP), c = gear(8, 0, 2, 0, Dir.DOWN);
        assertEquals(3, only().gears().size());
        assertEquals(a.ratio(), c.ratio());
        // An axle in another direction does not touch it.
        gear(0, 0, 3, 0, Dir.EAST);
        assertEquals(2, f.trains().size());
        assertNotSame(b.train(), ((Gear) f.at(Pos.of(0, 3, 0))).train());
    }

    @Test
    void wheelsAtOtherDistancesDoNotTouch() {
        gear(24, 0, 0, 0, Dir.SOUTH);
        gear(24, 4, 0, 0, Dir.SOUTH);
        gear(24, 0, 3, 1, Dir.SOUTH);
        gear(24, 0, -3, 0, Dir.EAST);
        assertEquals(4, f.trains().size());
    }

    @Test
    void aSquareOfWheelsTurns() {
        for (int[] at : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 1}}) gear(8, at[0], at[1], 0, Dir.SOUTH);
        assertFalse(only().stuck());
    }

    @Test
    void wheelsThatWouldTurnTwoWaysAreStuck() {
        gear(8, 0, 0, 0, Dir.SOUTH);
        gear(0, 0, 0, 1, Dir.SOUTH);
        gear(24, 0, 0, 2, Dir.SOUTH);
        gear(24, 2, 0, 0, Dir.SOUTH);
        Gear axle = gear(0, 2, 0, 1, Dir.SOUTH);
        assertFalse(only().stuck());
        // Three times as slow on the one side, three times as fast on the other.
        gear(8, 2, 0, 2, Dir.SOUTH);
        assertTrue(only().stuck());
        only().tick(0.1);
        assertEquals(0, only().angle);
        f.remove(axle, (item, n) -> {});
        assertFalse(only().stuck());
    }

    @Test
    void wheelsGoOnFromWhereTheyAre() {
        Gear a = gear(8, 0, 0, 0, Dir.SOUTH), b = gear(24, 2, 0, 0, Dir.SOUTH);
        for (int i = 0; i < 37; i++) only().tick(0.1);
        double was = b.angle(b.train().angle), speed = b.train().speed * b.ratio();
        f.remove(a, (item, n) -> {});
        assertEquals(was, b.angle(only().angle), 1e-9);
        assertEquals(speed, b.train().speed * b.ratio(), 1e-9);
        for (int i = 0; i < 300; i++) only().tick(0);
        assertEquals(0, only().speed);
    }
}
