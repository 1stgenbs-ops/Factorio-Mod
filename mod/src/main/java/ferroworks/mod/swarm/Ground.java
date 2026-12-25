package ferroworks.mod.swarm;

import ferroworks.core.Factory;
import ferroworks.core.node.Node;
import ferroworks.core.swarm.FlowField;
import ferroworks.core.swarm.Species;
import ferroworks.core.swarm.Terrain;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;

/**
 * The land around a factory that is under attack, as one height and one obstacle per column. It looks at the
 * world a few rows at a time, so big changes are noticed after two seconds. All groups with the same target share it.
 */
final class Ground implements Terrain {
    static final int SIZE = 192;
    /** Rows looked at in one tick, at first and later. */
    private static final int FAST = 16, SLOW = 4;
    /** Cells of the direction map worked out in one tick, and ticks between two maps. */
    private static final int WORK = 6000, RENEW = 40;
    private static final int DEEPEST = 32;

    private final ServerLevel level;
    private final Factory factory;
    final FlowField field;
    private final int[] floor = new int[SIZE * SIZE], obstacle = new int[SIZE * SIZE];
    private int row;
    private boolean known, ready;
    private long started = Long.MIN_VALUE / 2;
    /** Set when something was broken, so that the next map comes at once. */
    private boolean changed;
    /** The machines to attack, as pairs of x and z. */
    int[] goals = {};
    long lastUsed;

    Ground(ServerLevel level, Factory factory, int x, int z) {
        this.level = level;
        this.factory = factory;
        field = new FlowField(this, x, z, SIZE);
        Arrays.fill(floor, NO_GROUND);
    }

    /** False until the first map is there. */
    boolean ready() {
        return ready;
    }

    void tick(long time) {
        for (int i = known ? SLOW : FAST; i > 0; i--) {
            for (int x = 0; x < SIZE; x++) look(field.x0 + x, field.z0 + row);
            if (++row == SIZE) {
                row = 0;
                known = true;
            }
        }
        if (!known) return;
        if (field.running()) {
            ready |= field.work(WORK);
        } else if (changed || time - started >= RENEW) {
            changed = false;
            started = time;
            findGoals();
            field.start(goals);
        }
    }

    private void findGoals() {
        // Machines that pollute and turrets, not too far from the middle.
        int half = SIZE / 3, x = field.x0 + SIZE / 2, z = field.z0 + SIZE / 2;
        goals = factory.nodes().stream()
                .filter(n -> n.proto.pollution() > 0 || n.proto.kind() == ferroworks.core.Proto.Kind.TURRET)
                .map(n -> BlockPos.of(n.pos))
                .filter(p -> Math.abs(p.getX() - x) <= half && Math.abs(p.getZ() - z) <= half)
                .flatMapToInt(p -> java.util.stream.IntStream.of(p.getX(), p.getZ())).toArray();
    }

    private int index(int x, int z) {
        x -= field.x0;
        z -= field.z0;
        return x < 0 || z < 0 || x >= SIZE || z >= SIZE ? -1 : z * SIZE + x;
    }

    @Override
    public int floor(int x, int z) {
        int i = index(x, z);
        return i < 0 ? NO_GROUND : floor[i];
    }

    @Override
    public int obstacle(int x, int z) {
        int i = index(x, z);
        return i < 0 ? 0 : obstacle[i];
    }

    /** Looks at one column again at once. */
    void changed(int x, int z) {
        if (index(x, z) < 0) return;
        look(x, z);
        changed = true;
    }

    /** The lowest block of the obstacle in a column, or null. */
    BlockPos obstacleAt(int x, int z) {
        int f = floor(x, z);
        if (f == NO_GROUND) return null;
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos p = new BlockPos(x, f + dy, z);
            if (hits(p, level.getBlockState(p)) > 0) return p;
        }
        return null;
    }

    /** How many small bites a block takes, or 0 when it is not in the way or cannot be broken. */
    private int hits(BlockPos p, BlockState s) {
        if (s.getBlock() instanceof MachineBlock m) {
            Node n = factory.whole(factory.at(p.asLong()));
            return m.proto.isFlat() || n == null ? 0 : bites(n.proto.health() - n.damage);
        }
        return breakable(level, p, s) ? bites(blockHealth(level, p, s)) : 0;
    }

    private static int bites(int points) {
        return Math.max(1, (points + Species.SMALL.damage - 1) / Species.SMALL.damage);
    }

    static boolean breakable(ServerLevel level, BlockPos p, BlockState s) {
        return s.is(SwarmLevel.BREAKS) && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && !s.getCollisionShape(level, p).isEmpty();
    }

    static int blockHealth(ServerLevel level, BlockPos p, BlockState s) {
        return Math.max(10, (int) (s.getDestroySpeed(level, p) * 50));
    }

    private void look(int x, int z) {
        int i = index(x, z);
        floor[i] = NO_GROUND;
        obstacle[i] = 0;
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return;
        int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top, z);
        // Down through roofs, machines and trees to the ground.
        int trunk = Integer.MAX_VALUE;
        for (int y = top; y > top - DEEPEST && y > level.getMinBuildHeight(); y--) {
            BlockState s = chunk.getBlockState(p.setY(y));
            if (s.isAir() || s.getBlock() instanceof MachineBlock || s.is(BlockTags.LEAVES) || s.is(SwarmLevel.BREAKS)) continue;
            if (s.is(BlockTags.LOGS)) {
                trunk = y;
                continue;
            }
            if (!s.getFluidState().isEmpty()) {
                // One block of water can be waded through.
                BlockState below = chunk.getBlockState(p.setY(y - 1));
                if (!s.getFluidState().is(net.minecraft.tags.FluidTags.WATER) || !below.getFluidState().isEmpty()) return;
                continue;
            }
            if (s.getCollisionShape(level, p).isEmpty()) continue;
            if (trunk <= y + 2) return;
            floor[i] = y;
            break;
        }
        if (floor[i] == NO_GROUND) return;
        int f = floor[i];
        int low = hits(p.setY(f + 1), chunk.getBlockState(p)), high = hits(p.setY(f + 2), chunk.getBlockState(p));
        BlockState first = chunk.getBlockState(p.setY(f + 1));
        if (low > 0 && high == 0 && !(first.getBlock() instanceof MachineBlock) && first.isCollisionShapeFullBlock(level, p)) {
            // A wooden floor or a single crate is a step, not a wall.
            floor[i] = f + 1;
        } else {
            obstacle[i] = low + high;
        }
    }
}
