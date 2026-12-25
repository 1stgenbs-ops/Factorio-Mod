package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Anything made for fluid: pipes, heat pipes, tanks, pumps, pumpjacks, boilers, heat exchangers and steam engines. */
public class FluidNode extends Machine {
    /** Thousandths in one unit of fluid. */
    public static final long UNIT = 1000;

    protected final Box[] boxes;

    public FluidNode(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        int water = f.catalog.fluids.id("water"), steam = f.catalog.fluids.id("steam"), heat = f.catalog.fluids.id(Heat.NAME);
        // Big ones have input and output blocks for that.
        boxes = proto.shape() != null ? Box.NONE : switch (proto.kind()) {
            case PIPE -> new Box[]{Box.of(this, Box.Flow.BOTH, 100 * UNIT, 0, Dir.ALL)};
            // In at the back and out at the front.
            case MOVER -> new Box[]{Box.of(this, Box.Flow.IN, 200 * UNIT, 0, Dir.SOUTH), Box.of(this, Box.Flow.OUT, 200 * UNIT, 0, Dir.NORTH)};
            case TANK -> new Box[]{Box.of(this, Box.Flow.BOTH, proto.supply() * UNIT, 0, Dir.ALL)};
            // One opening for the pipe behind it, and a long one to the other end, which looks back at this one.
            case TUNNEL -> new Box[]{new Box(this, Box.Flow.BOTH, 100 * UNIT, 0,
                    new Box.Port(pos, dir.opposite(), 1), new Box.Port(pos, dir, proto.reach()))};
            case PUMP -> new Box[]{Box.of(this, Box.Flow.OUT, 1000 * UNIT, water, Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST, Dir.UP)};
            case PUMPJACK -> new Box[]{Box.of(this, Box.Flow.OUT, 1000 * UNIT, f.catalog.fluids.id("crude_oil"),
                    Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST, Dir.UP)};
            // Water on every side but the front, where the fire is. Steam rises, so an engine can stand on top.
            case BOILER -> new Box[]{
                    Box.of(this, Box.Flow.IN, 200 * UNIT, water, Dir.EAST, Dir.SOUTH, Dir.WEST),
                    Box.of(this, Box.Flow.OUT, 200 * UNIT, steam, Dir.UP)};
            case ENGINE -> new Box[]{Box.of(this, Box.Flow.IN, 200 * UNIT, steam, Dir.ALL)};
            case HEAT_PIPE -> new Box[]{Box.of(this, Box.Flow.BOTH, Heat.PIPE, heat, Dir.ALL)};
            // Like a boiler, with heat in place of the fire.
            case EXCHANGER -> new Box[]{
                    Box.of(this, Box.Flow.IN, 200 * UNIT, water, Dir.EAST, Dir.SOUTH, Dir.WEST),
                    Box.of(this, Box.Flow.OUT, 1000 * UNIT, f.catalog.fluids.id("hot_steam"), Dir.UP),
                    Box.of(this, Box.Flow.IN, Heat.PIPE, heat, Dir.NORTH, Dir.DOWN)};
            default -> throw new IllegalArgumentException(proto.name());
        };
    }

    @Override
    public final Box[] boxes() {
        return boxes;
    }

    /** True when a pipe at this cell is joined to something on that side. For drawing. */
    public final boolean connects(Factory f, Dir side) {
        Node n = f.at(Pos.step(pos, side));
        if (n == null) return false;
        for (Box b : n.boxes()) {
            for (Box.Port q : b.ports) {
                if (q.reach() == 1 && q.face() == side.opposite()) return b.segment == boxes[0].segment;
            }
        }
        return false;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        Box.save(f, boxes, out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        Box.load(f, boxes, in);
    }
}
