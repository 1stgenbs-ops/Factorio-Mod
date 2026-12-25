package ferroworks.core.circuit;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Combinator;
import ferroworks.core.node.Node;
import ferroworks.core.node.Pole;
import ferroworks.core.power.Battery;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The circuit networks of one factory: red and green wires between machines, and what the signals on them are.
 *
 * <p>Wires join blocks by their position. A block that is wired more than once joins all of its wires of one colour,
 * and poles do the same over any distance, so they are relay waypoints. Arithmetic and decider combinators have two
 * sides: the back takes signals in, the front gives them out, and the two sides never join through the combinator.
 *
 * <p>Signals are worked out once per tick, before the machines run. Combinators read their input and write their
 * output one tick later, as in Factorio, so a loop of combinators never runs forever within one tick.
 */
public final class Circuits {
    public static final int RED = 0, GREEN = 1;
    /** Sides of a combinator: where signals come in and where they go out. Other blocks have only {@link #IN}. */
    public static final int IN = 0, OUT = 1;
    /** How far a circuit wire reaches between two blocks that are no poles, in blocks. */
    public static final int REACH = 9;
    /** Longest wire that is kept in a save or a copy. */
    private static final int MOST = 1 << 20;

    /** One wire between two blocks. */
    public record Wire(long a, int sideA, long b, int sideB, int color) {
        boolean touches(long pos) {
            return a == pos || b == pos;
        }
    }

    private final Factory f;
    private final List<Wire> wires = new ArrayList<>();
    /** What players have set on combinators and on machines with a circuit condition, by position. */
    private final Map<Long, Setup> setups = new HashMap<>();
    /** What arithmetic and decider combinators gave out in the last tick, by position. */
    private final Map<Long, Map<String, Integer>> delayed = new HashMap<>();
    /** Machines whose circuit condition keeps them from working. */
    private final Map<Long, Boolean> stopped = new HashMap<>();
    private boolean dirty = true;
    /** The network of each end, by end key. */
    private Map<End, Integer> nets = Map.of();
    private List<Map<String, Integer>> values = List.of();
    /** Ends that have a wire, by position. */
    private final Map<Long, Boolean> wired = new HashMap<>();
    private long revision;

    public Circuits(Factory f) {
        this.f = f;
    }

    /** Changes whenever a wire or a setting changes, so that clients can be told. */
    public long revision() {
        return revision;
    }

    public List<Wire> wires() {
        return Collections.unmodifiableList(wires);
    }

    // ---- What can be wired ----

    /** True for blocks that circuit wires can be joined to. */
    public static boolean connects(Node n) {
        if (n == null) return false;
        Proto p = n.proto;
        if (p.isBrought()) return false;
        return switch (p.kind()) {
            case BELT, UNDERGROUND, SPLITTER, INSERTER, CHEST, CRAFTER, FURNACE, DRILL, LAB, POLE, PUMP, PUMPJACK, BOILER, ENGINE,
                 TURRET, TANK, COUPLER, MOVER, SOLAR, BATTERY, BEACON, ROBOPORT, COMBINATOR, TRAIN_STOP, RAIL_SIGNAL -> true;
            default -> p.isControl();
        };
    }

    /** True for arithmetic and decider combinators, which have an input side and an output side. */
    public static boolean directional(Node n) {
        return n instanceof Combinator c && c.directional();
    }

    /** The side of a block that a wire joins when the player clicks this face of it. */
    public static int side(Node n, ferroworks.core.Dir face) {
        return directional(n) && face == n.dir ? OUT : IN;
    }

    /** True for machines that can be switched on and off by a circuit condition. */
    public static boolean controlled(Node n) {
        if (n == null) return false;
        return switch (n.proto.kind()) {
            case INSERTER, PUMP, MOVER, CRAFTER, FURNACE, DRILL -> true;
            default -> false;
        };
    }

