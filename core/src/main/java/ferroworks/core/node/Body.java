package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Shape;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The blocks of one big machine, seen from its control block. */
public final class Body {
    /** What keeps a machine from working. */
    public enum Fault {
        NONE,
        /** A block of the walls is not there. */
        MISSING,
        /** Something else is in the way. */
        WRONG,
        /** A block belongs to another machine already. */
        SHARED,
        /** The walls are fine, but no group of parts inside is full. */
        EMPTY
    }

    public final Shape shape;
    public final Node control;
    private final Dir right;
    private Shape.Size size;
    private boolean complete;
    private int units, groups;
    private List<Part> parts = List.of();
    private List<Port> ports = List.of();

    private Fault fault = Fault.MISSING;
    private long faultAt;
    private Shape.Cell faultCell = Shape.Cell.EDGE;
    private int missing;
    /** Whether it was complete when it was saved. Such machines get their blocks back before others may take them. */
    private boolean first;

    public Body(Node control) {
        this.control = control;
        shape = control.proto.shape();
        size = shape.first;
        right = control.dir.right();
        faultAt = control.pos;
    }

    /** Only for asking where things are. It is never complete, and nothing in it changes. */
    public Body(Node control, Shape.Size size) {
        this(control);
        this.size = size;
    }

    // ---- Where things are ----

    public Shape.Size size() {
        return size;
    }

    /** The place in the world of a cell, see {@link Shape}. */
    public long at(int x, int y, int z) {
        int across = x - size.width() / 2;
        return Pos.add(control.pos, right.dx * across - control.dir.dx * z, y, right.dz * across - control.dir.dz * z);
    }

    private int x(long pos) {
        return (Pos.x(pos) - Pos.x(control.pos)) * right.dx + (Pos.z(pos) - Pos.z(control.pos)) * right.dz + size.width() / 2;
    }

    private int y(long pos) {
        return Pos.y(pos) - Pos.y(control.pos);
    }

    private int z(long pos) {
        return -(Pos.x(pos) - Pos.x(control.pos)) * control.dir.dx - (Pos.z(pos) - Pos.z(control.pos)) * control.dir.dz;
    }

    public boolean covers(long pos) {
        int x = x(pos), y = y(pos), z = z(pos);
        return x >= 0 && y >= 0 && z >= 0 && x < size.width() && y < size.height() && z < size.depth();
    }

    /** What belongs in this place, which must be covered. */
    public Shape.Cell cell(long pos) {
        return shape.cell(size, x(pos), y(pos), z(pos));
    }

    /** The side on which a block of a face looks out. */
    public Dir outward(long pos) {
        int x = x(pos), y = y(pos), z = z(pos);
        return x == 0 ? right.opposite() : x == size.width() - 1 ? right : y == 0 ? Dir.DOWN : y == size.height() - 1 ? Dir.UP
                : z == 0 ? control.dir : control.dir.opposite();
    }

    /** How high above the floor a block of the walls is: 0 for the lowest part of the inside, up to {@code steps} - 1. */
    public int step(long pos, int steps) {
        int inside = size.height() - 2, y = Math.max(0, Math.min(inside - 1, y(pos) - 1));
        return y * steps / inside;
    }

    /** True when both machines need some of the same places. */
    public boolean touches(Body b) {
        long p = at(0, 0, 0), q = at(size.width() - 1, size.height() - 1, size.depth() - 1);
        long r = b.at(0, 0, 0), s = b.at(b.size.width() - 1, b.size.height() - 1, b.size.depth() - 1);
        return meet(Pos.x(p), Pos.x(q), Pos.x(r), Pos.x(s)) && meet(Pos.y(p), Pos.y(q), Pos.y(r), Pos.y(s)) && meet(Pos.z(p), Pos.z(q), Pos.z(r), Pos.z(s));
    }

    private static boolean meet(int a, int b, int c, int d) {
        return Math.min(a, b) <= Math.max(c, d) && Math.min(c, d) <= Math.max(a, b);
    }

    // ---- What it is like ----

    public boolean complete() {
        return complete;
    }

    /** How many small machines it is worth, or how many blocks of space a tank has. 0 while it is not complete. */
    public int units() {
        return units;
    }

    /** How many layers, or columns of fuel, are full. */
    public int groups() {
        return groups;
    }

    public List<Port> ports() {
        return ports;
    }

    public boolean hasPort(boolean gives) {
        for (Port p : ports) if (p.gives() == gives) return true;
        return false;
    }

    public Fault fault() {
        return fault;
    }

    /** Where the first fault is, counted from the bottom. */
    public long faultAt() {
        return faultAt;
    }

    public Shape.Cell faultCell() {
        return faultCell;
    }

    /** How many blocks of the walls, or of a shaft, are not there. */
    public int missing() {
        return missing;
    }

    // ---- Putting it together ----

    /** Changes the size. Until the blocks fit again, the machine is not complete. */
    public void resize(Factory f, Shape.Size wanted) {
        Shape.Size now = shape.fit(wanted);
        if (now.equals(size)) return;
        size = now;
        f.recheck(this);
    }

