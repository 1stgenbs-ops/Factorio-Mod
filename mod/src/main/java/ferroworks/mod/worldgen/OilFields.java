package ferroworks.mod.worldgen;

import ferroworks.core.fluid.Pumpjack;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;

/** Where oil comes out of the ground: small groups of seeps, the first one a walk away from the start. */
public final class OilFields {
    /** One field per square of this size, unless the rules say something else. */
    private static final int REGION = 384;
    /** Fields keep this far from the start, except for the guaranteed one, which lies just outside of it. */
    private static final int NEAREST = 200, START_TRIES = 60, TRIES = 8;
    private static final int LEAST = 3, MOST = 8, RADIUS = 12;
    /** In the Tar Basin there are more fields, one per square of this size, and larger ones. */
    private static final int TARRY = 112, TARRY_LEAST = 9, TARRY_MOST = 14, TARRY_RADIUS = 22;
    /** Blocks around a seep whose ground is soaked. */
    static final int STAIN = 2;

    /** The seeps of one field. The first one stands for the whole field. */
    public record Field(List<BlockPos> seeps) {
        public BlockPos first() {
            return seeps.get(0);
        }
    }

    private final long seed;
    /** From {@link WorldRules}: the size of a square and a factor for the yield. */
    private final int region;
    private final double richness;
    private final BlockPos centre;
    private final Field start;
    private final BiPredicate<Integer, Integer> land, basin;
    /** Fields by square, filled by the threads that make the land. */
    private final Map<Long, Optional<Field>> fields = new ConcurrentHashMap<>(), tarry = new ConcurrentHashMap<>();
    private final int tarrySquare;

    /**
     * @param land whether there is land around a place
     * @param basin whether a place is in the Tar Basin
     */
    OilFields(long seed, BlockPos centre, GameRules rules, BiPredicate<Integer, Integer> land, BiPredicate<Integer, Integer> basin) {
        this.seed = seed;
        this.centre = centre;
        this.land = land;
        this.basin = basin;
        tarrySquare = Math.max(2 * TARRY_RADIUS + 8, (int) Math.round(TARRY / Math.sqrt(WorldRules.factor(rules, WorldRules.OIL_FREQUENCY))));
        region = (int) Math.round(REGION / Math.sqrt(WorldRules.factor(rules, WorldRules.OIL_FREQUENCY)));
        richness = WorldRules.factor(rules, WorldRules.OIL_RICHNESS);
        double angle = (DepositMap.hash(seed, 0, 0, 98) & 0xFFFF) / 65536.0 * Math.PI * 2;
        int x = 0, z = 0;
        for (int i = 0; i < START_TRIES; i++) {
            double a = angle + i * 0.7, d = NEAREST + 20 + i * 4;
            x = centre.getX() + (int) (Math.cos(a) * d);
            z = centre.getZ() + (int) (Math.sin(a) * d);
            if (land.test(x, z)) break;
        }
        start = field(x, z, LEAST, MOST, RADIUS);
    }