    /** True for machines that put what they hold on the networks that they are wired to. */
    public static boolean reads(Node n) {
        return n instanceof Chest || n instanceof Battery || n instanceof FluidNode && n.proto.kind() == Proto.Kind.TANK;
    }

    // ---- Wires ----

    /** How far a wire between these two blocks may reach, in blocks. Poles pass wires on over their own reach. */
    private static double reach(Node a, Node b) {
        double r = REACH;
        if (a instanceof Pole) r = Math.max(r, a.proto.reach() / 4.0);
        if (b instanceof Pole) r = Math.max(r, b.proto.reach() / 4.0);
        return r;
    }

    public static boolean inReach(Node a, Node b) {
        double dx = Pos.x(a.pos) - Pos.x(b.pos), dy = Pos.y(a.pos) - Pos.y(b.pos), dz = Pos.z(a.pos) - Pos.z(b.pos);
        double r = reach(a, b);
        return dx * dx + dy * dy + dz * dz <= r * r;
    }

    private static boolean same(Wire w, long a, int sideA, long b, int sideB, int color) {
        if (w.color != color) return false;
        return w.a == a && w.sideA == sideA && w.b == b && w.sideB == sideB || w.a == b && w.sideA == sideB && w.b == a && w.sideB == sideA;
    }

    /** The wire of this colour between these two ends, or null. */
    public Wire between(long a, int sideA, long b, int sideB, int color) {
        for (Wire w : wires) if (same(w, a, sideA, b, sideB, color)) return w;
        return null;
    }

    /**
     * Joins two ends with a wire of this colour, or takes the wire away when there is one already. Returns 1 when a wire
     * was added, 0 when one was removed, and -1 when the two cannot be joined.
     */
    public int toggle(long a, int sideA, long b, int sideB, int color) {
        Node na = f.at(a), nb = f.at(b);
        if (!connects(na) || !connects(nb) || color < 0 || color > 1) return -1;
        // A block joined to itself only makes sense from the output side of a combinator to its input side.
        if (a == b && (!directional(na) || sideA == sideB)) return -1;
        if (!directional(na)) sideA = IN;
        if (!directional(nb)) sideB = IN;
        Wire had = between(a, sideA, b, sideB, color);
        if (had != null) {
            wires.remove(had);
            changed();
            return 0;
        }
        if (!inReach(na, nb)) return -1;
        wires.add(new Wire(a, sideA, b, sideB, color));
        changed();
        return 1;
    }

    /** Joins two ends unless they are joined already. */
    public boolean connect(long a, int sideA, long b, int sideB, int color) {
        if (between(a, sideA, b, sideB, color) != null) return false;
        return toggle(a, sideA, b, sideB, color) == 1;
    }

    /** Takes away every wire of one colour at a block, or of both colours when {@code color} is below zero. */
    public int cut(long pos, int color) {
        int before = wires.size();
        wires.removeIf(w -> w.touches(pos) && (color < 0 || w.color == color));
        if (wires.size() != before) changed();
        return before - wires.size();
    }

    /** A block is gone. */
    public void removed(long pos) {
        cut(pos, -1);
        if (setups.remove(pos) != null) revision++;
        delayed.remove(pos);
        stopped.remove(pos);
    }

    /** The colours of the wires at a block: 1 for red, 2 for green. */
    public int colors(long pos) {
        int c = 0;
        for (Wire w : wires) if (w.touches(pos)) c |= 1 << w.color;
        return c;
    }

    public boolean wired(long pos) {
        return colors(pos) != 0;
    }

    private void changed() {
        dirty = true;
        revision++;
    }

    // ---- Settings ----

    /** What a player has set on the block here, or a new empty setting. */
    public Setup setup(long pos) {
        return setups.computeIfAbsent(pos, k -> new Setup());
    }

    /** What a player has set on the block here, or null. */
    public Setup setting(long pos) {
        return setups.get(pos);
    }

    public void touch() {
        revision++;
    }

    /** Settings for blueprints and copies, as text. Empty when nothing is set. */
    public String describe(long pos) {
        Setup s = setups.get(pos);
        return s == null ? "" : s.text();
    }

