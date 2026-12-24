package ferroworks.core;

/** Block positions packed in a long, with the same layout as Minecraft's BlockPos.asLong. */
public final class Pos {
    private Pos() {}

    public static long of(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    public static int x(long p) {
        return (int) (p >> 38);
    }

    public static int y(long p) {
        return (int) (p << 52 >> 52);
    }

    public static int z(long p) {
        return (int) (p << 26 >> 38);
    }

    public static long add(long p, int dx, int dy, int dz) {
        return of(x(p) + dx, y(p) + dy, z(p) + dz);
    }

    public static long step(long p, Dir d) {
        return add(p, d.dx, d.dy, d.dz);
    }

    public static long step(long p, Dir d, int n) {
        return add(p, d.dx * n, d.dy * n, d.dz * n);
    }

    public static String str(long p) {
        return x(p) + "," + y(p) + "," + z(p);
    }
}
