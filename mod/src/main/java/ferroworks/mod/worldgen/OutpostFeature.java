package ferroworks.mod.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Puts the deposits of {@link Outposts} into the floors of the Nether and onto the outer End islands, one chunk at a time.
 * In the Nether they lie in the lowest floor of each column that has open space above it and a ceiling over that, so never
 * on top of the bedrock roof and never in the lava sea. In the End they lie on solid end stone away from the edges of islands.
 */
public class OutpostFeature extends Feature<NoneFeatureConfiguration> {
    private static final int DEPTH = 3;
    /** How much open space a floor in the Nether needs above it. */
    private static final int HEADROOM = 2;
    /** The End is only searched this far around a column for solid ground, to stay away from the edges of islands. */
    private static final int EDGE = 2;

    public OutpostFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        WorldGenLevel level = c.level();
        ServerLevel server = level.getLevel();
        boolean end = Outposts.inDimension(level, c.origin(), true), nether = !end && Outposts.inDimension(level, c.origin(), false);
        if (!end && !nether) return false;
        int cx = c.origin().getX() >> 4, cz = c.origin().getZ() >> 4;
        boolean any = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 256; i++) {
            int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
            int kind = Outposts.kind(server, x, z);
            if (kind < 0) continue;
            Block deposit = Outposts.block(kind);
            if (deposit == null) continue;
            if (!Outposts.inDimension(level, pos.set(x, end ? 64 : 40, z), end)) continue;
            int top = end ? endFloor(level, x, z) : netherFloor(level, x, z);
            if (top == Integer.MIN_VALUE) continue;
            for (int d = 0; d < DEPTH; d++) {
                pos.set(x, top - d, z);
                if (!floor(level.getBlockState(pos), end)) break;
                level.setBlock(pos, deposit.defaultBlockState(), Block.UPDATE_CLIENTS);
                any = true;
            }
        }
        return any;
    }

    private static boolean floor(BlockState s, boolean end) {
        if (end) return s.is(Blocks.END_STONE);
        return s.is(BlockTags.BASE_STONE_NETHER) || s.is(BlockTags.NYLIUM) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL);
    }

    private static boolean open(BlockState s) {
        return s.isAir() || s.canBeReplaced();
    }

    /** The lowest floor in the Nether with open space and a ceiling above it, or {@link Integer#MIN_VALUE}. */
    static int netherFloor(WorldGenLevel level, int x, int z) {
        int min = level.getMinBuildHeight(), max = level.getMaxBuildHeight();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = min + 1; y < max - HEADROOM - 1; y++) {
            BlockState s = level.getBlockState(pos.set(x, y, z));
            if (!floor(s, false) || s.getFluidState().isSource()) continue;
            boolean space = true;
            for (int h = 1; h <= HEADROOM; h++) {
                BlockState above = level.getBlockState(pos.set(x, y + h, z));
                if (!above.isAir()) space = false;
            }
            if (!space) continue;
            // A ceiling somewhere above keeps deposits off the top of the bedrock roof.
            for (int yy = y + HEADROOM + 1; yy < max; yy++) {
                if (!open(level.getBlockState(pos.set(x, yy, z)))) return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** The surface of an outer End island, if it and its neighbours are solid end stone, or {@link Integer#MIN_VALUE}. */
    static int endFloor(WorldGenLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
        if (top <= level.getMinBuildHeight()) return Integer.MIN_VALUE;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        if (!level.getBlockState(pos.set(x, top, z)).is(Blocks.END_STONE)) return Integer.MIN_VALUE;
        if (!level.getBlockState(pos.set(x, top + 1, z)).isAir()) return Integer.MIN_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int step = 1; step <= EDGE; step++) {
                int nx = x + d.getStepX() * step, nz = z + d.getStepZ() * step;
                // Neighbours outside this chunk are not looked at, so deposits keep a margin only inside it.
                if (!level.hasChunk(nx >> 4, nz >> 4)) continue;
                int h = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, nx, nz) - 1;
                if (h < top - 3 || !level.getBlockState(pos.set(nx, h, nz)).is(Blocks.END_STONE)) return Integer.MIN_VALUE;
            }
        }
        return top;
    }
}