    public void apply(long pos, String text) {
        if (text == null || text.isEmpty()) return;
        setups.put(pos, Setup.parse(text));
        revision++;
    }

    // ---- Networks ----

    /** One end of a wire: a side of a block, for one colour. */
    private record End(long pos, int color, int side) {}

    private void build() {
        dirty = false;
        Map<End, Integer> index = new HashMap<>();
        List<End> ends = new ArrayList<>();
        int[] parent = new int[wires.size() * 2 + 1];
        for (Wire w : wires) {
            for (End k : new End[]{new End(w.a, w.color, w.sideA), new End(w.b, w.color, w.sideB)}) {
                if (!index.containsKey(k)) {
                    index.put(k, ends.size());
                    ends.add(k);
                }
            }
        }
        for (int i = 0; i < ends.size(); i++) parent[i] = i;
        for (Wire w : wires) union(parent, index.get(new End(w.a, w.color, w.sideA)), index.get(new End(w.b, w.color, w.sideB)));
        Map<End, Integer> found = new HashMap<>();
        Map<Integer, Integer> numbers = new HashMap<>();
        for (int i = 0; i < ends.size(); i++) {
            int root = find(parent, i);
            int net = numbers.computeIfAbsent(root, r -> numbers.size());
            found.put(ends.get(i), net);
        }
        nets = found;
        values = new ArrayList<>();
        for (int i = 0; i < numbers.size(); i++) values.add(new HashMap<>());
        wired.clear();
        for (Wire w : wires) {
            wired.put(w.a, true);
            wired.put(w.b, true);
        }
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static void union(int[] parent, int a, int b) {
        a = find(parent, a);
        b = find(parent, b);
        if (a != b) parent[Math.max(a, b)] = Math.min(a, b);
    }

    private void flush() {
        if (dirty) build();
    }

    /** The network of one end, or -1 when nothing is wired to it. */
    private int net(long pos, int color, int side) {
        flush();
        Integer n = nets.get(new End(pos, color, side));
        return n == null ? -1 : n;
    }

    private void add(int net, String signal, long value) {
        if (net < 0 || value == 0 || signal.isEmpty()) return;
        Map<String, Integer> m = values.get(net);
        int sum = (int) (m.getOrDefault(signal, 0) + value);
        if (sum == 0) m.remove(signal);
        else m.put(signal, sum);
    }

    /** Signals on one network, without those that are zero. */
    public Map<String, Integer> network(long pos, int color, int side) {
        int n = net(pos, color, side);
        return n < 0 ? Map.of() : Collections.unmodifiableMap(values.get(n));
    }

    /** What a block reads: the signals of the red and the green network on this side, added up. */
    public Map<String, Integer> input(long pos, int side) {
        Map<String, Integer> sum = new TreeMap<>();
        for (int color = 0; color < 2; color++) {
            network(pos, color, side).forEach((s, v) -> {
                int x = sum.getOrDefault(s, 0) + v;
                if (x == 0) sum.remove(s);
                else sum.put(s, x);
            });
        }
        return sum;
    }

    /** What a combinator gives out, for showing it. */
    public Map<String, Integer> output(Node n) {
        if (n instanceof Combinator c && !c.directional()) {
            Setup s = setups.get(n.pos);
            Map<String, Integer> out = new TreeMap<>();
            if (s != null && s.on) s.constants(out);
            return out;
        }
        return new TreeMap<>(delayed.getOrDefault(n.pos, Map.of()));
    }

    public int signal(long pos, String signal) {
        return input(pos, IN).getOrDefault(signal, 0);
    }

    // ---- Running ----

    /** Works out all signals, then what combinators give out in the next tick, then which machines are switched off. */
    public void tick() {
        flush();
        for (Map<String, Integer> m : values) m.clear();
        if (wires.isEmpty() && setups.isEmpty()) return;
        f.segments();
        for (Node n : f.nodes()) {
            long pos = n.pos;
            if (n instanceof Combinator c) {
                if (!c.directional()) {
                    Setup s = setups.get(pos);
                    if (s == null || !s.on || !wired.containsKey(pos)) continue;
                    Map<String, Integer> out = new HashMap<>();
                    s.constants(out);
                    for (int color = 0; color < 2; color++) {
                        int net = net(pos, color, IN);
                        out.forEach((k, v) -> add(net, k, v));
                    }
                } else {
                    Map<String, Integer> out = delayed.get(pos);
                    if (out == null) continue;
                    for (int color = 0; color < 2; color++) {
                        int net = net(pos, color, OUT);
                        out.forEach((k, v) -> add(net, k, v));
                    }
                }
                continue;
            }
            if (!wired.containsKey(pos)) continue;
            if (n instanceof Chest c) {
                for (int i = 0; i < c.item.length; i++) {
                    if (c.count[i] <= 0 || c.item[i] == 0) continue;
                    String signal = f.catalog.items.name(c.item[i]);
                    for (int color = 0; color < 2; color++) add(net(pos, color, IN), signal, c.count[i]);
                }
            } else if (n instanceof FluidNode t && t.proto.kind() == Proto.Kind.TANK) {
                Box b = t.boxes()[0];
                long amount = b.amount() / FluidNode.UNIT;
                if (amount > 0 && b.fluid() != 0) {
                    String signal = Signals.fluid(f.catalog.fluids.name(b.fluid()));
                    for (int color = 0; color < 2; color++) add(net(pos, color, IN), signal, amount);
                }
            } else if (n instanceof ferroworks.core.rail.TrainStop || n instanceof ferroworks.core.rail.RailSignal) {
                f.railway.circuitOutputs(n, (signal, count) -> {
                    for (int color = 0; color < 2; color++) add(net(pos, color, IN), signal, count);
                });
            } else if (n instanceof ferroworks.core.node.RocketSilo silo) {
                for (int color = 0; color < 2; color++) {
                    add(net(pos, color, IN), Signals.VIRTUAL + "r", silo.percent());
                    add(net(pos, color, IN), Signals.VIRTUAL + "l", silo.launched());
                }
            } else if (n instanceof Battery b) {
                long capacity = b.capacity();
                int percent = capacity <= 0 ? 0 : (int) (b.charge() * 100 / capacity);
                for (int color = 0; color < 2; color++) add(net(pos, color, IN), Signals.VIRTUAL + "a", percent);
            }
        }
        // Combinators read what is on their input now and give it out in the next tick.
        Map<Long, Map<String, Integer>> next = new HashMap<>();
        for (Node n : f.nodes()) {
            if (!(n instanceof Combinator c) || !c.directional()) continue;
            Setup s = setups.get(n.pos);
            if (s == null) continue;
            Map<String, Integer> in = input(n.pos, IN);
            Map<String, Integer> out = new HashMap<>();
            if (c.kind() == Combinator.ARITHMETIC) arithmetic(s, in, out);
            else decider(s, in, out);
            out.values().removeIf(v -> v == 0);
            if (!out.isEmpty()) next.put(n.pos, out);
        }
        delayed.clear();
        delayed.putAll(next);
        // Conditions.
        Map<Long, Boolean> before = new HashMap<>(stopped);
        stopped.clear();
        for (Map.Entry<Long, Setup> e : setups.entrySet()) {
            Setup s = e.getValue();
            if (!s.condition || !wired.containsKey(e.getKey())) continue;
            Node n = f.at(e.getKey());
            if (!controlled(n)) continue;
            if (!s.test(input(e.getKey(), IN))) stopped.put(e.getKey(), true);
        }
        for (long pos : before.keySet()) if (!stopped.containsKey(pos)) wake(pos);
        for (long pos : stopped.keySet()) if (!before.containsKey(pos)) wake(pos);
    }

    private void wake(long pos) {
        Node n = f.at(pos);
        if (n != null) n.changed();
        // Inserters next to it may sleep while they wait for it.
        for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
            Node o = f.at(Pos.add(pos, x, 0, z));
            if (o != null) o.changed();
        }
    }