    /** True when the block fits. Notes the fault otherwise. */
    private boolean fits(Factory f, Shape.Cell cell, long pos, Node n) {
        if (cell == Shape.Cell.CONTROL || cell == Shape.Cell.OUTSIDE) return true;
        Node owner = n instanceof Part p ? p.control : n instanceof Port p ? p.control() : null;
        Fault found;
        if (n instanceof Part p && p.cell == cell || n instanceof Port && cell == Shape.Cell.WALL
                || n != null && !cell.inner() && cell != Shape.Cell.OPEN && isWall(n.proto, cell)) {
            if (owner == null || owner == control) return true;
            found = Fault.SHARED;
        } else if (cell == Shape.Cell.OPEN || cell.inner() && cell != Shape.Cell.SHAFT) {
            if (n == null && f.outside.free(pos)) return true;
            found = Fault.WRONG;
        } else {
            found = n == null ? Fault.MISSING : Fault.WRONG;
            missing++;
        }
        if (fault == Fault.NONE) {
            fault = found;
            faultAt = pos;
            faultCell = cell;
        }
        return false;
    }

    /** Whether casing or glass of this kind may be here. Reactors need casing that holds radiation back. */
    public boolean isWall(Proto p, Shape.Cell cell) {
        return p.kind() == Proto.Kind.CASING && (shape != Shape.REACTOR || p.isShield()) || p.kind() == Proto.Kind.GLASS && cell == Shape.Cell.WALL;
    }

    /** Looks at all blocks again. Returns false when nothing has changed. */
    private boolean check(Factory f) {
        List<Part> nowParts = new ArrayList<>();
        List<Port> nowPorts = new ArrayList<>();
        int[] found = new int[shape.groups(size)], wanted = new int[found.length];
        fault = Fault.NONE;
        missing = 0;
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    Shape.Cell cell = shape.cell(size, x, y, z);
                    if (cell == Shape.Cell.OUTSIDE) continue;
                    int group = cell.inner() && cell != Shape.Cell.SHAFT ? shape.group(size, x, y, z) : -1;
                    if (group >= 0) wanted[group]++;
                    long pos = at(x, y, z);
                    Node n = f.at(pos);
                    if (!fits(f, cell, pos, n)) continue;
                    if (n instanceof Part p) {
                        nowParts.add(p);
                        if (group >= 0) found[group]++;
                    }
                    if (n instanceof Port p) nowPorts.add(p);
                }
            }
        }
        boolean[] full = new boolean[found.length];
        int fullParts = 0, fullGroups = 0;
        for (int i = 0; i < full.length; i++) {
            if (!(full[i] = found[i] == wanted[i])) continue;
            fullParts += found[i];
            fullGroups++;
        }
        int worth = fault == Fault.NONE ? shape.units(size, full, fullParts) : 0;
        if (fault == Fault.NONE && worth == 0) {
            fault = Fault.EMPTY;
            faultAt = control.pos;
        }
        boolean done = fault == Fault.NONE;
        nowPorts.sort((a, b) -> Long.compare(a.id, b.id));
        if (!done) {
            nowParts = List.of();
            nowPorts = List.of();
        }
        if (done == complete && worth == units && nowParts.equals(parts) && nowPorts.equals(ports)) return false;

        f.loosenFluids();
        List<Port> were = ports;
        letGo();
        parts = nowParts;
        ports = nowPorts;
        complete = done;
        units = worth;
        groups = done ? fullGroups : 0;
        for (Part p : parts) p.control = control;
        for (Port p : ports) p.join(control);
        for (Port p : were) if (p.control() == null) p.close();
        ((Big) control).reshaped();
        return true;
    }

    private void letGo() {
        for (Part p : parts) p.control = null;
        for (Port p : ports) p.join(null);
        parts = List.of();
        ports = List.of();
    }

    /** Lets all blocks go, because the control block is taken away. */
    public void end(Factory f) {
        f.loosenFluids();
        List<Port> were = ports;
        letGo();
        were.forEach(Port::close);
        complete = false;
        units = groups = 0;
    }

    /**
     * Checks these machines, and others that may now take the blocks they let go.
     *
     * @return the machines that changed
     */
    public static List<Body> update(Factory f, List<Body> todo, List<Body> all) {
        List<Body> queue = new ArrayList<>(todo), changed = new ArrayList<>();
        queue.sort((a, b) -> a.first != b.first ? a.first ? -1 : 1 : Long.compare(a.control.id, b.control.id));
        for (int i = 0; i < queue.size(); i++) {
            Body b = queue.get(i);
            b.first = false;
            boolean was = b.complete;
            if (!b.check(f)) continue;
            if (!changed.contains(b)) changed.add(b);
            if (!was) continue;
            for (Body o : all) if (o != b && !o.complete && o.touches(b) && !queue.subList(i + 1, queue.size()).contains(o)) queue.add(o);
        }
        return changed;
    }

    public void save(DataOutput out) throws IOException {
        out.writeByte(size.width());
        out.writeByte(size.height());
        out.writeByte(size.depth());
        out.writeBoolean(complete);
    }

    public void load(DataInput in) throws IOException {
        size = shape.fit(new Shape.Size(in.readByte(), in.readByte(), in.readByte()));
        first = in.readBoolean();
    }
}
