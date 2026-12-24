package ferroworks.mod.worldgen;

import ferroworks.mod.Content;
import ferroworks.mod.block.DepositBlock;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.List;

/**
 * Where ore deposits lie and how rich they are. Everything follows from the world seed and the position, so
 * chunks can be generated in any order and the amount in a cell never has to be stored before it is mined.
 */
public final class DepositMap {
    private DepositMap() {}

    /** One patch of each resource per square of this size. */
    private static final int REGION = 256;
    /** One for each of {@link Content#DEPOSITS}, in the same order. */
    private static final int KINDS = 5, TIN = 4;
    private static final int MIN_RADIUS = 9, MAX_RADIUS = 22;
    /** Patches in the starting area lie this far from the origin. */
    private static final int START_DISTANCE = 72;

    private record Patch(int x, int z, int radius, int kind) {}

    private static long hash(long seed, int a, int b, int c) {
        long h = seed ^ a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return h ^ h >>> 31;
    }

    private static Patch patch(long seed, int rx, int rz, int kind) {
        long h = hash(seed, rx, rz, kind);
        int radius = MIN_RADIUS + (int) (h >>> 48) % (MAX_RADIUS - MIN_RADIUS + 1);
        if (kind == TIN) radius = Math.max(MIN_RADIUS, radius * 2 / 3);
        int x = rx * REGION + (int) ((h & 0xFFFFFF) % REGION), z = rz * REGION + (int) ((h >>> 24 & 0xFFFFFF) % REGION);
        return new Patch(x, z, radius, kind);
    }

    /** The guaranteed patches around the origin, evenly spread. */
    private static Patch start(long seed, int kind) {
        double angle = (hash(seed, 0, 0, 99) & 0xFFFF) / 65536.0 * Math.PI * 2 + kind * Math.PI * 2 / KINDS;
        return new Patch((int) (Math.cos(angle) * START_DISTANCE), (int) (Math.sin(angle) * START_DISTANCE), kind == TIN ? 9 : 13, kind);
    }

    /** From 0 at the ragged edge to 1 in the middle, or negative outside. */
    private static double depth(long seed, Patch p, int x, int z) {
        double dx = x - p.x, dz = z - p.z, d2 = dx * dx + dz * dz;
        if (d2 > (p.radius + 4.0) * (p.radius + 4.0)) return -1;
        double angle = Math.atan2(dz, dx);
        long h = hash(seed, p.x, p.z, p.kind + 10);
        double edge = p.radius
                + 2.2 * Math.sin(angle * 3 + (h & 0xFF) / 40.0)
                + 1.4 * Math.sin(angle * 5 + (h >>> 8 & 0xFF) / 40.0);
        return 1 - Math.sqrt(d2) / edge;
    }

    private record Hit(int kind, double depth) {}

    private static Hit find(long seed, int x, int z) {
        Hit best = null;
        int rx = Math.floorDiv(x, REGION), rz = Math.floorDiv(z, REGION);
        for (int kind = 0; kind < KINDS; kind++) {
            double d = depth(seed, start(seed, kind), x, z);
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) d = Math.max(d, depth(seed, patch(seed, rx + i, rz + j, kind), x, z));
            }
            if (d >= 0 && (best == null || d > best.depth)) best = new Hit(kind, d);
        }
        return best;
    }

    /** True when some patch may reach into this chunk. Cheap, because most chunks have none. */
    static boolean near(long seed, int chunkX, int chunkZ) {
        int x = chunkX * 16 + 8, z = chunkZ * 16 + 8, reach = MAX_RADIUS + 4 + 12;
        int rx = Math.floorDiv(x, REGION), rz = Math.floorDiv(z, REGION);
        for (int kind = 0; kind < KINDS; kind++) {
            if (close(start(seed, kind), x, z, reach)) return true;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (close(patch(seed, rx + i, rz + j, kind), x, z, reach)) return true;
        }
        return false;
    }

    private static boolean close(Patch p, int x, int z, int reach) {
        return Math.abs(p.x - x) <= reach && Math.abs(p.z - z) <= reach;
    }

    /** The deposit block for a column, or null. */
    static DepositBlock block(long seed, int x, int z) {
        Hit h = find(seed, x, z);
        return h == null ? null : List.copyOf(Content.DEPOSITS.keySet()).stream().map(DeferredBlock::get).toList().get(h.kind);
    }

    /** Items in one deposit block. Grows towards the middle of a patch and with the distance from the origin. */
    public static int amount(long seed, BlockPos p) {
        Hit h = find(seed, p.getX(), p.getZ());
        double depth = h == null ? 0 : h.depth;
        double distance = Math.sqrt((double) p.getX() * p.getX() + (double) p.getZ() * p.getZ());
        double richness = 100 * (1 + 3 * depth) * Math.min(20, 1 + distance / 500);
        return Math.max(20, (int) richness);
    }
}