    /** False when a circuit condition is set on this machine, it is wired, and the condition is not met. */
    public boolean enabled(Node n) {
        return !stopped.containsKey(n.pos);
    }

    // ---- Combinators ----

    public static int operate(int a, int op, int b) {
        return switch (op) {
            case Setup.ADD -> a + b;
            case Setup.SUB -> a - b;
            case Setup.MUL -> a * b;
            case Setup.DIV -> b == 0 ? 0 : a / b;
            case Setup.MOD -> b == 0 ? 0 : a % b;
            case Setup.SHL -> a << b;
            case Setup.SHR -> a >> b;
            case Setup.AND -> a & b;
            case Setup.OR -> a | b;
            case Setup.XOR -> a ^ b;
            default -> 0;
        };
    }

    static boolean compare(int a, int cmp, int b) {
        return switch (cmp) {
            case Setup.LT -> a < b;
            case Setup.LE -> a <= b;
            case Setup.GT -> a > b;
            case Setup.GE -> a >= b;
            case Setup.EQ -> a == b;
            case Setup.NE -> a != b;
            default -> false;
        };
    }

    private static void put(Map<String, Integer> out, String signal, long value) {
        if (signal.isEmpty() || Signals.isSpecial(signal)) return;
        int sum = (int) (out.getOrDefault(signal, 0) + value);
        if (sum == 0) out.remove(signal);
        else out.put(signal, sum);
    }

