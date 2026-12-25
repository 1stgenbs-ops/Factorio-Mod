package ferroworks.mod.worldgen;

import com.mojang.serialization.Codec;
import ferroworks.mod.Content;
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

import java.util.List;

/** Puts the deposits of {@link DepositMap} into the ground, one chunk at a time. */
public class DepositFeature extends Feature<NoneFeatureConfiguration> {
    private static final int DEPTH = 3;

    public DepositFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        WorldGenLevel level = c.level();
        DepositMap map = DepositMap.of(level.getLevel());
        int cx = c.origin().getX() >> 4, cz = c.origin().getZ() >> 4;
        List<BlockPos> seeps = map.oil.near(cx, cz);
        boolean ore = map.near(cx, cz), any = false;
        if (!ore && seeps.isEmpty()) return false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 256; i++) {
            int x = cx * 16 + (i & 15), z = cz * 16 + (i >> 4);
            Block deposit = ore ? map.block(x, z) : null, oil = oil(seeps, x, z);
            if (deposit == null && oil == null) continue;
            int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
            for (int d = 0; d < DEPTH; d++) {
                pos.set(x, top - d, z);
                Block b = d == 0 && oil != null ? oil : deposit;
                if (b == null || !replaceable(level.getBlockState(pos)) && b != Content.OIL_SEEP.get()) continue;
                level.setBlock(pos, b.defaultBlockState(), Block.UPDATE_CLIENTS);
                any = true;
            }
        }
        return any;
    }

    /** A seep, the soaked ground around it, or null. */
    private static Block oil(List<BlockPos> seeps, int x, int z) {
        Block found = null;
        for (BlockPos s : seeps) {
            int dx = Math.abs(s.getX() - x), dz = Math.abs(s.getZ() - z);
            if (dx + dz == 0) return Content.OIL_SEEP.get();
            if (dx <= OilFields.STAIN && dz <= OilFields.STAIN && dx + dz < 2 * OilFields.STAIN) found = Content.OILY_GROUND.get();
        }
        return found;
    }

    private static boolean replaceable(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(BlockTags.BADLANDS_TERRACOTTA)
                || s.is(Content.ASH.get()) || s.is(Content.ASH_ROCK.get()) || s.is(Content.RUST_ROCK.get()) || s.is(Content.TAR.get()) || s.is(Content.OILY_GROUND.get())
                || s.is(Tags.Blocks.GRAVELS) || s.is(Tags.Blocks.SANDSTONE_BLOCKS);
    }
}
