package ferroworks.mod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Whoever walks on it sinks in up to the ankles and is slow. Speed and jumps are in its properties. */
public class TarBlock extends Block {
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 15, 16), FLOOR = box(0, 0, 0, 16, 11, 16);

    public TarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FLOOR;
    }

    /** Animals and enemies walk around it when they can. */
    @Override
    protected boolean isPathfindable(BlockState s, PathComputationType type) {
        return false;
    }
}