    static void arithmetic(Setup s, Map<String, Integer> in, Map<String, Integer> out) {
        if (s.left.isEmpty() || s.out.isEmpty()) return;
        boolean eachLeft = s.left.equals(Signals.EACH), eachRight = !s.rightConst && s.right.equals(Signals.EACH);
        if (eachLeft || eachRight) {
            if (eachLeft && eachRight) {
                for (Map.Entry<String, Integer> e : in.entrySet()) put(out, s.out.equals(Signals.EACH) ? e.getKey() : s.out, operate(e.getValue(), s.op, e.getValue()));
            } else if (eachLeft) {
                int right = s.rightConst ? s.constant : in.getOrDefault(s.right, 0);
                for (Map.Entry<String, Integer> e : in.entrySet()) put(out, s.out.equals(Signals.EACH) ? e.getKey() : s.out, operate(e.getValue(), s.op, right));
            } else {
                int left = in.getOrDefault(s.left, 0);
                for (Map.Entry<String, Integer> e : in.entrySet()) put(out, s.out.equals(Signals.EACH) ? e.getKey() : s.out, operate(left, s.op, e.getValue()));
            }
            return;
        }
        int left = in.getOrDefault(s.left, 0);
        int right = s.rightConst ? s.constant : in.getOrDefault(s.right, 0);
        if (s.out.equals(Signals.EACH)) return;
        put(out, s.out, operate(left, s.op, right));
    }

    static void decider(Setup s, Map<String, Integer> in, Map<String, Integer> out) {
        if (s.left.isEmpty() || s.out.isEmpty()) return;
        int right = s.rightConst ? s.constant : in.getOrDefault(s.right, 0);
        if (s.left.equals(Signals.EACH)) {
            for (Map.Entry<String, Integer> e : in.entrySet()) {
                int r = !s.rightConst && s.right.equals(Signals.EACH) ? e.getValue() : right;
                if (!compare(e.getValue(), s.op, r)) continue;
                if (s.out.equals(Signals.EACH)) put(out, e.getKey(), s.copy ? e.getValue() : 1);
                else put(out, s.out, s.copy ? e.getValue() : 1);
            }
            return;
        }
        boolean yes;
        if (s.left.equals(Signals.ANYTHING)) {
            yes = false;
            for (int v : in.values()) if (compare(v, s.op, right)) { yes = true; break; }
        } else if (s.left.equals(Signals.EVERYTHING)) {
            yes = !in.isEmpty();
            for (int v : in.values()) if (!compare(v, s.op, right)) { yes = false; break; }
        } else {
            yes = compare(in.getOrDefault(s.left, 0), s.op, right);
        }
        if (!yes) return;
        if (s.out.equals(Signals.EACH)) {
            for (Map.Entry<String, Integer> e : in.entrySet()) put(out, e.getKey(), s.copy ? e.getValue() : 1);
        } else if (s.out.equals(Signals.ANYTHING) || s.out.equals(Signals.EVERYTHING)) {
            // Nothing.
        } else {
            put(out, s.out, s.copy ? in.getOrDefault(s.out, 0) : 1);
        }
    }

