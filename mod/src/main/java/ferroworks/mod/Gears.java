package ferroworks.mod;

import ferroworks.core.Dir;
import ferroworks.core.Proto;
import ferroworks.core.gear.Gear;
import ferroworks.core.gear.Train;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Where wheels with teeth and their axles go. */
public final class Gears {
    private Gears() {}

    /** The largest wheel has as many teeth. */
    private static final int MOST = 40;

    public static boolean is(BlockState s) {
        return s.getBlock() instanceof MachineBlock m && is(m.proto);
    }

    public static boolean is(Proto p) {
        return p.kind() == Proto.Kind.GEAR;
    }

    /** 0 for axles. */
    private static int teeth(BlockState s) {
        return ((MachineBlock) s.getBlock()).proto.supply();
    }

    private static Direction.Axis axis(BlockState s) {
        return MachineBlock.direction(MachineBlock.dir(s)).getAxis();
    }

    /** How many blocks lie between the middles of two wheels whose teeth meet. */
    private static int apart(int teeth, int others) {
        return (teeth + others) / 16;
    }

    /**
     * Where a wheel goes that a player holds against the side of another one: so far away that their teeth meet. Null when
     * it is not put against the side of a wheel.
     */
    public static BlockPos beside(BlockGetter level, Proto wheel, BlockPos clicked, Direction side) {
        BlockState s = level.getBlockState(clicked);
        if (!is(s) || teeth(s) == 0 || wheel.supply() == 0 || axis(s) == side.getAxis()) return null;
        return clicked.relative(side, apart(teeth(s), wheel.supply()));
    }

    /** The direction of the axle of something that is put here against this side of what is behind it. */
    public static Direction.Axis axis(BlockGetter level, Proto gear, BlockPos pos, Direction side) {
        for (int i = 1; i <= apart(MOST, MOST); i++) {
            BlockState s = level.getBlockState(pos.relative(side, -i));
            if (is(s) && (i == 1 || teeth(s) > 0 && gear.supply() > 0 && i == apart(teeth(s), gear.supply()) && axis(s) != side.getAxis())) return axis(s);
        }
        return side.getAxis();
    }

    /** True when a wheel would cut into another one here. */
    public static boolean clash(BlockGetter level, Proto wheel, BlockPos pos, Direction.Axis axis) {
        if (wheel.supply() == 0) return false;
        int far = apart(wheel.supply(), MOST);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int a = -far; a <= far; a++) {
            for (int b = -far; b <= far; b++) {
                switch (axis) {
                    case X -> at.setWithOffset(pos, 0, a, b);
                    case Y -> at.setWithOffset(pos, a, 0, b);
                    case Z -> at.setWithOffset(pos, a, b, 0);
                }
                BlockState s = level.getBlockState(at);
                if (a == 0 && b == 0 || !is(s) || teeth(s) == 0 || axis(s) != axis) continue;
                int reach = teeth(s) + wheel.supply();
                if (256 * (a * a + b * b) < reach * reach) return true;
            }
        }
        return false;
    }

    /** What there is to say about one of them. */
    static Component about(ferroworks.core.Factory f, Gear g) {
        f.trains();
        Train t = g.train();
        if (t.stuck()) return Component.translatable("message.ferroworks.gear.stuck");
        int others = t.gears().size() - 1;
        return g.teeth() == 0 ? Component.translatable("message.ferroworks.gear.axle", others) : Component.translatable("message.ferroworks.gear.wheel", g.teeth(), others);
    }

    /** The direction that a node keeps for this axis. */
    public static Dir dir(Direction.Axis axis) {
        return switch (axis) {
            case X -> Dir.EAST;
            case Y -> Dir.UP;
            case Z -> Dir.SOUTH;
        };
    }
}
