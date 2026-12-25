package ferroworks.mod;

import ferroworks.core.Dir;
import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.Shape.Cell;
import ferroworks.core.node.Body;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;

/** Machines that are a single item but take up many blocks, see {@link Shape#isWhole}. */
public final class Giants {
    private Giants() {}

    public static boolean is(Proto p) {
        return p.isControl() && p.shape() != null && p.shape().isWhole();
    }

    /** The block that comes with a control block for this cell. */
    static BlockState state(Cell cell, Dir front) {
        String name = switch (cell) {
            case WALL -> "giant_outlet";
            case SKID -> "giant_skid";
            case MAST -> "giant_mast";
            default -> throw new IllegalArgumentException(cell.name());
        };
        return Content.MACHINES.get(name).get().defaultBlockState().setValue(MachineBlock.FACING, MachineBlock.direction(front));
    }

    /** Where blocks would come with a control block that is put here. */
    public static List<BlockPos> brought(Proto control, BlockPos pos, Dir front) {
        return places(control, pos, front, false);
    }

    private static List<BlockPos> places(Proto control, BlockPos pos, Dir front, boolean open) {
        Shape shape = control.shape();
        Shape.Size s = shape.first;
        List<BlockPos> all = new ArrayList<>();
        for (int y = 0; y < s.height(); y++) {
            for (int z = 0; z < s.depth(); z++) {
                for (int x = 0; x < s.width(); x++) {
                    Cell cell = shape.cell(s, x, y, z);
                    if (shape.brings(cell) || open && cell == Cell.OPEN) all.add(BlockPos.of(Body.at(pos.asLong(), front, s, x, y, z)));
                }
            }
        }
        return all;
    }

    /**
     * The first place in which something is in the way of a machine whose control block is put here, or null.
     *
     * @param by who builds it, or null
     */
    public static BlockPos obstacle(Level level, Proto control, BlockPos pos, Dir front, Player by) {
        List<BlockPos> solid = brought(control, pos, front);
        for (BlockPos p : places(control, pos, front, true)) {
            if (level.isOutsideBuildHeight(p) || !level.isLoaded(p) || !level.getBlockState(p).canBeReplaced()) return p;
            if (by != null && !by.mayInteract(level, p)) return p;
        }
        for (BlockPos p : solid) {
            if (!level.isUnobstructed(state(Cell.MAST, front), p, CollisionContext.empty())) return p;
        }
        return null;
    }

    /** False when a machine is built here for which there is not enough room. */
    public static boolean fits(Level level, BlockState s, BlockPos pos, Player by) {
        return !(s.getBlock() instanceof MachineBlock m) || !is(m.proto) || obstacle(level, m.proto, pos, MachineBlock.dir(s), by) == null;
    }
}
