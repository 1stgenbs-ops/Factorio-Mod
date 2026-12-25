package ferroworks.mod.worldgen;

import ferroworks.mod.Content;
import ferroworks.mod.ServerOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Holder;

/**
 * Where the deposits of the Nether and of the outer End islands lie and how rich they are. Like {@link DepositMap},
 * everything follows from the world seed and the position, so chunks can be generated in any order.
 */
public final class Outposts {
    /** Kinds of outpost deposit, in the order in which overlapping patches win: the rarest first. */
    public static final int QUARTZ = 0, BRIMSTONE = 1, ANCIENT_DEBRIS = 2, VOID_CRYSTAL = 3;

    /** One patch of quartz or brimstone per square of this size. */
    private static final int NETHER_REGION = 160;
    /** Ancient debris veins lie in larger squares, one vein in about 384 by 384 blocks by default. */
    private static final int DEBRIS_REGION = 384;
    /** One patch of void crystal per square of this size. */
    private static final int END_REGION = 224;
    private static final int MIN_RADIUS = 6, MAX_RADIUS = 12;
    /** Void crystal deposits lie only further than this from the middle of the End, on the outer islands. */
    public static final int OUTER_END = 500;

    private Outposts() {}

    private record Patch(int x, int z, int radius, int kind) {}

    /** True on the outer End islands, more than {@link #OUTER_END} blocks from (0, 0). */
    public static boolean outerEnd(int x, int z) {
        return (double) x * x + (double) z * z > (double) OUTER_END * OUTER_END;
    }

    private static int square(int kind) {
        if (kind == ANCIENT_DEBRIS) {
            double frequency = ServerOptions.factor(ServerOptions.ANCIENT_DEBRIS_FREQUENCY);
            return frequency <= 0 ? 0 : Math.max(64, (int) Math.round(DEBRIS_REGION / Math.sqrt(frequency)));
        }
        return kind == VOID_CRYSTAL ? END_REGION : NETHER_REGION;
    }

    private static Patch patch(long seed, int rx, int rz, int kind) {
        int square = square(kind);
        if (square == 0) return null;
        long h = DepositMap.hash(seed, rx, rz, 700 + kind);
        int radius = MIN_RADIUS + (int) (h >>> 48) % (MAX_RADIUS - MIN_RADIUS + 1);
        if (kind == ANCIENT_DEBRIS) radius = Math.max(4, radius * 2 / 3);
        if (kind == VOID_CRYSTAL) radius = Math.max(5, radius * 3 / 4);
        int x = rx * square + (int) ((h & 0xFFFFFF) % square), z = rz * square + (int) ((h >>> 24 & 0xFFFFFF) % square);
        if (kind == VOID_CRYSTAL && !outerEnd(x, z)) return null;
        return new Patch(x, z, radius, kind);
    }

    /** From 0 at the ragged edge to 1 in the middle, or negative outside. */
    private static double depth(long seed, Patch p, int x, int z) {
        if (p == null) return -1;
        double dx = x - p.x, dz = z - p.z, d2 = dx * dx + dz * dz;
        if (d2 > (p.radius + 3.0) * (p.radius + 3.0)) return -1;
        double angle = Math.atan2(dz, dx);
        long h = DepositMap.hash(seed, p.x, p.z, p.kind + 730);
        double edge = p.radius + 1.6 * Math.sin(angle * 3 + (h & 0xFF) / 40.0) + Math.sin(angle * 5 + (h >>> 8 & 0xFF) / 40.0);
        return 1 - Math.sqrt(d2) / edge;
    }

    private record Hit(int kind, double depth) {}

    private static Hit find(long seed, int x, int z, int first, int last) {
        Hit best = null;
        for (int kind = first; kind <= last; kind++) {
            int square = square(kind);
            if (square == 0) continue;
            int rx = Math.floorDiv(x, square), rz = Math.floorDiv(z, square);
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    double d = depth(seed, patch(seed, rx + i, rz + j, kind), x, z);
                    // Kinds are looked at from the commonest to the rarest, and the rarest wins where patches overlap.
                    if (d >= 0) best = new Hit(kind, d);
                }
            }
        }
        return best;
    }

    /** The kind of outpost deposit for a column of this dimension, or -1. */
    public static int kind(ServerLevel level, int x, int z) {
        long seed = level.getSeed();
        Hit h;
        // By biome tag, so that modded Nether and End biomes, and modded dimensions with them, count too.
        BlockPos at = new BlockPos(x, 64, z);
        if (inDimension(level, at, false)) h = find(seed, x, z, QUARTZ, ANCIENT_DEBRIS);
        else if (inDimension(level, at, true) && outerEnd(x, z)) h = find(seed, x, z, VOID_CRYSTAL, VOID_CRYSTAL);
        else return -1;
        return h == null ? -1 : h.kind;
    }

    public static Block block(int kind) {
        return kind < QUARTZ || kind > VOID_CRYSTAL ? null : Content.OUTPOSTS.get(kind).get();
    }

    /** The kind of an outpost deposit block, or -1. */
    public static int kindOf(Block b) {
        for (int kind = QUARTZ; kind <= VOID_CRYSTAL; kind++) if (block(kind) == b) return kind;
        return -1;
    }

    /** Items in one block of an outpost deposit. */
    public static int amount(ServerLevel level, BlockPos p, Block b) {
        int kind = kindOf(b);
        long seed = level.getSeed();
        Hit h = kind == VOID_CRYSTAL ? find(seed, p.getX(), p.getZ(), VOID_CRYSTAL, VOID_CRYSTAL) : find(seed, p.getX(), p.getZ(), QUARTZ, ANCIENT_DEBRIS);
        // A deposit that was placed by hand, or left by a change of the settings, counts as average.
        double depth = h == null || h.kind != kind ? 0.3 : h.depth;
        double distance = Math.hypot(p.getX(), p.getZ());
        double base = switch (kind) {
            // Quartz is plentiful, brimstone a little less, ancient debris slow and balanced, void crystal rich but far away.
            case QUARTZ -> 120;
            case BRIMSTONE -> 100;
            case ANCIENT_DEBRIS -> 30 * ServerOptions.factor(ServerOptions.ANCIENT_DEBRIS_YIELD);
            default -> 150;
        };
        return Math.max(kind == ANCIENT_DEBRIS ? 0 : 1, (int) (base * (1 + 2 * depth) * Math.min(4, 1 + distance / 2000)));
    }

    /** What is left when an outpost deposit is used up. */
    public static BlockState spent(Block b) {
        return (kindOf(b) == VOID_CRYSTAL ? Blocks.END_STONE : Blocks.NETHERRACK).defaultBlockState();
    }

    /** True when the biome belongs to the dimension of the outpost, by tag, so that modded biomes count too. */
    public static boolean inDimension(LevelReader level, BlockPos pos, boolean end) {
        Holder<Biome> biome = level.getBiome(pos);
        return biome.is(end ? BiomeTags.IS_END : BiomeTags.IS_NETHER);
    }
}
