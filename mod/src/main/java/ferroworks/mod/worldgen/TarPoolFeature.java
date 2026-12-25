package ferroworks.mod.worldgen;

import com.mojang.serialization.Codec;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** A flat pool of tar with a ragged shore. */
public class TarPoolFeature extends Feature<NoneFeatureConfiguration> {
    private static final int LEAST = 4, MOST = 10, DEPTH = 2, STEEPEST = 4;

    public TarPoolFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        WorldGenLevel level = c.level();
        RandomSource random = c.random();
        int radius = LEAST + random.nextInt(MOST - LEAST + 1), reach = radius + 2, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        BlockPos middle = c.origin();
        for (int x = -reach; x <= reach; x += 2) {
            for (int z = -reach; z <= reach; z += 2) {
                int h = top(level, middle.getX() + x, middle.getZ() + z);
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
        }
        // The lowest place on the shore holds the tar, so nothing stands above it.
        if (high - low > STEEPEST || low < level.getSeaLevel() - 1) return false;
        float a = random.nextFloat() * Mth.TWO_PI, b = random.nextFloat() * Mth.TWO_PI;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                float angle = (float) Mth.atan2(z, x), edge = radius * (0.82F + 0.14F * Mth.sin(angle * 3 + a) + 0.08F * Mth.sin(angle * 5 + b));
                float d = Mth.sqrt(x * x + z * z);
                if (d > edge + 1.5F) continue;
                int wx = middle.getX() + x, wz = middle.getZ() + z, h = top(level, wx, wz);
                if (d > edge) {
                    // The shore slopes down to the pool.
                    if (h > low) lower(level, pos, wx, wz, h, low + (h - low) / 2);
                    level.setBlock(pos.set(wx, Math.min(h, low + (h - low) / 2), wz), Content.OILY_GROUND.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                    continue;
                }
                lower(level, pos, wx, wz, h, low);
                int depth = d < edge - 2 ? DEPTH : 1;
                for (int i = 0; i < depth; i++) level.setBlock(pos.set(wx, low - i, wz), Content.TAR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(pos.set(wx, low - depth, wz), Content.OILY_GROUND.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        return true;
    }

    private static void lower(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int from, int to) {
        for (int y = from; y > to; y--) level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The height of the ground without trees and water. */
    private static int top(WorldGenLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
    }
}
