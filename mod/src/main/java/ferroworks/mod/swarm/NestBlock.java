package ferroworks.mod.swarm;

import ferroworks.mod.FactoryLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The heart of a nest. What it does is in {@link SwarmLevel}. */
public final class NestBlock extends Block {
    public NestBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).swarm.nestPlaced(pos);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).swarm.nestGone(pos);
        super.onRemove(s, level, pos, now, moved);
    }
}
