package ferroworks.core.swarm;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;

/**
 * All nests of a dimension and the groups on their way to a factory. These are only records, so they work on
 * land that is not loaded. Real enemies appear where players are, which is up to the caller.
 */
public final class Hive {
    private static final int VERSION = 2;
    public static final int NEST_HEALTH = 350;
    /** The height of a nest whose land nobody has seen yet. */
    public static final int NO_HEIGHT = Integer.MIN_VALUE;

    // Evolution, for one second, one unit of pollution and one nest.
    private static final double BY_TIME = 0.000004, BY_POLLUTION = 0.0000009, BY_NEST = 0.002;
    private static final int GATHER_MIN = 60, GATHER_MAX = 600;
    /** Nests this close, in cells, send their units together. */
    private static final int TOGETHER = 4;
    /** How far a group walks, in cells, and how many cells it may look at to find the way. */
    private static final int REACH = 40, LOOKS = 6000;
    /** Blocks per second. */
    private static final int PACE = 5;
    /** Seconds between two new nests, without and with full evolution. */
    private static final int EXPAND_MAX = 3600, EXPAND_MIN = 600, EXPAND_NEAR = 3, EXPAND_FAR = 5;

    /** What the records need to know about the world. */
    public interface World {
        /** False for the sea, which nobody can cross. */
        boolean land(long cell);

        /** True when somebody is there to see an attack on this cell. */
        boolean watched(long cell);

        /** True when a new nest may be started here. */
        boolean free(long cell);
    }

    public static final class Nest {
        public final long id;
        public final int x, z;
        public int y = NO_HEIGHT;
        public int health = NEST_HEALTH;
        private long stored;
        private Species next = Species.SMALL;
        /** Units that wait to leave, by species. */
        private final int[] waiting = new int[Species.ALL.length];
        /** Seconds until they leave, or -1 while there are none. */
        private int gather = -1;
        /** For the caller: whether it has already got its worms. */
        public boolean worms;
        /** For the caller: enemies that live here, and ticks until the next one. */
        public int guards, cooldown;

        private Nest(long id, int x, int z) {
            this.id = id;
            this.x = x;
            this.z = z;
        }

        public long cell() {
            return Cell.at(x, z);
        }

        public int waiting() {
            return sum(waiting);
        }
    }

    public static final class Group {
        public final long id;
        public int x, z;
        /** Where it goes. */
        public final long target;
        private final List<Long> route = new ArrayList<>();
        /** Units that are only counted, and units that walk around as real enemies. */
        public final int[] waiting = new int[Species.ALL.length], out = new int[Species.ALL.length];

        private Group(long id, int x, int z, long target) {
            this.id = id;
            this.x = x;
            this.z = z;
            this.target = target;
        }

        public int size() {
            return sum(waiting) + sum(out);
        }

        /** Takes one of the units that are only counted, or returns null. */
        public Species release() {
            for (Species s : Species.ALL) {
                if (waiting[s.ordinal()] == 0) continue;
                waiting[s.ordinal()]--;
                out[s.ordinal()]++;
                return s;
            }
            return null;
        }

        /** A real enemy is gone. Unless it died, it is counted again. */
        public void back(Species s, boolean died) {
            out[s.ordinal()]--;
            if (!died) waiting[s.ordinal()]++;
        }
    }

    private static int sum(int[] a) {
        int n = 0;
        for (int i : a) n += i;
        return n;
    }

    private final Pollution pollution;
    private final World world;
    private final Random random = new Random();
    private final Map<Long, Nest> nests = new LinkedHashMap<>();
    private final Map<Long, List<Nest>> byCell = new HashMap<>();
    private final Map<Long, Group> groups = new LinkedHashMap<>();
    /** Squares of land where the caller has already decided about nests. */
    public final Set<Long> seen = new HashSet<>();
    private double evolution;
    private long nextId = 1;
    private int expand = EXPAND_MAX;

    public Hive(Pollution pollution, World world) {
        this.pollution = pollution;
        this.world = world;
    }

    /** From 0 to 1. Decides how strong new enemies are. */
    public double evolution() {
        return evolution;
    }

    public void evolution(double e) {
        evolution = Math.max(0, Math.min(1, e));
    }

    private void evolve(double by) {
        evolution(evolution + by * (1 - evolution) * (1 - evolution));
    }

    public Collection<Nest> nests() {
        return Collections.unmodifiableCollection(nests.values());
    }

    public List<Nest> nestsIn(long cell) {
        return byCell.getOrDefault(cell, List.of());
    }

    public Nest nest(long id) {
        return nests.get(id);
    }

    public Collection<Group> groups() {
        return Collections.unmodifiableCollection(groups.values());
    }