    // ---- Saving ----

    public void save(DataOutput out) throws IOException {
        out.writeInt(wires.size());
        for (Wire w : wires) {
            out.writeLong(w.a);
            out.writeLong(w.b);
            out.writeByte(w.sideA | w.sideB << 1 | w.color << 2);
        }
        List<Map.Entry<Long, Setup>> saved = new ArrayList<>();
        for (Map.Entry<Long, Setup> e : setups.entrySet()) if (!e.getValue().text().isEmpty() && f.at(e.getKey()) != null) saved.add(e);
        out.writeInt(saved.size());
        for (Map.Entry<Long, Setup> e : saved) {
            out.writeLong(e.getKey());
            out.writeUTF(e.getValue().text());
        }
        out.writeInt(delayed.size());
        for (Map.Entry<Long, Map<String, Integer>> e : delayed.entrySet()) {
            out.writeLong(e.getKey());
            out.writeInt(e.getValue().size());
            for (Map.Entry<String, Integer> s : new TreeMap<>(e.getValue()).entrySet()) {
                out.writeUTF(s.getKey());
                out.writeInt(s.getValue());
            }
        }
    }

    public void load(DataInput in, int version) throws IOException {
        wires.clear();
        setups.clear();
        delayed.clear();
        if (version < 12) return;
        for (int n = Math.min(in.readInt(), MOST); n > 0; n--) {
            long a = in.readLong(), b = in.readLong();
            int flags = in.readByte();
            if (f.at(a) == null || f.at(b) == null) continue;
            wires.add(new Wire(a, flags & 1, b, flags >> 1 & 1, flags >> 2 & 1));
        }
        for (int n = in.readInt(); n > 0; n--) {
            long pos = in.readLong();
            String text = in.readUTF();
            if (f.at(pos) != null) setups.put(pos, Setup.parse(text));
        }
        for (int n = in.readInt(); n > 0; n--) {
            long pos = in.readLong();
            Map<String, Integer> m = new HashMap<>();
            for (int k = in.readInt(); k > 0; k--) {
                String s = in.readUTF();
                int v = in.readInt();
                m.put(s, v);
            }
            if (f.at(pos) != null) delayed.put(pos, m);
        }
        dirty = true;
        revision++;
        // Conditions are worked out again before the machines run.
    }

    /** Settings of one block. Which fields matter depends on the block. */
    public static final class Setup {
        public static final int ADD = 0, SUB = 1, MUL = 2, DIV = 3, MOD = 4, SHL = 5, SHR = 6, AND = 7, OR = 8, XOR = 9;
        public static final String[] OPS = {"+", "-", "*", "/", "%", "<<", ">>", "AND", "OR", "XOR"};
        public static final int LT = 0, LE = 1, GT = 2, GE = 3, EQ = 4, NE = 5;
        public static final String[] CMPS = {"<", "<=", ">", ">=", "=", "!="};
        /** Signals that a constant combinator can give out. */
        public static final int SLOTS = 8;

        // Constant combinator.
        public boolean on = true;
        public final String[] signals = new String[SLOTS];
        public final int[] counts = new int[SLOTS];

