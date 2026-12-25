package ferroworks.mod.block;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.Proto.Kind;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Gears;
import ferroworks.mod.Giants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.Locale;

/** The block of any machine. It only shows a node of the {@link Factory} and holds nothing itself. */
public class MachineBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Undergrounds: the end where items come up. Couplers: true while they give power away. */
    public static final BooleanProperty EXIT = BooleanProperty.create("exit");
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    /** How full an accumulator is, in quarters. */
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 4);
    /** Gears whose axle goes up. The others have it in the direction in which they face. */
    public static final BooleanProperty UPRIGHT = BooleanProperty.create("upright");
    public static final EnumProperty<BeltShape> SHAPE = EnumProperty.create("shape", BeltShape.class);

    private static final VoxelShape FOOT = box(0, 0, 0, 16, 8, 16), MAST = box(2, 0, 2, 14, 16, 14), BELT = box(0, 0, 0, 16, 3, 16), LOW = box(0, 0, 0, 16, 8, 16),
            INSERTER = box(2, 0, 2, 14, 5, 14), PIPE = box(4, 4, 4, 12, 12, 12), TUNNEL = box(3, 0, 3, 13, 12, 13), POLE = box(6, 0, 6, 10, 16, 10),
            CHEST = box(1, 0, 1, 15, 14, 15), TURRET = box(2, 0, 2, 14, 14, 14), INNER = box(1, 1, 1, 15, 15, 15), WALL = box(0, 0, 0, 16, 24, 16),
            // The arm can be clicked, too.
            ARM = Shapes.or(INSERTER, box(5, 5, 5, 11, 14, 11));
    /** For axles along x, y and z. */
    private static final VoxelShape[] AXLES = {box(0, 5, 5, 16, 11, 11), box(5, 0, 5, 11, 16, 11), box(5, 5, 0, 11, 11, 16)},
            WHEELS = {Shapes.or(AXLES[0], box(5, 0, 0, 11, 16, 16)), Shapes.or(AXLES[1], box(0, 5, 0, 16, 11, 16)), Shapes.or(AXLES[2], box(0, 0, 5, 16, 16, 11))};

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
        if (s.hasProperty(UPRIGHT)) s = s.setValue(UPRIGHT, false);
        if (s.hasProperty(CHARGE)) s = s.setValue(CHARGE, 0);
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
            case UNDERGROUND, COUPLER -> b.add(EXIT);
            case GEAR -> b.add(UPRIGHT);
            case CRAFTER, FURNACE, DRILL, BOILER, ENGINE, LAB, PUMPJACK, TURBINE, REACTOR, COOLER, EXCHANGER, MOVER, BEACON, ROBOPORT -> b.add(ACTIVE);
            case BATTERY -> b.add(BUILDING.get().isControl() ? ACTIVE : CHARGE);
            case PIPE, HEAT_PIPE -> {
                for (Direction d : Direction.values()) b.add(side(d));
                // Heat pipes glow.
                if (BUILDING.get().kind() == Kind.HEAT_PIPE) b.add(ACTIVE);
            }
            // Fuel lights up the reactor.
            case INNER -> {
                if (BUILDING.get().category().equals(Shape.Cell.FUEL.name())) b.add(ACTIVE);
            }
            default -> {}
        }
    }

    /** True when the machine works the same whichever way it faces. */
    public boolean looksAnyWay() {
        // Other big machines lie behind their control block.
        if (proto.isControl()) return proto.shape() == Shape.JOINED;
        return switch (proto.kind()) {
            case FURNACE, BATTERY, CHEST, FRAME, POLE, PIPE, HEAT_PIPE, LAB, TURRET, WALL, TANK, PUMPJACK, PORT, CASING, GLASS, INNER, SOLAR, BEACON, ROBOPORT -> true;
            case CRAFTER -> proto.ports().size() == 0;
            default -> false;
        };
    }

    /** True for a block that does the work of the other one and more, which a blueprint should leave alone. */
    public boolean replaces(MachineBlock other) {
        if (proto.isBrought() || other.proto.isBrought()) return false;
        if (proto.kind() == Kind.PORT) return other.proto.kind() == Kind.FRAME;
        return proto.kind() == Kind.CRAFTER && other.proto.kind() == Kind.CRAFTER && !proto.isControl() && other.looksAnyWay()
                && proto.category().equals(other.proto.category()) && proto.speed() > other.proto.speed();
    }

    // ---- Geometry ----

    public static Dir dir(BlockState s) {
        if (s.hasProperty(UPRIGHT) && s.getValue(UPRIGHT)) return Dir.UP;
        return Dir.valueOf(s.getValue(FACING).name());
    }

    public static Direction direction(Dir d) {
        return Direction.valueOf(d.name());
    }

    /** The state of a gear with its axle in this direction. */
    public static BlockState along(BlockState gear, Direction.Axis axis) {
        return gear.setValue(UPRIGHT, axis == Direction.Axis.Y).setValue(FACING, axis == Direction.Axis.X ? Direction.EAST : Direction.SOUTH);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (proto.isBrought() || Giants.is(proto)) return isFoot() ? FOOT : MAST;
        return switch (proto.kind()) {
            case BELT -> BELT;
            case SPLITTER, UNDERGROUND, PUMP, SOLAR -> LOW;
            case INSERTER -> ARM;
            case PIPE, HEAT_PIPE -> PIPE;
            case TUNNEL -> TUNNEL;
            case POLE -> proto.supply() > 9 ? CHEST : POLE;
            case CHEST -> CHEST;
            case TURRET -> TURRET;
            case INNER -> INNER;
            case GEAR -> {
                VoxelShape[] any = proto.supply() == 0 ? AXLES : WHEELS;
                yield any[direction(dir(s)).getAxis().ordinal()];
            }
            default -> Shapes.block();
        };
    }

    /** Whether it is a block on the ground of a machine that is a single item. */
    private boolean isFoot() {
        return proto.kind() == Kind.INNER && proto.category().equals(Shape.Cell.SKID.name());
    }

    /** The middle mouse button gives the machine to which a block belongs. */
    @Override
    public ItemStack getCloneItemStack(BlockState s, HitResult hit, LevelReader level, BlockPos pos, Player player) {
        return proto.isBrought() ? new ItemStack(Content.MACHINES.get("giant_pumpjack").get()) : super.getCloneItemStack(s, hit, level, pos, player);
    }

    /** Like fences, walls are too high to jump over. Arms of inserters stop nobody. */
    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        return proto.kind() == Kind.WALL ? WALL : proto.kind() == Kind.INSERTER ? INSERTER : super.getCollisionShape(s, level, pos, context);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState s, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState s, BlockGetter level, BlockPos pos) {
        return 1;
    }

    /** Walls of big machines are drawn as one piece, without the sides on which they touch. */
    @Override
    protected boolean skipRendering(BlockState s, BlockState next, Direction side) {
        if (!(next.getBlock() instanceof MachineBlock m)) return super.skipRendering(s, next, side);
        return proto.kind() == Kind.CASING && m.proto.kind() == Kind.CASING || proto.kind() == Kind.GLASS && m.proto.kind() == Kind.GLASS;
    }

    @Override
    public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource random) {
        if (s.hasProperty(ACTIVE) && s.getValue(ACTIVE)) MachineLife.tick(proto, s, level, pos, random);
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        return s.setValue(FACING, r.rotate(s.getValue(FACING)));
    }

    // ---- Placing and removing ----

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction ahead = c.getHorizontalDirection();
        if (Gears.is(proto)) return along(defaultBlockState(), Gears.axis(c.getLevel(), proto, c.getClickedPos(), c.getClickedFace()));
        // Machines with a front turn it to the player; belts, arms and drills work away from them.
        boolean front = proto.isControl() || switch (proto.kind()) {
            case CHEST, CRAFTER, FURNACE, BOILER, ENGINE, LAB, BATTERY -> true;
            default -> false;
        };
        BlockState s = defaultBlockState().setValue(FACING, front ? ahead.getOpposite() : ahead);
        if (proto.kind() == Kind.UNDERGROUND && c.getLevel() instanceof ServerLevel level) {
            s = s.setValue(EXIT, FactoryLevel.get(level).completesUnderground(this, c.getClickedPos(), dir(s)));
        }
        if (proto.kind() == Kind.TUNNEL && c.getLevel() instanceof ServerLevel level && FactoryLevel.get(level).completesTunnel(this, c.getClickedPos(), dir(s))) {
            s = s.setValue(FACING, ahead.getOpposite());
        }
        return s;
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!(level instanceof ServerLevel server)) return;
        if (!old.is(this)) FactoryLevel.get(server).placed(this, s, pos);
        else FactoryLevel.get(server).turned(s, pos);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).removed(pos);
        super.onRemove(s, level, pos, now, moved);
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moved) {
        super.neighborChanged(s, level, pos, neighbor, from, moved);
        if (level instanceof ServerLevel server) FactoryLevel.get(server).neighborChanged(pos);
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

    public static boolean takesFilter(Proto p) {
        return p.kind() == Kind.INSERTER || p.kind() == Kind.PORT && !p.isBrought() || p.kind() == Kind.SPLITTER;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        // Holding a machine means building, not opening what is already there.
        if (stack.getItem() instanceof MachineItem item) {
            // Another machine of the same kind takes the place of this one. Whoever sneaks builds beside it instead.
            if (!item.machine.proto.replaces(proto)) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            if (level instanceof ServerLevel server && !Handling.replace(server, player, stack, item.machine, pos)) return ItemInteractionResult.FAIL;
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (takesFilter(proto) && !stack.isEmpty()) {
            if (level instanceof ServerLevel server) FactoryLevel.get(server).setFilter(player, pos, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // Buckets and similar items of other mods.
        if (proto.kind() == Kind.TANK && stack.getCapability(Capabilities.FluidHandler.ITEM) != null) {
            if (!level.isClientSide) FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection());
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
