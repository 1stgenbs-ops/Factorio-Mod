package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Stack;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Ways;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Mines the deposit cells below it, the farthest ones first, and drops the ore in front. Uranium ore takes twice as
 * long and a unit of sulfuric acid for each piece, which electric drills take from a pipe at one of their other sides.
 * A big one mines below its middle and drops the ore in front of its output blocks.
 */
public final class Drill extends Machine implements Big {
    /** How many blocks may lie between the machine and a deposit. */
    public static final int GAP = 15;
    /** How far below the machine it looks: past the gap and through all three layers of a deposit. */
    private static final int DEPTH = GAP + 3;
    private static final long NEEDED = 1000L * 1000 * FULL;
    private static final long ACID = FluidNode.UNIT;

    /** What it can mine, in this order. */
    private long[] cells;
    private int next;
    private long progress;
    /** Mined item that waits for room, or 0. */
    private int held;
    /** How many more of it cards and research have added. */
    private int more;
    private Outlet[] outlets = {};
    /** The outlet that comes next. */
    private int turn;
    private final Factory f;
    /** Shut unless there is uranium below. */
    private final Box[] boxes;
    /** Where the acid comes in. */
    private Box[] acid;
    /** Only for big ones. */
    private final Body body;

    /** A place where ore comes out, and what is there. */
    private static final class Outlet {
        final long pos;
        final Dir dir;
        /** The output block that it belongs to, or null. */
        final Port port;
        Node target;
        Belt belt;
        /** When to try again to hand an item over to something outside of the factory. */
        long retry;

        Outlet(long from, Dir dir, Port port) {
            pos = Pos.step(from, dir);
            this.dir = dir;
            this.port = port;
        }
    }

    public Drill(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        body = proto.shape() == null ? null : new Body(this);
        boxes = acid = burner != null || body != null ? Box.NONE : new Box[]{Box.of(this, Box.Flow.IN, 100 * ACID, Box.CLOSED, Dir.EAST, Dir.SOUTH, Dir.WEST)};
        if (body == null) outlets = new Outlet[]{new Outlet(pos, dir, null)};
        tune();
    }

    // ---- Big ones ----

    @Override
    public Body body() {
        return body;
    }

    @Override
    public void reshaped() {
        outlets = body.ports().stream().filter(Port::gives).map(p -> new Outlet(p.pos, body.outward(p.pos), p)).toArray(Outlet[]::new);
        turn = 0;
        tune();
        openPorts();
        for (Outlet o : outlets) look(o);
        changed();
    }

    /** Something was placed or taken away in front of an output block. */
    @Override
    public void beside(Port p) {
        for (Outlet o : outlets) if (o.port == p) look(o);
    }

    @Override
    public boolean shut() {
        return body != null;
    }

    @Override
    protected int cardMachines() {
        return body == null ? 1 : body.units();
    }

    /** Lets acid in when there is uranium below. */
    private void openPorts() {
        int fluid = uranium() ? f.catalog.fluids.id("sulfuric_acid") : Box.CLOSED;
        for (Port p : body.ports()) p.open(p.gives() ? Box.CLOSED : fluid);
        acid = fluid == Box.CLOSED ? Box.NONE : Ways.of(body.ports(), false, fluid);
        f.watcher.portsChanged(this);
    }

    /** The block above the middle of what it mines. */
    private long middle() {
        return body == null ? pos : Pos.step(pos, dir, -(body.size().depth() / 2));
    }

    // ---- What is around it ----

    @Override
    public Box[] boxes() {
        return boxes;
    }

    /** A cell whose deposit is gone counts as ordinary ore. Mining it gives nothing, and then the drill looks at the ground again. */
    private boolean isUranium(long cell) {
        Stack s = f.deposits.at(cell);
        return s != null && s.item() == f.catalog.uranium;
    }

    private boolean uranium() {
        if (cells == null) survey(f);
        for (long c : cells) if (isUranium(c)) return true;
        return false;
    }

    /** True when it stands over uranium and has a pipe for the acid. */
    public boolean needsAcid() {
        return acid.length > 0 && acid[0].only() != Box.CLOSED;
    }

    /** Turns to the first cell that it can mine now. Returns false when all that is left is uranium and there is no acid. */
    private boolean aim() {
        for (next = 0; next < cells.length; next++) {
            if (!isUranium(cells[next]) || needsAcid() && Ways.hold(acid, ACID)) return true;
        }
        next = 0;
        return false;
    }

    /** Where the ore of a small drill comes out: in front of the machine. */
    public long outputPos() {
        return Pos.step(pos, dir);
    }

    private void look(Outlet o) {
        o.belt = f.belts.at(o.pos);
        // The output blocks of a big one are above the ground, so ore may fall down to a belt.
        long below = Pos.add(o.pos, 0, -1, 0);
        if (o.belt == null && o.port != null && o.dir.dy == 0 && f.at(o.pos) == null && f.outside.free(o.pos)) o.belt = f.belts.at(below);
        o.target = o.belt == null ? f.partner(o.pos, o.dir.opposite()) : null;
        o.retry = 0;
    }

    @Override
    public void link(Factory f) {
        for (Outlet o : outlets) look(o);
        boolean uranium = uranium();
        if (body != null) {
            if (uranium == needsAcid() || !body.hasPort(false)) return;
            f.loosenFluids();
            openPorts();
            return;
        }
        int fluid = uranium ? f.catalog.fluids.id("sulfuric_acid") : Box.CLOSED;
        if (boxes.length == 0 || fluid == boxes[0].only()) return;
        f.loosenFluids();
        boxes[0].use(fluid);
        f.watcher.portsChanged(this);
    }