        // Arithmetic and decider combinators. For deciders the operation is a comparison.
        public String left = "", right = "", out = "";
        public boolean rightConst = true;
        public int constant;
        public int op;
        /** Deciders: true to give out the input count of the output signal instead of 1. */
        public boolean copy;

        // Circuit condition of a machine.
        public boolean condition;
        public String condLeft = "", condRight = "";
        public boolean condRightConst = true;
        public int condConstant;
        public int cmp;

        public Setup() {
            java.util.Arrays.fill(signals, "");
        }

        void constants(Map<String, Integer> out) {
            for (int i = 0; i < SLOTS; i++) if (!signals[i].isEmpty() && counts[i] != 0) put(out, signals[i], counts[i]);
        }

        /** Whether the circuit condition is met by these signals. */
        public boolean test(Map<String, Integer> in) {
            if (condLeft.isEmpty()) return true;
            int right = condRightConst ? condConstant : in.getOrDefault(condRight, 0);
            if (condLeft.equals(Signals.ANYTHING)) {
                for (int v : in.values()) if (compare(v, cmp, right)) return true;
                return false;
            }
            if (condLeft.equals(Signals.EVERYTHING)) {
                if (in.isEmpty()) return false;
                for (int v : in.values()) if (!compare(v, cmp, right)) return false;
                return true;
            }
            return compare(in.getOrDefault(condLeft, 0), cmp, right);
        }

        /** All settings as one line of text. */
        public String text() {
            StringBuilder b = new StringBuilder();
            b.append(on ? "1" : "0");
            for (int i = 0; i < SLOTS; i++) b.append(';').append(signals[i]).append(';').append(counts[i]);
            b.append(';').append(left).append(';').append(right).append(';').append(rightConst ? 1 : 0).append(';').append(constant)
                    .append(';').append(op).append(';').append(out).append(';').append(copy ? 1 : 0);
            b.append(';').append(condition ? 1 : 0).append(';').append(condLeft).append(';').append(condRight).append(';').append(condRightConst ? 1 : 0)
                    .append(';').append(condConstant).append(';').append(cmp);
            String s = b.toString();
            Setup empty = new Setup();
            StringBuilder e = new StringBuilder();
            e.append("1");
            for (int i = 0; i < SLOTS; i++) e.append(';').append(';').append(0);
            e.append(';').append(';').append(';').append(1).append(';').append(0).append(';').append(0).append(';').append(';').append(0);
            e.append(';').append(0).append(';').append(';').append(';').append(1).append(';').append(0).append(';').append(0);
            return s.equals(e.toString()) ? "" : s;
        }

        public static Setup parse(String text) {
            Setup s = new Setup();
            if (text == null || text.isEmpty()) return s;
            String[] p = text.split(";", -1);
            try {
                int i = 0;
                s.on = p[i++].equals("1");
                for (int k = 0; k < SLOTS; k++) {
                    s.signals[k] = p[i++];
                    s.counts[k] = Integer.parseInt(p[i++]);
                }
                s.left = p[i++];
                s.right = p[i++];
                s.rightConst = p[i++].equals("1");
                s.constant = Integer.parseInt(p[i++]);
                s.op = Integer.parseInt(p[i++]);
                s.out = p[i++];
                s.copy = p[i++].equals("1");
                s.condition = p[i++].equals("1");
                s.condLeft = p[i++];
                s.condRight = p[i++];
                s.condRightConst = p[i++].equals("1");
                s.condConstant = Integer.parseInt(p[i++]);
                s.cmp = Integer.parseInt(p[i++]);
            } catch (RuntimeException e) {
                // A damaged setting starts afresh.
                return new Setup();
            }
            return s;
        }
    }

    /** For tests and readouts: the wires at a block. */
    public Collection<Wire> wiresAt(long pos) {
        List<Wire> list = new ArrayList<>();
        for (Wire w : wires) if (w.touches(pos)) list.add(w);
        return list;
    }

    static Map<String, Integer> sorted(Map<String, Integer> m) {
        return new LinkedHashMap<>(new TreeMap<>(m));
    }
}
