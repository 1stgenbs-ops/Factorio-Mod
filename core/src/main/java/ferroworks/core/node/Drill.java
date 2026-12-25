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

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Arrays;

/**
 * Mines the deposit cells below it in turn and drops the ore in front. Uranium ore takes twice as long and a unit of
 * sulfuric acid for each piece, which electric drills take from a pipe at one of their other sides.
 */
public final class Drill extends Machine {
    /** How far below the machine deposits are found. */
    private static final int DEPTH = 3;
    private static final long NEEDED = 1000L * 1000 * FULL;
    private static final long ACID = FluidNode.UNIT;

    private long[] cells;
    private int next;
    private long progress;
    /** Mined item that waits for room, or 0. */
    private int held;
    /** How many more of it cards and research have added. */
    private int more;
    private Node target;
    private Belt belt;
    /** When to try again to hand the item over to something outside of the factory. */
    private long retry;
    private final Factory f;
    /** Shut unless there is uranium below. */
    private final Box[] boxes;

    public Drill(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        boxes = burner != null ? Box.NONE : new Box[]{Box.of(this, Box.Flow.IN, 100 * ACID, Box.CLOSED, Dir.EAST, Dir.SOUTH, Dir.WEST)};
    }

    @Override
    public Box[] boxes() {
        return boxes;
    }

    private boolean isUranium(long cell) {
        return f.deposits.at(cell).item() == f.catalog.uranium;
    }

    /** True when it stands over uranium and has a pipe for the acid. */
    public boolean needsAcid() {
        return boxes.length > 0 && boxes[0].only() != Box.CLOSED;
    }

    /** Turns to the next cell that it can mine now. Returns false when all that is left is uranium and there is no acid. */
    private boolean aim() {
        for (int i = 0; i < cells.length; i++) {
            if (next >= cells.length) next = 0;
            if (!isUranium(cells[next]) || needsAcid() && boxes[0].segment.amount >= ACID) return true;
            next++;
        }
        return false;
    }

    /** Where the ore comes out: in front of the machine. */
    public long outputPos() {
        return Pos.step(pos, dir);
    }

    @Override
    public void link(Factory f) {
        belt = f.belts.at(outputPos());
        target = belt == null ? f.partner(outputPos(), dir.opposite()) : null;
        retry = 0;
        if (cells == null) survey(f);
        int acid = Box.CLOSED;
        for (long c : cells) if (isUranium(c)) acid = f.catalog.fluids.id("sulfuric_acid");
        if (boxes.length == 0 || acid == boxes[0].only()) return;
        f.loosenFluids();
        boxes[0].use(acid);
        f.watcher.portsChanged(this);
    }

    private void survey(Factory f) {
        int b = proto.reach();
        long[] found = new long[(1 + 2 * b) * (1 + 2 * b) * DEPTH];
        int n = 0;
        for (int y = -1; y >= -DEPTH; y--) {
            for (int z = -b; z <= b; z++) {
                for (int x = -b; x <= b; x++) {
                    long p = Pos.add(pos, x, y, z);
                    if (f.deposits.amount(p) == 0) continue;
                    int item = f.deposits.at(p).item();
                    if (item != f.catalog.oil && (item != f.catalog.uranium || burner == null)) found[n++] = p;
                }
            }
        }
        cells = Arrays.copyOf(found, n);
        next = n == 0 ? 0 : next % n;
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
        long made = 60L * proto.speed() * cardSpeed() / 1000 * (1000 + allExtra()) / 1000;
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

    @Override
    public void tick(Factory f) {
        if (held != 0 && !deliver(f)) {
            rest(Status.OUTPUT_FULL);
            return;
        }
        if (cells == null) survey(f);
        if (cells.length == 0) {
            rest(Status.NO_RESOURCES);
            return;
        }
        if (!aim()) {
            rest(Status.NO_INPUT);
            return;
        }
        progress += (long) work(f) * proto.speed() * cardSpeed() / 20;
        while (aim()) {
            long cell = cells[next];
            boolean uranium = isUranium(cell);
            long needed = uranium ? 2 * NEEDED : NEEDED;
            if (progress < needed) return;
            progress -= needed;
            if (uranium) boxes[0].segment.drain(ACID);
            held = f.deposits.mine(cell);
            if (held == 0 || f.deposits.amount(cell) == 0) survey(f);
            else next++;
            more = held == 0 ? 0 : extra(allExtra());
            if (held != 0 && !deliver(f)) {
                progress = 0;
                return;
            }
            if (cells.length == 0) return;
        }
    }

    /** Hands over what it holds. Returns true when nothing is left. */
    private boolean deliver(Factory f) {
        while (handOver(f)) {
            if (more == 0) {
                held = 0;
                return true;
            }
            more--;
        }
        return false;
    }

    private boolean handOver(Factory f) {
        if (belt != null) {
            if (!f.belts.put(belt, Belts.nearLane(belt, dir), held)) return false;
        } else if (f.time() >= retry && target != null && target.accepts(held) > 0) {
            target.insert(held, 1);
        } else {
            if (f.time() >= retry && target != null && target.silent()) retry = f.time() + LOOK;
            return false;
        }
        return true;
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
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        next = in.readInt();
        progress = in.readLong();
        held = loadItem(f, in);
        if (version >= 5) more = in.readInt();
        if (version >= 6) Box.load(f, boxes, in);
    }
}
