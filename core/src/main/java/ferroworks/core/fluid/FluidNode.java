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
            case PIPE -> new Box[]{new Box(this, 100 * UNIT, 0, ports(Dir.ALL))};
            case PUMP -> new Box[]{new Box(this, 1000 * UNIT, water, ports(Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST, Dir.UP))};
            // Water on every side but the front, where the fire is. Steam rises, so an engine can stand on top.
            case BOILER -> new Box[]{
                    new Box(this, 200 * UNIT, water, ports(Dir.EAST, Dir.SOUTH, Dir.WEST)),
                    new Box(this, 200 * UNIT, steam, ports(Dir.UP))};
            case ENGINE -> new Box[]{new Box(this, 200 * UNIT, steam, ports(Dir.ALL))};
            default -> throw new IllegalArgumentException(proto.name());
        };
    }

    /** Openings of a one-block machine, given for one that faces north. */
    private Box.Port[] ports(Dir... faces) {
        Box.Port[] ports = new Box.Port[faces.length];
        for (int i = 0; i < faces.length; i++) ports[i] = new Box.Port(pos, faces[i].rotatedBy(dir), 1);
        return ports;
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
