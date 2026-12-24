package ferroworks.mod.block;

import ferroworks.mod.FactoryLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A place where a pumpjack finds oil. Nobody can dig it up. */
public class OilSeepBlock extends Block {
    public OilSeepBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).factory.deposits.forget(pos.asLong());
        super.onRemove(s, level, pos, now, moved);
    }

    @Override
    public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) != 0 || !level.getBlockState(pos.above()).isAir()) return;
        level.addParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 1.05,
                pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.03, 0);
    }
}