    private void survey(Factory f) {
        int b = proto.reach();
        long middle = middle();
        List<Long> found = new ArrayList<>();
        for (int y = -1; y >= -DEPTH; y--) {
            for (int z = -b; z <= b; z++) {
                for (int x = -b; x <= b; x++) {
                    long p = Pos.add(middle, x, y, z);
                    if (f.deposits.amount(p) == 0) continue;
                    int item = f.deposits.at(p).item();
                    if (item != f.catalog.oil && (item != f.catalog.uranium || burner == null)) found.add(p);
                }
            }
        }
        // From the rim to the middle and from the bottom to the top, so that a field shrinks towards its drill.
        found.sort(Comparator.comparingInt((Long p) -> -aside(middle, p)).thenComparingInt(Pos::y));
        cells = found.stream().mapToLong(Long::longValue).toArray();
        next = 0;
    }

    /** The square of how far to the side of the middle a cell lies. */
    private static int aside(long middle, long p) {
        int x = Pos.x(p) - Pos.x(middle), z = Pos.z(p) - Pos.z(middle);
        return x * x + z * z;
    }

    /** Looks at the ground again, after deposits have changed. */
    public void resurvey() {
        cells = null;
    }

    public int cellCount() {
        return cells == null ? 0 : cells.length;
    }

    /** The ore that comes next, or 0. */
    public int ore() {
        Stack s = cells == null || cells.length == 0 ? null : f.deposits.at(cells[next % cells.length]);
        return s == null ? 0 : s.item();
    }

    @Override
    public long rate(Factory f) {
        if (ore() == 0) return 0;
        long made = 60L * proto.speed() * cardMachines() * cardSpeed() / 1000 * (1000 + allExtra()) / 1000;
        return ore() == f.catalog.uranium ? made / 2 : made;
    }

    /** Extra ore from cards and research, in thousandths. */
    private int allExtra() {
        return cardExtra() + 10 * f.research.miningBonus();
    }

    /** How much ore the cells below still hold. */
    public long left(Factory f) {
        if (cells == null) survey(f);
        long sum = 0;
        for (long c : cells) sum += f.deposits.amount(c);
        return sum;
    }

    @Override
    public int accepts(int item) {
        return burner == null ? 0 : burner.accepts(f, item);
    }

    @Override
    public void insert(int item, int n) {
        burner.insert(item, n);
        changed();
    }

    /** Inserters may take ore out of the output blocks of a big one. */
    @Override
    public int offers(IntPredicate wanted) {
        return body != null && held != 0 && wanted.test(held) ? held : 0;
    }

    @Override
    public int extract(int item, int max) {
        if (body == null || held == 0 || item != held || max == 0) return 0;
        int n = Math.min(max, 1 + more);
        more -= n;
        if (more >= 0) return n;
        held = more = 0;
        return n;
    }

    @Override
    public void tick(Factory f) {
        if (!f.circuits.enabled(this)) {
            rest(Status.DISABLED);
            return;
        }
        if (body != null && !body.complete()) {
            rest(Status.INCOMPLETE);
            return;
        }
        if (held != 0 && !deliver(f)) {
            rest(outlets.length == 0 ? Status.NO_OUTPUT_BLOCK : Status.OUTPUT_FULL);
            return;
        }
        if (cells == null) survey(f);
        if (cells.length == 0) {
            rest(Status.NO_RESOURCES);
            return;
        }
        if (!aim()) {
            rest(body == null || body.hasPort(false) ? Status.NO_INPUT : Status.NO_INPUT_BLOCK);
            return;
        }
        progress += (long) work(f) * proto.speed() * cardMachines() * cardSpeed() / 20;
        while (aim()) {
            long cell = cells[next];
            boolean uranium = isUranium(cell);
            long needed = uranium ? 2 * NEEDED : NEEDED;
            if (progress < needed) return;
            progress -= needed;
            held = f.deposits.mine(cell);
            if (held == 0 || f.deposits.amount(cell) == 0) survey(f);
            if (held == 0) {
                // Someone else took the last of it. The work goes into the next cell.
                progress += needed;
                continue;
            }
            if (uranium) Ways.drain(acid, ACID);
            more = extra(allExtra());
            if (!deliver(f)) {
                progress = 0;
                changed();
                return;
            }
        }
    }

    /** Hands over what it holds. Returns true when nothing is left. */
    private boolean deliver(Factory f) {
        while (handOver()) {
            if (more == 0) {
                held = 0;
                return true;
            }
            more--;
        }
        return false;
    }

    /** Hands one item to the next outlet that has room for it. */
    private boolean handOver() {
        for (int i = 0; i < outlets.length; i++) {
            Outlet o = outlets[turn];
            turn = (turn + 1) % outlets.length;
            if ((o.port == null || o.port.passes(held)) && handOver(o)) return true;
        }
        return false;
    }

    private boolean handOver(Outlet o) {
        if (o.belt != null) return f.belts.put(o.belt, Belts.nearLane(o.belt, o.dir), held);
        if (f.time() < o.retry || o.target == null) return false;
        if (o.target.accepts(held) > 0) {
            o.target.insert(held, 1);
            return true;
        }
        if (o.target.silent()) o.retry = f.time() + LOOK;
        return false;
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        super.drops(f, sink);
        if (held != 0) sink.accept(held, 1 + more);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeInt(next);
        out.writeLong(progress);
        saveItem(f, out, held);
        out.writeInt(more);
        Box.save(f, boxes, out);
        if (body == null) return;
        body.save(out);
        out.writeInt(turn);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        next = in.readInt();
        progress = in.readLong();
        held = loadItem(f, in);
        if (version >= 5) more = in.readInt();
        if (version >= 6) Box.load(f, boxes, in);
        if (body == null) return;
        body.load(in, version);
        turn = in.readInt();
    }
}
