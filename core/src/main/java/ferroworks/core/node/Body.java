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
        EMPTY,
        /** Joined machines without an input or output block, with too many of them, or of different kinds. */
        NO_INPUT, NO_OUTPUT, PORTS, MIXED,
        /** All blocks are there, but nobody has joined them yet. */
        APART
    }

    public final Shape shape;
    public final Node control;
    private final Dir right;
    private Shape.Size size;
    private boolean complete;
    private int units, groups;
    private List<Part> parts = List.of();
    private List<Port> ports = List.of();
    /** Only for {@link Shape#JOINED}: the machines that work together. */
    private List<Crafter> members = List.of();
    /** Whether a player has joined the blocks. After that, the machine goes on by itself whenever it is whole again. */
    private boolean joined;
    /** Furnace banks: more steel casing than firebrick. */
    private boolean steel;
    /**
     * Only for {@link Shape#JOINED}: how far the lowest corner is from the control block on each axis, 0 or -1. Until
     * the blocks have been complete once, it is where most of them fit.
     */
    private int cx, cy, cz;
    private boolean settled;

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
    public Body(Node control, Shape.Size size, int corner) {
        this(control);
        show(size, corner);
    }

    /** For clients, which are told how large it is and where the control block is among joined blocks. */
    public void show(Shape.Size size, int corner) {
        this.size = size;
        settled = true;
        setCorner(corner);
    }

    // ---- Where things are ----

    public Shape.Size size() {
        return size;
    }

    /** The place in the world of a cell, see {@link Shape}. The control block is on the front, and the machine lies behind it. */
    public long at(int x, int y, int z) {
        return at(control.pos, control.dir, size, x, y, z);
    }

    /** The same for a machine of this size that nobody has built yet. */
    public static long at(long control, Dir front, Shape.Size size, int x, int y, int z) {
        int across = x - size.width() / 2;
        Dir right = front.right();
        return Pos.add(control, right.dx * across - front.dx * z, y, right.dz * across - front.dz * z);
    }

    /** Which of the eight places the control block has among joined blocks, as three bits. */
    public int corner() {
        return -cx | -cy << 1 | -cz << 2;
    }

    private void setCorner(int bits) {
        cx = -(bits & 1);
        cy = -(bits >> 1 & 1);
        cz = -(bits >> 2 & 1);
    }

    /** Joined blocks as seen from the control block: 1 or -1 for how they go on to its right, upwards and behind it. 0 for other machines. */
    public int[] reach() {
        if (shape != Shape.JOINED || !settled) return new int[3];
        int ex = 2 * cx + 1, ez = 2 * cz + 1;
        return new int[] {ex * right.dx + ez * right.dz, 2 * cy + 1, -ex * control.dir.dx - ez * control.dir.dz};
    }

    /** The opposite, for a copy of joined blocks. */
    public void setReach(Factory f, int across, int up, int back) {
        if (shape != Shape.JOINED || complete || across == 0) return;
        cx = (across * right.dx - back * control.dir.dx - 1) / 2;
        cy = (up - 1) / 2;
        cz = (across * right.dz - back * control.dir.dz - 1) / 2;
        settled = true;
        f.recheck(this);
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
        List<Dir> sides = outwards(pos);
        return sides.isEmpty() ? control.dir : sides.get(0);
    }

    /** Every side on which this block of the shell looks out. A corner looks out on three sides. */
    public List<Dir> outwards(long pos) {
        int x = x(pos), y = y(pos), z = z(pos);
        List<Dir> sides = new ArrayList<>();
        if (x == 0) sides.add(right.opposite());
        if (x == size.width() - 1) sides.add(right);
        if (y == 0) sides.add(Dir.DOWN);
        if (y == size.height() - 1) sides.add(Dir.UP);
        if (z == 0) sides.add(control.dir);
        if (z == size.depth() - 1) sides.add(control.dir.opposite());
        return sides;
    }

    /** How high above the floor a block of the walls is: 0 for the lowest part of the inside, up to {@code steps} - 1. */
    public int step(long pos, int steps) {
        int inside = size.height() - 2, y = Math.max(0, Math.min(inside - 1, y(pos) - 1));
        return y * steps / inside;
    }

    /** True when both machines need some of the same places. */
    public boolean touches(Body b) {
        long p = end(false), q = end(true), r = b.end(false), s = b.end(true);
        return meet(Pos.x(p), Pos.x(q), Pos.x(r), Pos.x(s)) && meet(Pos.y(p), Pos.y(q), Pos.y(r), Pos.y(s)) && meet(Pos.z(p), Pos.z(q), Pos.z(r), Pos.z(s));
    }

    /** One of two opposite corners. */
    private long end(boolean far) {
        return far ? at(size.width() - 1, size.height() - 1, size.depth() - 1) : at(0, 0, 0);
    }

    private static boolean meet(int a, int b, int c, int d) {
        return Math.min(a, b) <= Math.max(c, d) && Math.min(c, d) <= Math.max(a, b);
    }

    /** Whether the block in this place came together with the control block, see {@link Shape#isWhole}. */
    public boolean brought(long pos) {
        return shape.isWhole() && covers(pos) && shape.brings(cell(pos));
    }

    /** All places of such blocks. */
    public List<Long> brought() {
        List<Long> all = new ArrayList<>();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) if (shape.brings(shape.cell(size, x, y, z))) all.add(at(x, y, z));
            }
        }
        return all;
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

    public List<Crafter> members() {
        return members;
    }

    /** Always true: larger machines no longer wait to be joined. */
    public boolean joined() {
        return true;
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

    /** How many blocks of the walls, or of a shaft or belt, are not there. */
    public int missing() {
        return missing;
    }


    /** One cell that keeps the machine from forming, for the hologram and the inspector. */
    public record Gap(long pos, Shape.Cell cell, Fault fault) {}

    /**
     * Every cell that is missing, wrong or shared. Empty when the machine is complete.
     * Does not change the machine.
     */
    public List<Gap> gaps(Factory f) {
        List<Gap> found = new ArrayList<>();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    Shape.Cell cell = shape.cell(size, x, y, z);
                    if (cell == Shape.Cell.OUTSIDE || cell == Shape.Cell.CONTROL) continue;
                    long pos = at(x, y, z);
                    Node n = f.at(pos);
                    Fault before = fault;
                    long at = faultAt;
                    Shape.Cell was = faultCell;
                    int miss = missing;
                    fault = Fault.NONE;
                    boolean ok = fits(f, cell, pos, n);
                    Fault seen = fault;
                    fault = before;
                    faultAt = at;
                    faultCell = was;
                    missing = miss;
                    if (!ok) found.add(new Gap(pos, cell, seen));
                }
            }
        }
        return found;
    }

    // ---- Putting it together ----

    /** Kept for copies and old callers. Machines form by themselves, so this no longer decides anything. */
    public void join(boolean now) {
        joined = true;
    }

    /**
     * Forgets which blocks were joined around the control block when more of them fit somewhere else by now. Otherwise
     * a machine that was taken apart could not be built again on another side.
     */
    public void settle(Factory f) {
        return;
    }

    private void settleOld(Factory f) {
        if (shape != Shape.JOINED || !settled || complete) return;
        int old = corner(), most = fitting(f, old), best = old;
        for (int i = 0; i < 8; i++) {
            int fit = fitting(f, i);
            if (fit <= most) continue;
            best = i;
            most = fit;
        }
        setCorner(old);
        if (best == old) return;
        settled = joined = false;
        f.recheck(this);
    }

    /** Changes the size. The machine forms again by itself once the blocks of the new size are there. */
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
        if (n instanceof Part p && p.cell == cell || n instanceof Port && (cell == Shape.Cell.WALL || cell == Shape.Cell.EDGE)
                || n != null && !cell.inner() && cell != Shape.Cell.OPEN && isWall(n.proto, cell)) {
            if (owner == null || owner == control) return true;
            found = Fault.SHARED;
        } else if (cell == Shape.Cell.OPEN || cell.inner() && !shape.needs(cell)) {
            if (n == null && f.outside.free(pos)) return true;
            found = Fault.WRONG;
        } else {
            found = n == null ? Fault.MISSING : Fault.WRONG;
            missing++;
        }
        note(found, pos, cell);
        return false;
    }

    /** Only the first fault counts. */
    private void note(Fault found, long pos, Shape.Cell cell) {
        if (fault != Fault.NONE) return;
        fault = found;
        faultAt = pos;
        faultCell = cell;
    }

    /** Whether casing or glass of this kind may be here. Reactors need casing that holds radiation back. */
    public boolean isWall(Proto p, Shape.Cell cell) {
        if (p.kind() == Proto.Kind.FRAME) return cell == Shape.Cell.EDGE || cell == Shape.Cell.WALL;
        return p.kind() == Proto.Kind.CASING && (shape != Shape.REACTOR || p.isShield()) || p.kind() == Proto.Kind.GLASS && cell == Shape.Cell.WALL;
    }

    /** True when a furnace bank is built of steel casing, and so works like steel furnaces. */
    public boolean steel() {
        return steel;
    }

    /** True for a block that is a part of another machine. */
    private boolean isTaken(Node n) {
        Node owner = n instanceof Crafter c ? c.master() : n instanceof Port p ? p.control() : null;
        return owner != null && owner != n && owner != control;
    }

    /** How many of the eight blocks from this corner on could be joined. */
    private int fitting(Factory f, int corner) {
        setCorner(corner);
        int machines = 0, in = 0, out = 0;
        for (int i = 0; i < 8; i++) {
            Node n = f.at(at(i & 1, i >> 1 & 1, i >> 2));
            if (isTaken(n)) continue;
            if (n instanceof Crafter c && c.canJoin((Crafter) control)) machines++;
            else if (n instanceof Port p && p.gives()) out++;
            else if (n instanceof Port) in++;
        }
        return Math.min(machines, Shape.MEMBERS) + Math.min(in, 1) + Math.min(out, 1);
    }

    /** Control blocks around this one that also look for blocks to join. */
    private List<Long> rivals(Factory f) {
        List<Long> found = new ArrayList<>();
        for (int x = -3; x <= 3; x++) {
            for (int y = -3; y <= 3; y++) {
                for (int z = -3; z <= 3; z++) {
                    if (f.at(Pos.add(control.pos, x, y, z)) instanceof Big b && b != control && b.body() != null && b.body().shape == shape && !b.body().complete) {
                        found.add(b.body().control.pos);
                    }
                }
            }
        }
        return found;
    }

    /**
     * How good it would be to build from this corner on. In a row of such machines several places may fit. Blocks that
     * another control block could use count less then, and so do those that were placed long before or after this one.
     * Where nothing stands yet, the best place is upwards and behind the control block.
     */
    private int appeal(Factory f, int corner, List<Long> rivals) {
        int n = 10_000_000 * fitting(f, corner);
        for (int i = 0; i < 8; i++) {
            long pos = at(i & 1, i >> 1 & 1, i >> 2);
            Node there = f.at(pos);
            if (there == null && f.outside.free(pos)) n += 1_000_000;
            if (there != null) n -= 10 * (int) Math.min(999, Math.abs(there.id - control.id));
            for (long r : rivals) {
                if (Math.abs(Pos.x(r) - Pos.x(pos)) > 1 || Math.abs(Pos.y(r) - Pos.y(pos)) > 1 || Math.abs(Pos.z(r) - Pos.z(pos)) > 1) continue;
                n -= 100_000;
                break;
            }
        }
        return n + (cy == 0 ? 4 : 0) + (2 * cx + 1) * -control.dir.dx + (2 * cz + 1) * -control.dir.dz;
    }

    /** Looks for five equal machines, an input block and an output block around the control block. */
    private void gather(Factory f, List<Crafter> machines, List<Port> ports) {
        if (!settled) {
            List<Long> rivals = rivals(f);
            int best = 0, most = Integer.MIN_VALUE;
            for (int i = 0; i < 8; i++) {
                int fit = appeal(f, i, rivals);
                if (fit <= most) continue;
                best = i;
                most = fit;
            }
            setCorner(best);
        }
        long gap = control.pos, extra = control.pos;
        int in = 0, out = 0;
        for (int i = 0; i < 8; i++) {
            long pos = at(i & 1, i >> 1 & 1, i >> 2);
            Node n = f.at(pos);
            if (n == control) continue;
            if (isTaken(n)) note(Fault.SHARED, pos, Shape.Cell.MEMBER);
            if (n == null && f.outside.free(pos)) {
                if (gap == control.pos) gap = pos;
            } else if (n instanceof Port p) {
                ports.add(p);
                if ((p.gives() ? ++out : ++in) > 1) extra = pos;
            } else if (n instanceof Crafter c && c.canJoin((Crafter) control)) {
                machines.add(c);
            } else {
                note(Fault.WRONG, pos, Shape.Cell.MEMBER);
            }
        }
        if (extra != control.pos) note(Fault.PORTS, extra, Shape.Cell.MEMBER);
        // Without a gap, one of the machines has to make room.
        if (in == 0) note(Fault.NO_INPUT, gap, Shape.Cell.MEMBER);
        if (out == 0) note(Fault.NO_OUTPUT, gap, Shape.Cell.MEMBER);
        missing = Shape.MEMBERS - machines.size();
        if (missing > 0) note(Fault.MISSING, gap, Shape.Cell.MEMBER);
        machines.sort((a, b) -> Long.compare(a.id, b.id));
        for (Crafter m : machines) {
            // Whoever is outnumbered is the odd one out.
            long same = machines.stream().filter(o -> o.proto == m.proto).count();
            if (same * 2 < machines.size()) note(Fault.MIXED, m.pos, Shape.Cell.MEMBER);
        }
    }

    /** Looks at all blocks again. Returns false when nothing has changed. */
    private boolean check(Factory f) {
        List<Part> nowParts = new ArrayList<>();
        List<Port> nowPorts = new ArrayList<>();
        List<Crafter> nowMembers = new ArrayList<>();
        fault = Fault.NONE;
        missing = 0;
        boolean[] full = {};
        int fullParts = 0;
        full = new boolean[shape.groups(size)];
        fullParts = look(f, nowParts, nowPorts, full);
        int fullGroups = 0;
        for (boolean b : full) if (b) fullGroups++;
        int worth = fault == Fault.NONE ? shape.units(size, full, fullParts) : 0;
        if (fault == Fault.NONE && worth == 0) note(Fault.EMPTY, control.pos, faultCell);
        boolean done = fault == Fault.NONE;
        settled |= done;
        nowPorts.sort((a, b) -> Long.compare(a.id, b.id));
        if (!done) {
            nowParts = List.of();
            nowPorts = List.of();
            nowMembers = List.of();
            worth = 0;
        }
        if (done == complete && worth == units && nowParts.equals(parts) && nowPorts.equals(ports) && nowMembers.equals(members)) return false;

        f.loosenFluids();
        List<Port> were = ports;
        letGo();
        parts = nowParts;
        ports = nowPorts;
        members = nowMembers;
        complete = done;
        units = worth;
        groups = done ? fullGroups : 0;
        for (Part p : parts) p.control = control;
        for (Port p : ports) p.join(control);
        for (Crafter m : members) m.serve((Crafter) control);
        for (Port p : were) if (p.control() == null) p.close();
        ((Big) control).reshaped();
        return true;
    }

    /**
     * Looks at every cell of a box.
     *
     * @param full gets which groups are full
     * @return how many parts these groups have together
     */
    private int look(Factory f, List<Part> nowParts, List<Port> nowPorts, boolean[] full) {
        int[] found = new int[full.length], wanted = new int[full.length];
        int steelCasings = 0, brickCasings = 0;
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    Shape.Cell cell = shape.cell(size, x, y, z);
                    if (cell == Shape.Cell.OUTSIDE) continue;
                    int group = cell.inner() && !shape.needs(cell) ? shape.group(size, x, y, z) : -1;
                    if (group >= 0) wanted[group]++;
                    long pos = at(x, y, z);
                    Node n = f.at(pos);
                    if (!fits(f, cell, pos, n)) continue;
                    if (n instanceof Part p) {
                        nowParts.add(p);
                        if (group >= 0) found[group]++;
                    }
                    if (n instanceof Port p) nowPorts.add(p);
                    if (n instanceof Part p && p.proto.name().equals("steel_casing")) steelCasings++;
                    if (n instanceof Part p && p.proto.name().equals("firebrick_casing")) brickCasings++;
                }
            }
        }
        steel = steelCasings > brickCasings;
        int fullParts = 0;
        for (int i = 0; i < full.length; i++) if (full[i] = found[i] == wanted[i]) fullParts += found[i];
        return fullParts;
    }

    private void letGo() {
        for (Part p : parts) p.control = null;
        for (Port p : ports) p.join(null);
        for (Crafter m : members) m.serve(null);
        parts = List.of();
        ports = List.of();
        members = List.of();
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
        out.writeBoolean(joined);
        if (shape == Shape.JOINED) out.writeByte(settled ? corner() : -1);
    }

    public void load(DataInput in, int version) throws IOException {
        size = shape.fit(new Shape.Size(in.readByte(), in.readByte(), in.readByte()));
        first = in.readBoolean();
        // Before that, blocks came together by themselves.
        joined = version < 9 || in.readBoolean();
        if (shape != Shape.JOINED) return;
        int corner = in.readByte();
        settled = corner >= 0;
        if (settled) setCorner(corner);
    }
}
