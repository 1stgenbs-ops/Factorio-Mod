package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.node.Node;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** A space in a machine or pipe that holds one fluid and connects to its neighbours through ports. */
public final class Box {
    public static final Box[] NONE = {};
    /** For {@link #only()}: a box that the current recipe does not need. It holds nothing and connects to nothing. */
    public static final int CLOSED = -1;

    /** Which way fluid passes between this box and something outside of the factory. */
    public enum Flow { IN, OUT, BOTH }

    /** An opening: the cell it is in and the side it faces. {@code reach} is above 1 for underground pipes. */
    public record Port(long cell, Dir face, int reach) {}

    public final Node owner;
    public final Flow flow;
    public Port[] ports;
    /** In thousandths of a unit. */
    public final long capacity;
    private int only;
    /** Two fluids of which either may enter, or 0. */
    private int first, second;
    /** Fluids of which any may enter, or null. */
    private int[] some;

    public Segment segment;
    /** What this box held when its segment was last taken apart. */
    long amount;
    int fluid;

    public Box(Node owner, Flow flow, long capacity, int only, Port... ports) {
        this.owner = owner;
        this.flow = flow;
        this.capacity = capacity;
        this.only = only;
        this.ports = ports;
    }

    /** One box with openings on these sides of a one-block machine, given for one that faces north. */
    public static Box of(Node owner, Flow flow, long capacity, int only, Dir... faces) {
        Port[] ports = new Port[faces.length];
        for (int i = 0; i < faces.length; i++) ports[i] = new Port(owner.pos, faces[i].rotatedBy(owner.dir), 1);
        return new Box(owner, flow, capacity, only, ports);
    }

    /** The box of a node that opens to this side for whatever stands next to it, or null. */
    public static Box at(Node n, Dir side) {
        for (Box b : n.boxes()) {
            if (b.only == CLOSED) continue;
            for (Port p : b.ports) if (p.reach == 1 && p.face == side) return b;
        }
        return null;
    }

    /** Only this fluid may enter, unless it is 0. */
    public int only() {
        return only;
    }

    /** Whether this fluid may enter. */
    public boolean allows(int fluid) {
        if (some != null) {
            boolean found = false;
            for (int id : some) found |= id == fluid;
            if (!found) return false;
        }
        return (only == 0 || only == fluid) && (first == 0 || fluid == first || fluid == second);
    }

    /** Sets the box up for another fluid. What does not belong in it is lost. The segments must be loose. */
    public void use(int fluid) {
        only = fluid;
        first = second = 0;
        if (fluid == 0 || this.fluid == fluid) return;
        this.fluid = 0;
        amount = 0;
    }

    /** Like {@link #use}, for a box whose openings move. */
    public void open(int fluid, Port... ports) {
        use(fluid);
        this.ports = ports;
    }

    /** Lets one of two fluids in, whichever comes first. The segments must be loose. */
    public void either(int first, int second) {
        this.first = first;
        this.second = second;
        if (fluid == first || fluid == second) return;
        fluid = 0;
        amount = 0;
    }

    /** Lets any of these fluids in. */
    public void anyOf(int... fluids) {
        some = fluids.clone();
    }

    boolean choosy() {
        return first != 0 || some != null;
    }

    /** How much fluid is in it, or in the whole segment that it belongs to. */
    public long amount() {
        return segment != null ? segment.amount : amount;
    }

    /** Which fluid is in it, or in the whole segment that it belongs to, or 0. */
    public int fluid() {
        if (segment != null) return segment.amount > 0 ? segment.fluid : 0;
        return amount > 0 ? fluid : 0;
    }

    /** What it held when the segments were last taken apart, or 0. */
    public int lastFluid() {
        return amount > 0 ? fluid : 0;
    }

    public static void save(Factory f, Box[] boxes, DataOutput out) throws IOException {
        for (Box b : boxes) {
            out.writeUTF(f.catalog.fluids.name(b.fluid));
            out.writeLong(b.amount);
        }
    }

    public static void load(Factory f, Box[] boxes, DataInput in) throws IOException {
        for (Box b : boxes) {
            int fluid = f.catalog.fluids.id(in.readUTF());
            long amount = Math.min(in.readLong(), b.capacity);
            boolean fits = b.allows(fluid);
            b.fluid = fits ? fluid : 0;
            b.amount = fits ? amount : 0;
        }
    }
}