    public Group group(long id) {
        return groups.get(id);
    }

    public Nest found(int x, int z) {
        Nest n = new Nest(nextId++, x, z);
        keep(n);
        return n;
    }

    private void keep(Nest n) {
        nests.put(n.id, n);
        byCell.computeIfAbsent(n.cell(), k -> new ArrayList<>()).add(n);
    }

    /** @param killed false when there was no room for it in the world */
    public void remove(Nest n, boolean killed) {
        if (nests.remove(n.id) == null) return;
        List<Nest> there = byCell.get(n.cell());
        there.remove(n);
        if (there.isEmpty()) byCell.remove(n.cell());
        if (killed) evolve(BY_NEST);
    }

    public void disband(Group g) {
        groups.remove(g.id);
    }

    /**
     * One second for all records.
     *
     * @param grows   whether evolution goes on by itself, which it does only while somebody plays
     * @param attacks whether nests may send groups
     */
    public void second(boolean grows, boolean attacks) {
        if (grows) evolve(BY_TIME);
        evolve(BY_POLLUTION * pollution.takeProduced() / Pollution.UNIT);
        for (Nest n : nests.values()) {
            if (n.health < NEST_HEALTH) n.health++;
            if (attacks) feed(n);
        }
        if (attacks) {
            for (Nest n : List.copyOf(nests.values())) if (n.gather == 0 && n.waiting() > 0) send(n);
        }
        for (Group g : List.copyOf(groups.values())) if (g.size() == 0) disband(g);
        if (grows && attacks && --expand <= 0) {
            double e = evolution;
            expand = (int) (EXPAND_MAX + (EXPAND_MIN - EXPAND_MAX) * (2 * e - e * e));
            expand();
        }
    }

    /** The most units that wait in one nest. */
    private int limit() {
        return 5 + (int) (45 * evolution);
    }

    private void feed(Nest n) {
        if (n.gather > 0) n.gather--;
        long there = pollution.at(n.cell());
        if (there == 0 || n.waiting() >= limit()) return;
        n.stored += pollution.take(n.cell(), 20 * Pollution.UNIT + there / 100);
        while (n.stored >= n.next.cost * Pollution.UNIT && n.waiting() < limit()) {
            n.stored -= n.next.cost * Pollution.UNIT;
            n.waiting[n.next.ordinal()]++;
            n.next = Species.pick(evolution, random);
            if (n.gather < 0) n.gather = GATHER_MIN + random.nextInt(GATHER_MAX - GATHER_MIN);
        }
    }

    private void send(Nest n) {
        Long target = target(n.cell());
        if (target == null || !world.watched(target)) return;
        List<Long> route = route(n.cell(), target);
        Group g = new Group(nextId++, n.x, n.z, target);
        for (Nest o : nests.values()) {
            if (Cell.distance(o.cell(), n.cell()) > TOGETHER) continue;
            for (int i = 0; i < g.waiting.length; i++) {
                g.waiting[i] += o.waiting[i];
                o.waiting[i] = 0;
            }
            o.gather = -1;
        }
        // Without a way across the sea they stay at home and settle down.
        if (route == null) return;
        g.route.addAll(route);
        groups.put(g.id, g);
    }

    /**
     * Sends units from one place to another, whether or not a nest has paid for them.
     *
     * @param s their species, or null for a mixture
     */
    public Group muster(int x, int z, long target, Species s, int count) {
        List<Long> route = route(Cell.at(x, z), target);
        if (route == null) return null;
        Group g = new Group(nextId++, x, z, target);
        for (int i = 0; i < count; i++) g.waiting[(s == null ? Species.pick(evolution, random) : s).ordinal()]++;
        g.route.addAll(route);
        groups.put(g.id, g);
        return g;
    }

    /** The place that pollutes most, where near places count more. */
    private Long target(long from) {
        Long best = null;
        double most = 0;
        for (Map.Entry<Long, Long> e : pollution.sources().entrySet()) {
            double d = Cell.distance(from, e.getKey());
            if (d > REACH) continue;
            double v = e.getValue() / (1 + d);
            if (v > most) {
                most = v;
                best = e.getKey();
            }
        }
        return best;
    }

