package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Moves one item at a time from the block behind it to the block in front of it. */
public final class Inserter extends Machine implements Filtered {
    /** One full swing there and back. */
    public static final int CYCLE = 1 << 20;
    public static final int HALF = CYCLE / 2;

    /** 0 above the source, {@link #HALF} above the target. */
    private int phase;
    private int held;
    /** Only this item is moved, unless it is 0. */
    private int filter;
    /** Set while nothing the inserter touches can have changed. */
    boolean asleep;
    /** While asleep: when to look again without being told. */
    private long alarm;

    private Node source, target;
    private Belt sourceBelt, targetBelt;
    private final Factory f;

    public Inserter(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
    }

    public int phase() {
        return phase;
    }

    /** On a client: takes over what the server says. */
    public void show(int held, int phase) {
        this.held = held;
        this.phase = phase;
    }

    /** On a client: swings on to the next stop, where the server will tell what happens. */
    public void swing() {
        if (held != 0) phase = phase > HALF ? HALF : Math.min(HALF, phase + proto.speed());
        else if (phase != 0) phase = phase + proto.speed() >= CYCLE ? 0 : phase + proto.speed();
    }

    public int held() {
        return held;
    }

    @Override
    public int filter() {
        return filter;
    }

    @Override
    public void setFilter(int item) {
        filter = item;
        asleep = false;
    }

    @Override
    public void link(Factory f) {
        long from = Pos.step(pos, dir, -proto.reach()), to = Pos.step(pos, dir, proto.reach());
        sourceBelt = f.belts.at(from);
        targetBelt = f.belts.at(to);
        source = sourceBelt == null ? f.partner(from, dir) : null;
        target = targetBelt == null ? f.partner(to, dir.opposite()) : null;
        asleep = false;
    }

    /** Inserters take fuel for themselves from other inserters. */
    @Override
    public int accepts(int item) {
        return burner == null ? 0 : burner.accepts(f, item);
    }

    @Override
    public void insert(int item, int n) {
        burner.insert(item, n);
        asleep = false;
        changed();
    }

    @Override
    public void tick(Factory f) {
        if (asleep && f.time() < alarm) return;
        asleep = false;
        if (phase == 0 && held == 0 && !pick()) return;
        if (phase == HALF && held != 0 && !drop()) return;

        phase += (int) ((long) proto.speed() * work(f) >> 16);
        if (held != 0 && phase >= HALF) {
            int over = phase - HALF;
            phase = HALF;
            if (drop()) phase += over;
        } else if (held == 0 && phase >= CYCLE) {
            int over = phase - CYCLE;
            phase = 0;
            if (pick()) phase = over;
        }
    }

    private boolean wanted(int item) {
        if (wantsFuel(item)) return true;
        if (filter != 0 && item != filter) return false;
        return targetBelt != null || target != null && target.accepts(item) > 0;
    }

    private boolean wantsFuel(int item) {
        return burner != null && burner.count == 0 && burner.accepts(f, item) > 0;
    }

    private boolean pick() {
        int item = 0;
        if (sourceBelt != null) {
            item = f.belts.take(sourceBelt, this::wanted);
        } else if (source != null) {
            item = source.offers(this::wanted);
            if (item != 0 && source.extract(item, 1) == 0) item = 0;
        }
        if (item == 0) {
            rest(Status.NO_INPUT);
            if (sourceBelt == null) sleep(source, target);
            return false;
        }
        if (wantsFuel(item)) {
            burner.insert(item, 1);
            return false;
        }
        held = item;
        f.watcher.inserterTurned(this);
        return true;
    }

    private boolean drop() {
        if (targetBelt != null) {
            if (f.belts.put(targetBelt, Belts.farLane(targetBelt, dir), held)) {
                held = 0;
                f.watcher.inserterTurned(this);
                return true;
            }
        } else if (target != null && target.accepts(held) > 0) {
            target.insert(held, 1);
            held = 0;
            f.watcher.inserterTurned(this);
            return true;
        }
        rest(Status.OUTPUT_FULL);
        if (targetBelt == null) sleep(target, null);
        return false;
    }

    /** Waits until one of these changes. */
    private void sleep(Node a, Node b) {
        asleep = true;
        alarm = a != null && a.silent() || b != null && b.silent() ? f.time() + LOOK : Long.MAX_VALUE;
        if (a != null && !a.silent()) a.sleep(this);
        if (b != null && !b.silent()) b.sleep(this);
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        super.drops(f, sink);
        if (held != 0) sink.accept(held, 1);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeInt(phase);
        saveItem(f, out, held);
        saveItem(f, out, filter);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        phase = in.readInt();
        held = loadItem(f, in);
        filter = loadItem(f, in);
    }
}
