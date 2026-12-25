package ferroworks.mod.worldgen;

import com.mojang.serialization.Codec;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** A round bowl with a raised rim. Large ones are still hot in the middle. */
public class CraterFeature extends Feature<NoneFeatureConfiguration> {
    /** With the rim it stays within the chunks next to its own. */
    private static final int LEAST = 4, MOST = 12, RIM = 3, HOT = 9;

    public CraterFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        WorldGenLevel level = c.level();
        RandomSource random = c.random();
        // Small ones are far more common.
        int radius = LEAST + (int) ((MOST - LEAST + 1) * random.nextFloat() * random.nextFloat()), reach = radius + RIM;
        BlockPos middle = c.origin();
        DepositMap map = DepositMap.of(level.getLevel());
        int ground = top(level, middle.getX(), middle.getZ()), low = ground, high = ground;
        for (int x = -reach; x <= reach; x += 3) {
            for (int z = -reach; z <= reach; z += 3) {
                int h = top(level, middle.getX() + x, middle.getZ() + z);
                low = Math.min(low, h);
                high = Math.max(high, h);
                if (map.block(middle.getX() + x, middle.getZ() + z) != null) return false;
            }
        }
        // Not on steep slopes, and not in water.
        if (high - low > radius || low < level.getSeaLevel()) return false;
        float depth = radius * 0.45F + 1, rim = 1 + radius * 0.13F;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                float d = Mth.sqrt(x * x + z * z) + (random.nextFloat() - 0.5F) * 0.6F;
                int wx = middle.getX() + x, wz = middle.getZ() + z, h = top(level, wx, wz);
                if (d < radius) dig(level, pos, wx, wz, h, Math.round(Mth.lerp(d / radius, ground, h) - depth * (1 - d * d / (radius * radius))), radius >= HOT && d < 2.5F, random);
                else if (d < reach) raise(level, pos, wx, wz, h, Math.round(rim * (1 - (d - radius) / RIM)));
            }
        }
        return true;
    }

    /** The height of the ground without trees and water. */
    private static int top(WorldGenLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
    }

    private void dig(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int from, int to, boolean hot, RandomSource random) {
        if (to >= from) return;
        for (int y = from + 1; y > to; y--) {
            if (!level.getBlockState(pos.set(x, y, z)).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockState floor = hot && random.nextInt(3) > 0 ? Blocks.MAGMA_BLOCK.defaultBlockState()
                : (random.nextInt(4) == 0 ? Content.ASH : Content.ASH_ROCK).get().defaultBlockState();
        // A cave below stays open.
        if (!level.getBlockState(pos.set(x, to, z)).isAir()) level.setBlock(pos, floor, Block.UPDATE_CLIENTS);
    }

    private void raise(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int from, int by) {
        if (level.getBlockState(pos.set(x, from, z)).isAir()) return;
        for (int i = 1; i <= by; i++) level.setBlock(pos.set(x, from + i, z), Content.ASH_ROCK.get().defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