    /** The cells from one to the other without the first, or null when there is no way over land. */
    List<Long> route(long from, long to) {
        record Step(long cell, double sum) {}
        PriorityQueue<Step> open = new PriorityQueue<>((a, b) -> Double.compare(a.sum, b.sum));
        Map<Long, Double> cost = new HashMap<>();
        Map<Long, Long> before = new HashMap<>();
        cost.put(from, 0.0);
        open.add(new Step(from, 0));
        for (int looks = 0; looks < LOOKS && !open.isEmpty(); looks++) {
            long c = open.poll().cell;
            if (c == to) {
                ArrayDeque<Long> way = new ArrayDeque<>();
                for (Long s = to; s != null && s != from; s = before.get(s)) way.addFirst(s);
                return new ArrayList<>(way);
            }
            for (int i = 0; i < 4; i++) {
                long next = Cell.of(Cell.x(c) + FlowField.DX[i], Cell.z(c) + FlowField.DZ[i]);
                double d = cost.get(c) + 1;
                if (d >= cost.getOrDefault(next, Double.MAX_VALUE) || next != to && !world.land(next)) continue;
                cost.put(next, d);
                before.put(next, c);
                open.add(new Step(next, d + Cell.distance(next, to)));
            }
        }
        return null;
    }

    /** Moves a group that is only counted for one second. */
    public void walk(Group g) {
        if (g.route.isEmpty()) return;
        long c = g.route.get(0);
        int dx = Cell.middle(Cell.x(c)) - g.x, dz = Cell.middle(Cell.z(c)) - g.z;
        double d = Math.hypot(dx, dz);
        if (d <= PACE) {
            g.route.remove(0);
            return;
        }
        g.x += (int) Math.round(dx * PACE / d);
        g.z += (int) Math.round(dz * PACE / d);
    }

    /** Starts a new nest near a random old one. */
    private void expand() {
        if (nests.isEmpty()) return;
        long from = new ArrayList<>(nests.values()).get(random.nextInt(nests.size())).cell();
        for (int i = 0; i < 20; i++) {
            long c = Cell.of(Cell.x(from) + random.nextInt(-EXPAND_FAR, EXPAND_FAR + 1), Cell.z(from) + random.nextInt(-EXPAND_FAR, EXPAND_FAR + 1));
            if (Cell.distance(from, c) < EXPAND_NEAR || byCell.containsKey(c) || !world.land(c) || !world.free(c)) continue;
            // Inside of one chunk, with room around it.
            found(Cell.middle(Cell.x(c)) - 8, Cell.middle(Cell.z(c)) - 8);
            return;
        }
    }

    // ---- Saving ----

    public void save(DataOutput out) throws IOException {
        out.writeInt(VERSION);
        pollution.save(out);
        out.writeDouble(evolution);
        out.writeLong(nextId);
        out.writeInt(expand);
        out.writeInt(seen.size());
        for (long s : seen) out.writeLong(s);
        out.writeInt(nests.size());
        for (Nest n : nests.values()) {
            out.writeLong(n.id);
            out.writeInt(n.x);
            out.writeInt(n.z);
            out.writeInt(n.y);
            out.writeInt(n.health);
            out.writeLong(n.stored);
            out.writeInt(n.next.ordinal());
            out.writeInt(n.gather);
            for (int w : n.waiting) out.writeInt(w);
            out.writeBoolean(n.worms);
        }
        out.writeInt(groups.size());
        for (Group g : groups.values()) {
            out.writeLong(g.id);
            out.writeInt(g.x);
            out.writeInt(g.z);
            out.writeLong(g.target);
            out.writeInt(g.route.size());
            for (long c : g.route) out.writeLong(c);
            // Real enemies are not saved with the world, so they are counted again after loading.
            for (int i = 0; i < g.waiting.length; i++) out.writeInt(g.waiting[i] + g.out[i]);
        }
    }

    public void load(DataInput in) throws IOException {
        int version = in.readInt();
        if (version > VERSION) throw new IOException("made by a newer version of the mod (format " + version + ")");
        pollution.load(in);
        // Before spitters there were four.
        int species = version < 2 ? 4 : Species.ALL.length;
        evolution = in.readDouble();
        nextId = in.readLong();
        expand = in.readInt();
        for (int i = in.readInt(); i > 0; i--) seen.add(in.readLong());
        for (int i = in.readInt(); i > 0; i--) {
            Nest n = new Nest(in.readLong(), in.readInt(), in.readInt());
            n.y = in.readInt();
            n.health = in.readInt();
            n.stored = in.readLong();
            n.next = Species.ALL[in.readInt()];
            n.gather = in.readInt();
            for (int k = 0; k < species; k++) n.waiting[k] = in.readInt();
            n.worms = version >= 2 && in.readBoolean();
            keep(n);
        }
        for (int i = in.readInt(); i > 0; i--) {
            Group g = new Group(in.readLong(), in.readInt(), in.readInt(), in.readLong());
            for (int k = in.readInt(); k > 0; k--) g.route.add(in.readLong());
            for (int k = 0; k < species; k++) g.waiting[k] = in.readInt();
            groups.put(g.id, g);
        }
    }
}
