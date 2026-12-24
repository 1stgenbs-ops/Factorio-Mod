package ferroworks.mod.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.common.Tags;

/** Puts the deposits of {@link DepositMap} into the ground, one chunk at a time. */
public class DepositFeature extends Feature<NoneFeatureConfiguration> {
    private static final int DEPTH = 3;

    public DepositFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        WorldGenLevel level = c.level();
        long seed = level.getSeed();
        int cx = c.origin().getX() >> 4, cz = c.origin().getZ() >> 4;
        if (!DepositMap.near(seed, cx, cz)) return false;
        boolean any = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 256; i++) {
            int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
            Block deposit = DepositMap.block(seed, x, z);
            if (deposit == null) continue;
            int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
            for (int d = 0; d < DEPTH; d++) {
                pos.set(x, top - d, z);
                BlockState s = level.getBlockState(pos);
                if (!s.is(BlockTags.DIRT) && !s.is(BlockTags.BASE_STONE_OVERWORLD) && !s.is(BlockTags.SAND)
                        && !s.is(BlockTags.BADLANDS_TERRACOTTA) && !s.is(Tags.Blocks.GRAVELS)
                        && !s.is(Tags.Blocks.SANDSTONE_BLOCKS)) continue;
                level.setBlock(pos, deposit.defaultBlockState(), Block.UPDATE_CLIENTS);
                any = true;
            }
        }
        return any;
    }
}
