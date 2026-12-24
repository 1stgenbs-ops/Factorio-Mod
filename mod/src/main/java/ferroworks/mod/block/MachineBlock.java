package ferroworks.mod.block;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Proto.Kind;
import ferroworks.core.node.Node;
import ferroworks.mod.FactoryLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;

/**
 * The block of any machine. It only shows a node of the {@link Factory} and holds nothing itself. For
 * machines of several blocks it stands in the front left corner and the rest is filled with {@link PartBlock}s.
 */
public class MachineBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Undergrounds: the end where items come up. */
    public static final BooleanProperty EXIT = BooleanProperty.create("exit");
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final EnumProperty<BeltShape> SHAPE = EnumProperty.create("shape", BeltShape.class);

    private static final VoxelShape BELT = box(0, 0, 0, 16, 3, 16), LOW = box(0, 0, 0, 16, 8, 16),
            INSERTER = box(2, 0, 2, 14, 5, 14), PIPE = box(4, 4, 4, 12, 12, 12), POLE = box(6, 0, 6, 10, 16, 10),
            CHEST = box(1, 0, 1, 15, 14, 15);

    /** How a belt looks. The names tell where the items come from, or which way it slopes. */
    public enum BeltShape implements StringRepresentable {
        STRAIGHT, LEFT, RIGHT, UP, DOWN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    // The block state definition is built inside the super constructor, before fields are set.
    private static final ThreadLocal<Proto> BUILDING = new ThreadLocal<>();

    public final Proto proto;

    public MachineBlock(Proto proto, Properties properties) {
        super(remember(proto, properties));
        this.proto = proto;
        BlockState s = stateDefinition.any().setValue(FACING, Direction.NORTH);
        if (s.hasProperty(EXIT)) s = s.setValue(EXIT, false);
        if (s.hasProperty(ACTIVE)) s = s.setValue(ACTIVE, false);
        if (s.hasProperty(SHAPE)) s = s.setValue(SHAPE, BeltShape.STRAIGHT);
        for (Direction d : Direction.values()) {
            BooleanProperty side = side(d);
            if (s.hasProperty(side)) s = s.setValue(side, false);
        }
        registerDefaultState(s);
        BUILDING.remove();
    }

    private static Properties remember(Proto p, Properties properties) {
        BUILDING.set(p);
        return properties;
    }

    public static BooleanProperty side(Direction d) {
        return PipeBlock.PROPERTY_BY_DIRECTION.get(d);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
        switch (BUILDING.get().kind()) {
            case BELT -> b.add(SHAPE);
            case UNDERGROUND -> b.add(EXIT);
            case CRAFTER, FURNACE, DRILL, BOILER, ENGINE -> b.add(ACTIVE);
            case PIPE -> {
                for (Direction d : Direction.values()) b.add(side(d));
            }
            default -> {}
        }
    }

    // ---- Geometry ----

    public static Dir dir(BlockState s) {
        return Dir.valueOf(s.getValue(FACING).name());
    }

    public static Direction direction(Dir d) {
        return Direction.valueOf(d.name());
    }

    /** Cell of a machine whose front left bottom cell is {@code controller}. */
    public static BlockPos cell(BlockPos controller, Dir dir, int right, int up, int back) {
        Direction front = direction(dir);
        return controller.relative(front.getClockWise(), right).above(up).relative(front.getOpposite(), back);
    }

    /** Lowest corner, which is what the simulation calls the position. */
    public long origin(BlockPos controller, Dir dir) {
        BlockPos a = cell(controller, dir, proto.w() - 1, 0, proto.d() - 1);
        return Pos.of(Math.min(controller.getX(), a.getX()), controller.getY(), Math.min(controller.getZ(), a.getZ()));
    }

    public static BlockPos controllerOf(Node n) {
        return BlockPos.of(n.cell(0, 0, 0));
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (proto.kind()) {
            case BELT -> BELT;
            case SPLITTER, UNDERGROUND, PUMP -> LOW;
            case INSERTER -> INSERTER;
            case PIPE -> PIPE;
            case POLE -> POLE;
            case CHEST -> CHEST;
            default -> Shapes.block();
        };
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState s, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState s, BlockGetter level, BlockPos pos) {
        return 1;
    }

    // ---- Placing and removing ----

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection());
        if (proto.kind() == Kind.UNDERGROUND && c.getLevel() instanceof ServerLevel level) {
            s = s.setValue(EXIT, FactoryLevel.get(level).completesUnderground(this, c.getClickedPos(), dir(s)));
        }
        return s;
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).placed(this, s, pos);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).removed(pos);
        super.onRemove(s, level, pos, now, moved);
    }

    // ---- Using ----

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) return FactoryLevel.get(server).use(player, pos);
        return switch (proto.kind()) {
            case BELT, UNDERGROUND -> InteractionResult.PASS;
            default -> InteractionResult.SUCCESS;
        };
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        // Holding a machine means building, not opening what is already there.
        if (stack.getItem() instanceof MachineItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (proto.kind() == Kind.INSERTER && !stack.isEmpty()) {
            if (level instanceof ServerLevel server) FactoryLevel.get(server).setFilter(player, pos, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Belts carry whoever stands on them. */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState s, Entity e) {
        if (proto.kind() == Kind.BELT && !e.isShiftKeyDown()) {
            // Ground friction takes 45% of the speed every tick, so this much push keeps the speed of the belt.
            double push = proto.speed() / 256.0 * 0.454;
            Vec3 v = Vec3.atLowerCornerOf(s.getValue(FACING).getNormal()).scale(push);
            e.setDeltaMovement(e.getDeltaMovement().add(v));
        }
        super.stepOn(level, pos, s, e);
    }
}
