package ferroworks.core.swarm;

import ferroworks.core.node.Node;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

/**
 * Dirt in the air, counted per {@link Cell}. Machines make it while they work, it drifts to the neighbours,
 * and the ground takes some of it away. It needs no blocks, so it also crosses land that is not loaded.
 */
public final class Pollution {
    /** Parts of one unit. With this number, thousandths per minute are the same as parts per second. */
    public static final long UNIT = 60_000;
    private static final int SECOND = 20;
    /** A cell shares with its neighbours above this, a fiftieth to each. */
    private static final long SPREADS_FROM = 15 * UNIT, SHARE = 50;

    /** How well the ground of a cell cleans the air, in thousandths of a unit per minute. */
    public interface Ground {
        int absorbs(long cell);
    }

    private static final class Air {
        long amount, coming;
        /** Taken away each second, or -1 while not known. */
        int absorbs = -1;
    }

    public Ground ground = cell -> 1_100;
    /** Told about each cell when pollution first reaches it. */
    public LongConsumer reached = cell -> {};

    private final Map<Long, Air> cells = new HashMap<>();
    /** What machines gave off during the last second and during this one. */
    private Map<Long, Long> sources = new HashMap<>(), counting = new HashMap<>();
    private long produced;

    /** In parts of a {@link #UNIT}. */
    public long at(long cell) {
        Air a = cells.get(cell);
        return a == null ? 0 : a.amount;
    }

    public int size() {
        return cells.size();
    }

    /** Where machines make pollution at the moment, and how much per second. */
    public Map<Long, Long> sources() {
        return Collections.unmodifiableMap(sources);
    }

    public void add(long cell, long amount) {
        Air a = cells.get(cell);
        if (a == null) {
            cells.put(cell, a = new Air());
            reached.accept(cell);
        }
        a.amount += amount;
    }

    /** Takes up to this much out of a cell and returns how much there was. */
    public long take(long cell, long most) {
        Air a = cells.get(cell);
        if (a == null) return 0;
        long got = Math.min(a.amount, most);
        a.amount -= got;
        return got;
    }

    /** Everything made since the last call. */
    public long takeProduced() {
        long p = produced;
        produced = 0;
        return p;
    }

    /** Looks at every machine once a second, a twentieth of them in each tick. */
    public void tick(List<Node> nodes, long time) {
        for (int i = (int) (time % SECOND), n = nodes.size(); i < n; i += SECOND) {
            Node m = nodes.get(i);
            if (m.proto.pollution() == 0 || m.status != Node.Status.WORKING && m.status != Node.Status.LOW_POWER) continue;
            counting.merge(Cell.at(m.pos), (long) m.proto.pollution(), Long::sum);
        }
        if (time % SECOND != SECOND - 1) return;
        Map<Long, Long> old = sources;
        sources = counting;
        counting = old;
        counting.clear();
        sources.forEach((cell, amount) -> {
            add(cell, amount);
            produced += amount;
        });
        drift();
    }

    private void drift() {
        // First what every cell gives, then what it gets, so that the order of the cells does not matter.
        Map<Long, Long> fresh = new HashMap<>();
        for (Map.Entry<Long, Air> e : cells.entrySet()) {
            Air a = e.getValue();
            if (a.amount < SPREADS_FROM) continue;
            long share = a.amount / SHARE;
            a.coming -= share * 4;
            int x = Cell.x(e.getKey()), z = Cell.z(e.getKey());
            for (int i = 0; i < 4; i++) {
                long next = Cell.of(x + FlowField.DX[i], z + FlowField.DZ[i]);
                Air b = cells.get(next);
                if (b == null) fresh.merge(next, share, Long::sum);
                else b.coming += share;
            }
        }
        for (Iterator<Map.Entry<Long, Air>> it = cells.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Air> e = it.next();
            Air a = e.getValue();
            if (a.absorbs < 0) a.absorbs = ground.absorbs(e.getKey());
            a.amount += a.coming - a.absorbs;
            a.coming = 0;
            if (a.amount <= 0) it.remove();
        }
        fresh.forEach(this::add);
    }

    public void save(DataOutput out) throws IOException {
        out.writeInt(cells.size());
        for (Map.Entry<Long, Air> e : cells.entrySet()) {
            out.writeLong(e.getKey());
            out.writeLong(e.getValue().amount);
        }
    }

    public void load(DataInput in) throws IOException {
        cells.clear();
        for (int n = in.readInt(); n > 0; n--) {
            Air a = new Air();
            cells.put(in.readLong(), a);
            a.amount = in.readLong();
        }
    }
}