    private Field field(int x, int z, int least, int most, int radius) {
        long h = DepositMap.hash(seed, x, z, 97);
        int n = least + (int) Math.floorMod(h, most - least + 1L);
        List<BlockPos> seeps = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            long s = DepositMap.hash(seed, x + i, z, 96);
            // Evenly around the middle, so that no two are too close for their machines.
            double a = (i + (s & 0xFF) / 512.0) * Math.PI * 2 / n, d = radius * 5 / 12.0 + (s >>> 8 & 0xFF) / 256.0 * (radius * 7 / 12.0);
            seeps.add(new BlockPos(x + (int) (Math.cos(a) * d), 0, z + (int) (Math.sin(a) * d)));
        }
        return new Field(seeps);
    }

    /** The field of one square, or null when that has no land or is too close to the start. */
    private Field region(int rx, int rz) {
        return fields.computeIfAbsent(ChunkPos.asLong(rx, rz), k -> {
            int room = region - 2 * RADIUS;
            for (int i = 0; i < TRIES; i++) {
                long h = DepositMap.hash(seed, rx, rz, 110 + i);
                int x = rx * region + RADIUS + (int) ((h & 0xFFFFFF) % room), z = rz * region + RADIUS + (int) ((h >>> 24 & 0xFFFFFF) % room);
                if (Math.hypot(x - centre.getX(), z - centre.getZ()) < NEAREST) return Optional.empty();
                if (land.test(x, z)) return Optional.of(field(x, z, LEAST, MOST, RADIUS));
            }
            return Optional.empty();
        }).orElse(null);
    }

    /** The field of the Tar Basin in one of its squares, or null. */
    private Field tarry(int rx, int rz) {
        return tarry.computeIfAbsent(ChunkPos.asLong(rx, rz), k -> {
            long h = DepositMap.hash(seed, rx, rz, 120);
            int room = tarrySquare - 2 * TARRY_RADIUS;
            int x = rx * tarrySquare + TARRY_RADIUS + (int) ((h & 0xFFFFFF) % room), z = rz * tarrySquare + TARRY_RADIUS + (int) ((h >>> 24 & 0xFFFFFF) % room);
            boolean here = Math.hypot(x - centre.getX(), z - centre.getZ()) >= NEAREST && basin.test(x, z);
            return here ? Optional.of(field(x, z, TARRY_LEAST, TARRY_MOST, TARRY_RADIUS)) : Optional.empty();
        }).orElse(null);
    }

    /** The fields within so many squares, those of the Tar Basin as far as its own smaller squares reach. */
    private List<Field> around(int x, int z, int squares) {
        List<Field> found = new ArrayList<>(List.of(start));
        int rx = Math.floorDiv(x, region), rz = Math.floorDiv(z, region);
        for (int i = -squares; i <= squares; i++) {
            for (int j = -squares; j <= squares; j++) {
                Field f = region(rx + i, rz + j);
                if (f != null) found.add(f);
                Field t = tarry(Math.floorDiv(x, tarrySquare) + i, Math.floorDiv(z, tarrySquare) + j);
                if (t != null) found.add(t);
            }
        }
        return found;
    }

    /** All seeps that may reach into a chunk. */
    List<BlockPos> near(int chunkX, int chunkZ) {
        int x = chunkX * 16 + 8, z = chunkZ * 16 + 8, reach = 8 + STAIN + 1;
        return around(x, z, 1).stream().flatMap(f -> f.seeps.stream())
                .filter(s -> Math.abs(s.getX() - x) <= reach && Math.abs(s.getZ() - z) <= reach).toList();
    }

    /** The closest field, without those in land that is older than this feature and has no seeps. */
    public BlockPos nearest(ServerLevel level, BlockPos from) {
        BlockPos best = null;
        for (Field f : around(from.getX(), from.getZ(), 2)) {
            BlockPos p = f.first();
            if (best != null && flat(p, from) >= flat(best, from) || missing(level, p)) continue;
            best = p;
        }
        return best;
    }

    public static double flat(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    private static boolean missing(ServerLevel level, BlockPos p) {
        if (!level.hasChunkAt(p)) return false;
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ());
        for (int y = top; y > level.getMinBuildHeight(); y--) {
            if (level.getBlockState(new BlockPos(p.getX(), y, p.getZ())).is(Content.OIL_SEEP)) return false;
        }
        return true;
    }

    /** Yield of a seep in the unit of {@link Pumpjack#PER_PERCENT}. Grows with the distance from the start. */
    public int yield(BlockPos p) {
        double luck = 0.7 + (DepositMap.hash(seed, p.getX(), p.getZ(), 94) & 0xFF) / 255.0 * 0.6;
        double percent = 100 * richness * luck * Math.min(10, 1 + flat(p, centre) / 1000);
        return (int) (percent * Pumpjack.PER_PERCENT);
    }
}
