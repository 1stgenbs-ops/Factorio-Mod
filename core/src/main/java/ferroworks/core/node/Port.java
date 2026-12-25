package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Stack;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * The input or output block of a larger machine, in the place of a frame or of a block in a wall. It moves no items by
 * itself. Inserters, and pipes of other mods, put things into the machine through its input blocks and take them out
 * through its output blocks. All other blocks of the machine are shut. In the wall of a big machine it also opens to a
 * pipe on its outer side.
 */
public final class Port extends Node implements Filtered {
    /** Room for a fluid on its way, in thousandths of a unit. */
    private static final long ROOM = 5000 * FluidNode.UNIT;

    /** The control block of the machine that this is a part of, or null. */
    private Node control;
    private int filter;
    /** The fluid a player wants here, or 0 to leave it to the machine. */
    private int fluid;
    private final Box[] boxes;

    public Port(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        status = Status.INCOMPLETE;
        boxes = new Box[]{new Box(this, gives() ? Box.Flow.OUT : Box.Flow.IN, ROOM, Box.CLOSED)};
    }

    /** True for an output block, false for an input block. */
    public boolean gives() {
        return proto.supply() > 0;
    }

    public Node control() {
        return control;
    }

    // ---- Fluids ----

    @Override
    public Box[] boxes() {
        return boxes;
    }

    public Box box() {
        return boxes[0];
    }

    /** Lets this fluid through, or any if it is 0. The segments must be loose. */
    public void open(int fluid) {
        List<Dir> sides = ((Big) control).body().outwards(pos);
        Box.Port[] openings = new Box.Port[Math.max(1, sides.size())];
        if (sides.isEmpty()) openings[0] = new Box.Port(pos, ((Big) control).body().outward(pos), 1);
        else for (int i = 0; i < sides.size(); i++) openings[i] = new Box.Port(pos, sides.get(i), 1);
        boxes[0].open(fluid, openings);
    }

    /** Lets one of two fluids through, whichever comes first. The segments must be loose. */
    public void either(int first, int second) {
        open(0);
        boxes[0].either(first, second);
    }

    /** Lets no fluid through. What is inside is lost. The segments must be loose. */
    public void close() {
        boxes[0].open(Box.CLOSED);
    }

    public int fluid() {
        return fluid;
    }

    /** Chooses the fluid, or 0 to leave it to the machine. */
    public void setFluid(Factory f, int fluid) {
        if (fluid == this.fluid) return;
        this.fluid = fluid;
        if (!(control instanceof Crafter c)) return;
        c.reopen();
    }

    /** Whether something in front of it takes only this fluid. */
    public boolean meets(Factory f, int fluid) {
        Box b = outside(f);
        return b != null && b.only() == fluid;
    }

    private Box outside(Factory f) {
        for (Dir side : ((Big) control).body().outwards(pos)) {
            Node n = f.at(Pos.step(pos, side));
            Box b = n == null ? null : Box.at(n, side.opposite());
            if (b != null) return b;
        }
        return null;
    }

    /** What the pipe in front of it holds, or 0. */
    int fluidOutside(Factory f) {
        Box b = outside(f);
        return b == null ? 0 : b.lastFluid();
    }

    /** An input block turns to the fluid of a pipe that was just put in front of it. */
    @Override
    public void link(Factory f) {
        if (control instanceof Big b && b.body() != null) b.beside(this);
        if (gives() || fluid != 0 || !(control instanceof Crafter c) || c.body() == null || c.recipe() == null) return;
        int outside = fluidOutside(f);
        if (outside == 0 || outside == boxes[0].only()) return;
        for (Stack s : c.recipe().fluidIn()) if (s.item() == outside) c.reopen();
    }

    // ---- Items ----

    void join(Node now) {
        wake();
        control = now;
        status = now == null ? Status.INCOMPLETE : Status.IDLE;
    }

    /** Wakes inserters at this block. They wait for the control block, which knows when something has changed. */
    private void wake() {
        changed();
        if (control != null) control.changed();
    }

    @Override
    public void sleep(Inserter i) {
        if (control == null) super.sleep(i);
        else control.sleep(i);
    }

    @Override
    public int filter() {
        return filter;
    }

    @Override
    public void setFilter(int item) {
        filter = item;
        wake();
    }

    public boolean passes(int item) {
        return filter == 0 || filter == item;
    }

    @Override
    public int accepts(int item) {
        return control == null || gives() || !passes(item) ? 0 : control.accepts(item);
    }

    @Override
    public void insert(int item, int count) {
        control.insert(item, count);
    }

    @Override
    public int offers(IntPredicate wanted) {
        return control == null || !gives() ? 0 : control.offers(item -> passes(item) && wanted.test(item));
    }

    @Override
    public int extract(int item, int max) {
        return control == null || !gives() || !passes(item) ? 0 : control.extract(item, max);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        saveItem(f, out, filter);
        out.writeUTF(f.catalog.fluids.name(fluid));
        boolean closed = boxes[0].only() == Box.CLOSED;
        out.writeBoolean(closed);
        if (closed) return;
        out.writeUTF(f.catalog.fluids.name(boxes[0].only()));
        Box.save(f, boxes, out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        filter = loadItem(f, in);
        if (version < 5) return;
        fluid = f.catalog.fluids.id(in.readUTF());
        if (in.readBoolean()) return;
        // The machine opens it to the right side once it has found its blocks.
        boxes[0].open(f.catalog.fluids.id(in.readUTF()));
        Box.load(f, boxes, in);
    }
}
