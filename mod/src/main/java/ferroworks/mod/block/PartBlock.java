package ferroworks.mod.block;

import ferroworks.mod.FactoryLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An invisible piece of a machine that covers more than one block. */
public class PartBlock extends Block {
    /** Half a block high, for flat machines. */
    public static final BooleanProperty LOW = BooleanProperty.create("low");
    /** As thin as a pole. */
    public static final BooleanProperty THIN = BooleanProperty.create("thin");

    private static final VoxelShape LOW_SHAPE = box(0, 0, 0, 16, 8, 16), THIN_SHAPE = box(6, 0, 6, 10, 16, 10);

    public PartBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LOW, false).setValue(THIN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(LOW, THIN);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        return s.getValue(LOW) ? LOW_SHAPE : s.getValue(THIN) ? THIN_SHAPE : Shapes.block();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState s, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState s, BlockGetter level, BlockPos pos) {
        return 1;
    }

    /** Breaking any part by hand breaks the whole machine. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
        if (level instanceof ServerLevel server) FactoryLevel.get(server).breakWhole(pos, !player.isCreative(), player);
        return super.playerWillDestroy(level, pos, s, player);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moved) {
        // Something other than a player took this piece away, such as an explosion.
        if (!now.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).breakWhole(pos, true, null);
        super.onRemove(s, level, pos, now, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return level instanceof ServerLevel server ? FactoryLevel.get(server).use(player, pos) : InteractionResult.SUCCESS;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState s, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return FactoryLevel.machineItemAt(level, pos);
    }
}
