package ferroworks.core.swarm;

import ferroworks.core.Pos;

/** Squares of 32 by 32 blocks, in which pollution and enemy groups are counted. The key is a packed position. */
public final class Cell {
    public static final int SHIFT = 5, SIZE = 1 << SHIFT;

    private Cell() {}

    public static long of(int cx, int cz) {
        return Pos.of(cx, 0, cz);
    }

    public static long at(int x, int z) {
        return of(x >> SHIFT, z >> SHIFT);
    }

    public static long at(long pos) {
        return at(Pos.x(pos), Pos.z(pos));
    }

    public static int x(long cell) {
        return Pos.x(cell);
    }

    public static int z(long cell) {
        return Pos.z(cell);
    }

    /** Block coordinate of the middle. */
    public static int middle(int c) {
        return (c << SHIFT) + SIZE / 2;
    }

    public static double distance(long a, long b) {
        return Math.hypot(x(a) - x(b), z(a) - z(b));
    }
}
