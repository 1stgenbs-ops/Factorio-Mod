package ferroworks.mod.worldgen;

import ferroworks.mod.Content;
import ferroworks.mod.block.DepositBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where ore deposits lie and how rich they are. Everything follows from the world seed and the position, so
 * chunks can be generated in any order and the amount in a cell never has to be stored before it is mined.
 */
public final class DepositMap {
    private static final Map<ServerLevel, DepositMap> ALL = Collections.synchronizedMap(new WeakHashMap<>());

    private final long seed;
    /** Where the game starts looking for a spawn point. Known from the seed before any chunk exists. */
    private final BlockPos centre;
    /** The guaranteed patches around the centre, one of each kind. */
    private final List<Patch> starts = new ArrayList<>();
    public final OilFields oil;
    private final BiomeSource biomes;
    private final Climate.Sampler climate;
    /** Patches by their square and kind, where that depends on the biome, which takes longer to find out. */
    private final Map<Long, Patch> uranium = new ConcurrentHashMap<>();
    private final List<Map<Long, Patch>> metals = List.of(new ConcurrentHashMap<>(), new ConcurrentHashMap<>());

    /** From {@link WorldRules}: the size of a square, and factors for the radius of patches and what is in them. */
    private final int region;
    private final double size, richness;

    private DepositMap(ServerLevel level) {
        seed = level.getSeed();
        GameRules rules = level.getGameRules();
        region = (int) Math.round(REGION / Math.sqrt(WorldRules.factor(rules, WorldRules.ORE_FREQUENCY)));
        size = Math.sqrt(WorldRules.factor(rules, WorldRules.ORE_SIZE));
        richness = WorldRules.factor(rules, WorldRules.ORE_RICHNESS);
        climate = level.getChunkSource().randomState().sampler();
        centre = climate.findSpawnPosition();
        biomes = level.getChunkSource().getGenerator().getBiomeSource();
        for (int kind = 0; kind < STARTS; kind++) starts.add(start(kind, biomes, climate));
        oil = new OilFields(seed, centre, rules, (x, z) -> onLand(new Patch(x, z, 13, 0), biomes, climate)
                && starts.stream().noneMatch(o -> overlap(o, new Patch(x, z, 13, 0))), (x, z) -> in(WildLand.TAR_BASIN, x, z));
    }

    /** The map of a dimension. Chunks are generated on several threads, and all of them get the same one. */
    public static DepositMap of(ServerLevel level) {
        return ALL.computeIfAbsent(level, DepositMap::new);
    }

    /** After a change of the rules. */
    static void forget() {
        ALL.clear();
    }

    public BlockPos centre() {
        return centre;
    }

    /** One patch of each resource per square of this size, unless the rules say something else. */
    private static final int REGION = 256;
    /** One for each of {@link Content#DEPOSITS}, in the same order. All but the last lie around the start, too. */
    private static final int KINDS = 6, STARTS = 5, TIN = 4, URANIUM = 5;
    /** Uranium lies in larger squares, this far from the start, and in the Ashen Craters when there are some in its square. */
    private static final int RARE = 2, FAR = 600, URANIUM_TRIES = 12;
    /** Squares in each direction in which uranium is searched. */
    private static final int SEARCH = 12;
    private static final int MIN_RADIUS = 9, MAX_RADIUS = 22;
    /** Patches of iron and copper in the Rust Flats cover twice the ground. */
    private static final double RUSTY = Math.sqrt(2);
    /** Patches in the starting area lie this far from the centre, or a little further when there is water. */
    private static final int START_DISTANCE = 72, START_TRIES = 40;

    private record Patch(int x, int z, int radius, int kind) {}

    public static long hash(long seed, int a, int b, int c) {
        long h = seed ^ a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return h ^ h >>> 31;
    }

    private int square(int kind) {
        return kind == URANIUM ? region * RARE : region;
    }

