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

/** Moves items from the block behind it to the block in front of it: one at a time, or a handful of the same kind. */
public final class Inserter extends Machine implements Filtered {
    /** One full swing there and back. */
    public static final int CYCLE = 1 << 20;
    public static final int HALF = CYCLE / 2;

    /** 0 above the source, {@link #HALF} above the target. */
    private int phase;
    private int held;
    /** How many of it. */
    private int count;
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
        count = held == 0 ? 0 : 1;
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

    public int count() {
        return count;
    }

    /** Only while there is enough to pick up and room for it. */
    @Override
    public long rate(Factory f) {
        return 20L * 60 * 1000 * proto.speed() * hand() / CYCLE;
    }

    /** Whether there is anything behind it that can hold items. */
    public boolean hasSource() {
        return source != null || sourceBelt != null;
    }

    /** The same for the place in front of it. */
    public boolean hasTarget() {
        return target != null || targetBelt != null;
    }

    /** How many items it can carry. */
    public int hand() {
        return Math.max(1, proto.supply());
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
        if (!f.circuits.enabled(this)) {
            status = Status.DISABLED;
            asleep = false;
            return;
        }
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

    /** How many of a wanted item to carry at once. */
    private int room(int item) {
        return target == null ? hand() : Math.min(hand(), target.accepts(item));
    }

    private boolean pick() {
        int item = 0, n = 0;
        if (sourceBelt != null) {
            item = f.belts.take(sourceBelt, this::wanted);
            n = 1;
        } else if (source != null) {
            item = source.offers(this::wanted);
            if (item != 0) n = source.extract(item, wantsFuel(item) ? 1 : room(item));
            if (n == 0) item = 0;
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
        if (sourceBelt != null) {
            // Whatever else is within reach right now.
            int same = item;
            for (int max = room(item); n < max && f.belts.take(sourceBelt, i -> i == same) != 0; ) n++;
        }
        held = item;
        count = n;
        f.watcher.inserterTurned(this);
        return true;
    }

    private boolean drop() {
        if (targetBelt != null) {
            while (count > 0 && f.belts.put(targetBelt, Belts.farLane(targetBelt, dir), held)) count--;
        } else if (target != null) {
            int n = Math.min(count, target.accepts(held));
            if (n > 0) target.insert(held, n);
            count -= Math.max(0, n);
        }
        if (count == 0) {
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
        if (held != 0) sink.accept(held, count);
    }

    @Override
    protected void follow(Node old) {
        filter = ((Inserter) old).filter;
        // The hand is filled below.
        held = ((Inserter) old).held;
    }

    @Override
    protected int put(Factory f, int item, int n) {
        if (item != held || count > 0) return super.put(f, item, n);
        return count = Math.min(n, hand());
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeInt(phase);
        saveItem(f, out, held);
        out.writeInt(count);
        saveItem(f, out, filter);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        phase = in.readInt();
        held = loadItem(f, in);
        count = version >= 5 ? in.readInt() : held == 0 ? 0 : 1;
        filter = loadItem(f, in);
    }
}
