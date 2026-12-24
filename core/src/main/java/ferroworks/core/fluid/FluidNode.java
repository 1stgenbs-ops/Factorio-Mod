package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.node.Machine;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Anything with fluid in it: pipes, tanks, pumps, boilers and steam engines. */
public class FluidNode extends Machine {
    /** Thousandths in one unit of fluid. */
    public static final long UNIT = 1000;

    protected final Box[] boxes;

    public FluidNode(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        int water = f.catalog.fluids.id("water"), steam = f.catalog.fluids.id("steam");
        boxes = switch (proto.kind()) {
            case PIPE -> {
                Box.Port[] ports = new Box.Port[6];
                for (Dir d : Dir.ALL) ports[d.ordinal()] = new Box.Port(pos, d, 1);
                yield new Box[]{new Box(this, 100 * UNIT, 0, ports)};
            }
            // The intake is in front, over the water; the pipe goes behind.
            case PUMP -> new Box[]{new Box(this, 1000 * UNIT, water, port(0, 0, 1, Dir.SOUTH))};
            case BOILER -> new Box[]{
                    new Box(this, 200 * UNIT, water, port(0, 0, 1, Dir.WEST), port(2, 0, 1, Dir.EAST)),
                    new Box(this, 200 * UNIT, steam, port(1, 0, 0, Dir.NORTH))};
            case ENGINE -> new Box[]{
                    new Box(this, 200 * UNIT, steam, port(1, 0, 0, Dir.NORTH), port(1, 0, 4, Dir.SOUTH))};
            default -> throw new IllegalArgumentException(proto.name());
        };
    }

    private Box.Port port(int lx, int ly, int lz, Dir face) {
        return new Box.Port(cell(lx, ly, lz), face.rotatedBy(dir), 1);
    }

    public final Box[] boxes() {
        return boxes;
    }

    /** True when a pipe at this cell is joined to something on that side. For drawing. */
    public final boolean connects(Factory f, Dir side) {
        if (!(f.at(Pos.step(pos, side)) instanceof FluidNode n)) return false;
        for (Box b : n.boxes) {
            for (Box.Port q : b.ports) {
                if (q.cell() == Pos.step(pos, side) && q.face() == side.opposite()) return b.segment == boxes[0].segment;
            }
        }
        return false;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        for (Box b : boxes) {
            out.writeUTF(f.catalog.fluids.name(b.fluid));
            out.writeLong(b.amount);
        }
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        for (Box b : boxes) {
            b.fluid = f.catalog.fluids.id(in.readUTF());
            b.amount = Math.min(in.readLong(), b.capacity);
        }
    }
}