    /** The patch in a square, or null when there is none of this kind. */
    private Patch patch(int rx, int rz, int kind) {
        if (kind == URANIUM) {
            Patch p = uranium.computeIfAbsent((long) rx << 32 | rz & 0xFFFFFFFFL, k -> uranium(rx, rz));
            return p.radius == 0 ? null : p;
        }
        if (kind < metals.size()) return metals.get(kind).computeIfAbsent((long) rx << 32 | rz & 0xFFFFFFFFL, k -> common(rx, rz, kind));
        return common(rx, rz, kind);
    }

    private Patch common(int rx, int rz, int kind) {
        long h = hash(seed, rx, rz, kind);
        int radius = MIN_RADIUS + (int) (h >>> 48) % (MAX_RADIUS - MIN_RADIUS + 1);
        if (kind == TIN) radius = Math.max(MIN_RADIUS, radius * 2 / 3);
        int x = rx * region + (int) ((h & 0xFFFFFF) % region), z = rz * region + (int) ((h >>> 24 & 0xFFFFFF) % region);
        if (kind < metals.size() && in(WildLand.RUST_FLATS, x, z)) radius = (int) Math.round(radius * RUSTY);
        return new Patch(x, z, sized(radius), kind);
    }

    /** Has the radius 0 when the square is too close to the start or all water. */
    private Patch uranium(int rx, int rz) {
        Patch best = new Patch(0, 0, 0, URANIUM);
        int square = square(URANIUM);
        for (int i = 0; i < URANIUM_TRIES; i++) {
            long h = hash(seed, rx, rz, URANIUM + 100 * i);
            int x = rx * square + (int) ((h & 0xFFFFFF) % square), z = rz * square + (int) ((h >>> 24 & 0xFFFFFF) % square);
            if (Math.hypot(x - centre.getX(), z - centre.getZ()) < FAR) continue;
            Patch p = new Patch(x, z, sized(MIN_RADIUS + (int) (h >>> 48) % 6), URANIUM);
            boolean ashen = in(WildLand.ASHEN_CRATERS, x, z);
            if (!ashen && best.radius > 0 || !onLand(p, biomes, climate)) continue;
            best = p;
            if (ashen) break;
        }
        return best;
    }

    private boolean in(ResourceKey<Biome> biome, int x, int z) {
        return biomes.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(64), QuartPos.fromBlock(z), climate).is(biome);
    }

    /** The middle of the patch of uranium that is nearest to a place, or null. */
    public BlockPos uranium(BlockPos from) {
        int square = square(URANIUM), rx = Math.floorDiv(from.getX(), square), rz = Math.floorDiv(from.getZ(), square);
        BlockPos best = null;
        // A patch that is one ring further out can be nearer.
        for (int ring = 0, last = SEARCH; ring <= last; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                    Patch p = patch(rx + i, rz + j, URANIUM);
                    if (p == null) continue;
                    BlockPos at = new BlockPos(p.x, from.getY(), p.z);
                    if (best == null || at.distSqr(from) < best.distSqr(from)) best = at;
                    last = Math.min(last, ring + 1);
                }
            }
        }
        return best;
    }

    private int sized(int radius) {
        return Math.max(3, (int) Math.round(radius * size));
    }

    /** The guaranteed patch of one kind: evenly spread around the centre, on land and apart from the others. */
    private Patch start(int kind, BiomeSource biomes, Climate.Sampler climate) {
        double angle = (hash(seed, 0, 0, 99) & 0xFFFF) / 65536.0 * Math.PI * 2 + kind * Math.PI * 2 / KINDS;
        int radius = sized(kind == TIN ? 9 : 13);
        Patch first = null;
        for (int i = 0; i < START_TRIES; i++) {
            // To the left and right in turn, and slowly outwards.
            double a = angle + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 0.35, d = START_DISTANCE + i * 4;
            Patch p = new Patch(centre.getX() + (int) (Math.cos(a) * d), centre.getZ() + (int) (Math.sin(a) * d), radius, kind);
            if (first == null) first = p;
            if (onLand(p, biomes, climate) && starts.stream().noneMatch(o -> overlap(o, p))) return p;
        }
        return first;
    }

    private static boolean overlap(Patch a, Patch b) {
        return Math.hypot(a.x - b.x, a.z - b.z) < a.radius + b.radius + 8;
    }

    private static boolean onLand(Patch p, BiomeSource biomes, Climate.Sampler climate) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Holder<Biome> b = biomes.getNoiseBiome(QuartPos.fromBlock(p.x + dx * p.radius), QuartPos.fromBlock(64), QuartPos.fromBlock(p.z + dz * p.radius), climate);
                if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER)) return false;
            }
        }
        return true;
    }

    /** From 0 at the ragged edge to 1 in the middle, or negative outside. */
    private double depth(Patch p, int x, int z) {
        if (p == null) return -1;
        double dx = x - p.x, dz = z - p.z, d2 = dx * dx + dz * dz;
        // Very small and very large patches have an edge to match.
        double ragged = p.radius < MIN_RADIUS ? (double) p.radius / MIN_RADIUS : p.radius > MAX_RADIUS ? (double) p.radius / MAX_RADIUS : 1;
        double reach = p.radius + 4 * ragged;
        if (d2 > reach * reach) return -1;
        double angle = Math.atan2(dz, dx);
        long h = hash(seed, p.x, p.z, p.kind + 10);
        double edge = p.radius
                + ragged * 2.2 * Math.sin(angle * 3 + (h & 0xFF) / 40.0)
                + ragged * 1.4 * Math.sin(angle * 5 + (h >>> 8 & 0xFF) / 40.0);
        return 1 - Math.sqrt(d2) / edge;
    }

    private record Hit(int kind, double depth) {}

    private Hit find(int x, int z) {
        Hit best = null;
        for (int kind = 0; kind < KINDS; kind++) {
            int rx = Math.floorDiv(x, square(kind)), rz = Math.floorDiv(z, square(kind));
            double d = kind < STARTS ? depth(starts.get(kind), x, z) : -1;
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) d = Math.max(d, depth(patch(rx + i, rz + j, kind), x, z));
            }
            if (d >= 0 && (best == null || d > best.depth)) best = new Hit(kind, d);
        }
        return best;
    }

    /** True when some patch may reach into this chunk. Cheap, because most chunks have none. */
    boolean near(int chunkX, int chunkZ) {
        int x = chunkX * 16 + 8, z = chunkZ * 16 + 8, reach = (int) (Math.max(1, size) * (MAX_RADIUS * RUSTY + 4)) + 13;
        for (int kind = 0; kind < KINDS; kind++) {
            int rx = Math.floorDiv(x, square(kind)), rz = Math.floorDiv(z, square(kind));
            if (kind < STARTS && close(starts.get(kind), x, z, reach)) return true;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) if (close(patch(rx + i, rz + j, kind), x, z, reach)) return true;
        }
        return false;
    }

    private static boolean close(Patch p, int x, int z, int reach) {
        return p != null && Math.abs(p.x - x) <= reach && Math.abs(p.z - z) <= reach;
    }

    /** The deposit block for a column, or null. */
    public DepositBlock block(int x, int z) {
        Hit h = find(x, z);
        return h == null ? null : List.copyOf(Content.DEPOSITS.keySet()).stream().map(DeferredBlock::get).toList().get(h.kind);
    }

    /** Items in one deposit block. Grows towards the middle of a patch and with the distance from the centre. */
    public int amount(BlockPos p) {
        Hit h = find(p.getX(), p.getZ());
        // A deposit from before a change of the rules counts as average.
        double depth = h == null ? 0.3 : h.depth;
        double distance = Math.hypot(p.getX() - centre.getX(), p.getZ() - centre.getZ());
        double here = h != null && h.kind == URANIUM && in(WildLand.ASHEN_CRATERS, p.getX(), p.getZ()) ? 2 : 1;
        return Math.max(1, (int) (100 * here * richness * (1 + 3 * depth) * Math.min(20, 1 + distance / 500)));
    }
}
