package ferroworks.core.robot;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Stack;
import ferroworks.core.node.Node;
import ferroworks.core.robot.LogisticChest.Role;
import ferroworks.core.robot.Robot.Stage;
import ferroworks.core.robot.Robot.Step;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * All robots of a factory, the roboports and chests they serve, and the orders for construction robots. Each network
 * hands out work twice a second. In between, a robot only costs time when it arrives somewhere.
 */
public final class Fleet {
    /** Ticks between two looks for work in a network, and before something that was not possible is tried again. */
    private static final int PASS = 10, RETRY = 40;
    /** Most robots that a network sends out in one pass. */
    private static final int MOST = 100;
    /** Blocks per tick without research. */
    private static final double CARRIER = 0.15, BUILDER = 0.18;
    /** With less than this left at its goal, a robot charges on the way. */
    private static final int RESERVE = Robot.BATTERY / 5, FULL = Robot.BATTERY * 19 / 20;
    /** Blocks between two orders that one robot carries out on the same way, and between two machines that it mends. */
    private static final int NEXT_SITE = 8, NEXT_REPAIR = 24;
    /** Blocks of detour that a robot makes for each one that waits at the closer roboport. */
    private static final double CROWD = 5;
    /** Where robots wait, seen from the middle of a roboport. */
    private static final double[][] RING = {{1.2, 0}, {0.85, 0.85}, {0, 1.2}, {-0.85, 0.85}, {-1.2, 0}, {-0.85, -0.85}, {0, -1.2}, {0.85, -0.85}};

    /** Told about things that only matter for drawing. */
    public interface Listener {
        /** The robot has set out for another place, or has just come into being. */
        default void flew(Robot r) {}

        /** It is inside of a roboport now, or lies on the ground. */
        default void landed(Robot r) {}

        default void ordered(Order o) {}

        /** The order is carried out, or was called off. */
        default void closed(Order o) {}

        default void mended(Node n) {}
    }

    public Listener listener = new Listener() {};
    public Site site = Site.NONE;

    private final Factory f;
    // In id order.
    private final List<Roboport> ports = new ArrayList<>();
    private final List<LogisticChest> chests = new ArrayList<>();
    private final TreeMap<Long, Node> damaged = new TreeMap<>();
    /** The robots in the air. */
    private final List<Robot> robots = new ArrayList<>();
    private final Set<Robot> landed = new HashSet<>();
    private final Map<Long, Order> orders = new LinkedHashMap<>();
    /** Machines that a robot is on its way to mend. */
    private final Set<Long> mending = new HashSet<>();
    private List<RobotNet> nets = List.of();
    private boolean dirty;
    private long nextId = 1;
    private final double[] here = new double[3];

    public Fleet(Factory f) {
        this.f = f;
    }

    // ---- What there is ----

    public List<Robot> robots() {
        return Collections.unmodifiableList(robots);
    }

    public List<Roboport> ports() {
        return Collections.unmodifiableList(ports);
    }

    public Collection<Order> orders() {
        return Collections.unmodifiableCollection(orders.values());
    }

    public Order order(long pos) {
        return orders.get(pos);
    }

    public List<RobotNet> nets() {
        link();
        return nets;
    }

    /** True when construction robots of some roboport come here. */
    public boolean builds(long pos) {
        for (Roboport p : ports) if (p.builds(pos)) return true;
        return false;
    }

    /** Machines that need repair. */
    public Collection<Node> damaged() {
        return Collections.unmodifiableCollection(damaged.values());
    }

    /** Keeps the robots of the fleet away from a machine that someone else mends. False when one is on its way already. */
    public boolean claim(Node n) {
        return mending.add(n.id);
    }

    public void release(long id) {
        mending.remove(id);
    }

    /** Blocks that a construction robot flies in a tick. */
    public double builderSpeed() {
        return BUILDER * (100 + f.research.robotSpeed()) / 100;
    }

    /** How many robots of a kind a network has: those that can get something to do, and all. */
    public record Crew(int free, int all) {}

    public Crew crew(RobotNet net, boolean builders) {
        int kind = builders ? f.catalog.constructionRobot : f.catalog.logisticRobot, free = 0, all = 0;
        for (Roboport p : net.ports) free += p.holds(kind);
        all = free;
        for (Robot r : robots) {
            if (r.builder != builders || netOf(r) != net) continue;
            all++;
            if (r.free()) free++;
        }
        return new Crew(free, all);
    }

    /** Orders within the reach of a network. */
    public int orders(RobotNet net) {
        int n = 0;
        for (Order o : orders.values()) if (net.builds(o.pos)) n++;
        return n;
    }

    // ---- Coming and going ----

    /** Only for the factory. */
    public void came(Node n) {
        if (n instanceof Roboport p) ports.add(p);
        else if (n instanceof LogisticChest c) chests.add(c);
        if (n.damage > 0) damaged.put(n.id, n);
        dirty |= n instanceof Roboport || n instanceof LogisticChest;
    }

    /** Only for the factory. */
    public void went(Node n) {
        if (n instanceof Roboport p) ports.remove(p);
        else if (n instanceof LogisticChest c) chests.remove(c);
        damaged.remove(n.id);
        dirty |= n instanceof Roboport || n instanceof LogisticChest;
    }

    public void sort() {
        ports.sort(Comparator.comparingLong(n -> n.id));
        chests.sort(Comparator.comparingLong(n -> n.id));
    }

    /** This machine has lost health. */
    public void hurt(Node n) {
        damaged.put(n.id, n);
    }

    /** Takes the place of any other order for the same block. */
    public void add(Order o) {
        cancel(o.pos);
        orders.put(o.pos, o);
        listener.ordered(o);
    }

    /** A robot that is on its way finds out when it arrives. */
    public boolean cancel(long pos) {
        Order o = orders.remove(pos);
        if (o != null) listener.closed(o);
        return o != null;
    }

    private void link() {
        if (!dirty) return;
        dirty = false;
        nets = new ArrayList<>();
        for (Roboport p : ports) p.robots = null;
        for (Roboport start : ports) {
            if (start.robots != null) continue;
            RobotNet net = new RobotNet();
            nets.add(net);
            net.ports.add(start);
            start.robots = net;
            for (int i = 0; i < net.ports.size(); i++) {
                for (Roboport o : ports) {
                    if (o.robots != null || !net.ports.get(i).touches(o)) continue;
                    o.robots = net;
                    net.ports.add(o);
                }
            }
            net.ports.sort(Comparator.comparingLong(p -> p.id));
        }
        for (LogisticChest c : chests) {
            c.net = null;
            for (RobotNet net : nets) {
                if (!net.covers(c.pos)) continue;
                net.add(c);
                break;
            }
        }
        // Robots whose roboport is gone go to another one.
        for (Robot r : robots) if (port(r) == null && r.stage != Stage.FLYING) route(r);
    }

    // ---- Every tick ----

    /** Only for the factory. The last thing it does in a tick, because robots change what it is made of. */
    public void tick() {
        link();
        long now = f.time();
        for (Roboport p : ports) if (p.charge(now)) release(p);
        for (int i = 0; i < robots.size(); i++) {
            Robot r = robots.get(i);
            if (now >= r.due && r.stage != Stage.CHARGING && r.stage != Stage.WAITING && !landed.contains(r)) arrive(r);
        }
        if (!landed.isEmpty()) {
            robots.removeIf(landed::contains);
            landed.clear();
        }
        // A robot may have built or taken away a roboport.
        link();
        for (RobotNet net : nets) if ((now + net.ports.get(0).id) % PASS == 0) new Pass(net).run();
    }

    private void release(Roboport p) {
        for (int i = 0; i < p.pads.length; i++) {
            Robot r = p.pads[i];
            if (r == null || r.energy < Robot.BATTERY) continue;
            if (r.step == Step.HOME) enter(r, p);
            else route(r);
            // Its place on the pad is free now.
            if (p.pads[i] == null && !p.queue.isEmpty()) land(p.queue.remove(0), p, i);
        }
    }

    // ---- Ways ----

    private Roboport port(Robot r) {
        return f.byId(r.port) instanceof Roboport p ? p : null;
    }

    private RobotNet netOf(Robot r) {
        Roboport p = port(r);
        return p == null ? null : p.robots;
    }

    private double speed(Robot r) {
        return (r.builder ? BUILDER : CARRIER) * (100 + f.research.robotSpeed()) / 100;
    }

    /** How many items one robot carries at once. */
    private int cargo() {
        return 1 + f.research.robotCargo();
    }

    private static int cost(double far, double speed) {
        return (int) Math.min(Integer.MAX_VALUE, far * Robot.MOVE + far / speed * Robot.HOLD);
    }

    /** Where a robot stops for a block, just above it. */
    private static double[] above(long pos) {
        return new double[]{Pos.x(pos) + 0.5, Pos.y(pos) + 1.35, Pos.z(pos) + 0.5};
    }

    private static double far(double[] a, double[] b) {
        return Flight.length(a[0], a[1], a[2], b[0], b[1], b[2]);
    }

    private void fly(Robot r, double[] to, Stage stage) {
        long now = f.time();
        double far = far(here, to), speed = speed(r);
        int ticks = (int) Math.max(6, Math.ceil(far / speed)), cost = cost(far, speed);
        if (cost > r.energy) {
            // Without electricity they go on, but only at a fifth of the speed.
            double rest = 1 - (double) r.energy / cost;
            ticks = (int) Math.ceil(ticks * (1 + 4 * rest));
            cost = r.energy;
        }
        double high = Math.max(here[1], to[1]), top = stage == Stage.DOCKING || far < 2 ? high : high + Math.min(far / 5, 1.6 + r.id % 5 * 0.3);
        r.fly(new Flight(here[0], here[1], here[2], to[0], to[1], to[2], top, now, ticks), stage, cost);
        listener.flew(r);
    }

    /** Stops whatever it is doing, and leaves its place in {@link #here}. */
    private void halt(Robot r) {
        long now = f.time();
        r.flight.at(now, here);
        r.halt(now);
        Roboport p = port(r);
        if (r.stage == Stage.FLYING || r.stage == Stage.HOVERING || p == null) return;
        p.guests--;
        if (r.stage == Stage.WAITING) p.queue.remove(r);
        if (r.stage == Stage.CHARGING) p.pads[r.pad] = null;
    }

    /** Sets out for whatever comes next, or first to a roboport when the battery is too low for it. */
    private void route(Robot r) {
        halt(r);
        r.stage = Stage.HOVERING;
        if (r.step == Step.HOME) {
            Roboport p = nearest(r, null);
            if (p == null) strand(r);
            else visit(r, p);
            return;
        }
        double[] goal = goal(r);
        if (goal == null) {
            pointless(r);
            return;
        }
        if (r.energy - cost(far(here, goal) + 2, speed(r)) < RESERVE) {
            Roboport p = nearest(r, goal);
            if (p != null) {
                visit(r, p);
                return;
            }
        }
        fly(r, goal, Stage.FLYING);
    }

    private double[] goal(Robot r) {
        if (r.step == Step.SITE) return above(r.sites.get(0).pos);
        Node n = f.byId(r.step == Step.SOURCE ? r.from : r.step == Step.TARGET ? r.to : r.mend);
        return n == null ? null : above(n.pos);
    }

    private void visit(Robot r, Roboport p) {
        r.port = p.id;
        p.guests++;
        fly(r, new double[]{Pos.x(p.pos) + 0.5, Pos.y(p.pos) + 2.1, Pos.z(p.pos) + 0.5}, Stage.TO_PORT);
    }

    /**
     * The best roboport to charge at on the way to a goal, or to rest in without one. Null when there is none, or when
     * it is better to go on without charging.
     */
    private Roboport nearest(Robot r, double[] goal) {
        RobotNet net = netOf(r);
        List<Roboport> all = net == null ? ports : net.ports;
        Roboport best = null;
        double least = Double.MAX_VALUE, straight = goal == null ? 0 : far(here, goal);
        for (Roboport p : all) {
            double[] at = above(p.pos);
            double way = far(here, at), rest = goal == null ? 0 : far(at, goal);
            // After charging, only a roboport that is closer to the goal helps.
            if (goal != null && r.energy >= FULL && rest > straight - 1) continue;
            double score = way + rest + CROWD * Math.max(0, p.guests - Roboport.PADS + 1);
            if (!p.powered()) score += 10_000;
            if (goal == null && p.room(r.kind) <= p.guests) score += 5_000;
            if (cost(way, speed(r)) > r.energy) score += 20_000 + 10 * way;
            if (score < least) {
                least = score;
                best = p;
            }
        }
        return best;
    }

    /** There is no roboport at all. It lands, and what it carries falls to the ground. */
    private void strand(Robot r) {
        long pos = Pos.of((int) Math.floor(here[0]), (int) Math.floor(here[1]), (int) Math.floor(here[2]));
        if (!site.there(pos)) {
            hover(r);
            return;
        }
        for (Stack s : r.cargo) site.drop(pos, s.item(), s.count());
        site.drop(pos, r.kind, 1);
        land(r);
    }

    private void land(Robot r) {
        landed.add(r);
        listener.landed(r);
    }

    private void hover(Robot r) {
        long now = f.time();
        r.flight = new Flight(here[0], here[1], here[2], here[0], here[1], here[2], here[1], now, RETRY);
        r.stage = Stage.HOVERING;
        r.due = now + RETRY;
        listener.flew(r);
    }

    // ---- At a roboport ----

    /** It is above the roboport that it wanted to go to. */
    private void reach(Robot r) {
        Roboport p = port(r);
        if (p == null) {
            route(r);
            return;
        }
        if (r.energy >= FULL && r.step == Step.HOME) {
            r.flight.at(f.time(), here);
            enter(r, p);
            return;
        }
        for (int i = 0; i < p.pads.length; i++) {
            if (p.pads[i] != null) continue;
            land(r, p, i);
            return;
        }
        p.queue.add(r);
        r.flight.at(f.time(), here);
        double[] at = RING[(int) (r.id % RING.length)];
        fly(r, new double[]{Pos.x(p.pos) + 0.5 + at[0], Pos.y(p.pos) + 2.1 + r.id % 3 * 0.35, Pos.z(p.pos) + 0.5 + at[1]}, Stage.WAITING);
    }

    /** Goes down onto a pad. */
    private void land(Robot r, Roboport p, int pad) {
        long now = f.time();
        r.flight.at(now, here);
        r.halt(now);
        p.pads[pad] = r;
        r.pad = pad;
        fly(r, new double[]{Pos.x(p.pos) + (pad % 2 == 0 ? 0.2 : 0.8), Pos.y(p.pos) + 1.3, Pos.z(p.pos) + (pad < 2 ? 0.2 : 0.8)}, Stage.CHARGING);
    }

    private void enter(Robot r, Roboport p) {
        if (p.room(r.kind) == 0) {
            halt(r);
            hover(r);
            return;
        }
        if (r.stage == Stage.CHARGING) {
            p.pads[r.pad] = null;
            r.flight.at(f.time(), here);
        }
        fly(r, new double[]{Pos.x(p.pos) + 0.5, Pos.y(p.pos) + 0.8, Pos.z(p.pos) + 0.5}, Stage.DOCKING);
    }

    private void dock(Robot r) {
        Roboport p = port(r);
        if (p == null || p.room(r.kind) == 0) {
            route(r);
            return;
        }
        p.guests--;
        p.insert(r.kind, 1);
        p.opened += r.kit;
        land(r);
    }

    // ---- Work ----

    /** Notes in the chests what this robot is going to fetch and to bring, or takes the note back. */
    private void book(Robot r, int sign) {
        if (r.step == Step.SOURCE) {
            Node n = f.byId(r.from);
            if (n instanceof LogisticChest c) c.booked.leaves(r.item, sign * r.count);
            else if (n instanceof Roboport p) p.booked.leaves(r.item, sign * r.count);
        }
        if ((r.step == Step.SOURCE || r.step == Step.TARGET) && r.to != 0 && f.byId(r.to) instanceof LogisticChest c) c.booked.comes(r.item, sign * r.count);
    }

    private void set(Robot r, Step step) {
        r.step = step;
        book(r, 1);
        route(r);
    }

    private void arrive(Robot r) {
        switch (r.stage) {
            case TO_PORT -> reach(r);
            case DOCKING -> dock(r);
            case HOVERING -> {
                if (r.step == Step.TARGET && r.to == 0) putAway(r);
                else route(r);
            }
            default -> {
                switch (r.step) {
                    case SOURCE -> fetch(r);
                    case TARGET -> bring(r);
                    case SITE -> work(r);
                    case REPAIR -> mend(r);
                    case HOME -> route(r);
                }
            }
        }
    }

    /** What it wanted to do is not there any more. */
    private void pointless(Robot r) {
        book(r, -1);
        if (r.step == Step.REPAIR) mending.remove(r.mend);
        if (r.step == Step.SOURCE && r.mend != 0) mending.remove(r.mend);
        finish(r);
    }

    /** Forgets its work and looks where to go with what it still carries. */
    private void finish(Robot r) {
        for (Order o : r.sites) o.robot = null;
        r.sites.clear();
        r.from = r.to = r.mend = 0;
        r.step = Step.HOME;
        if (r.cargo.isEmpty()) route(r);
        else putAway(r);
    }

    private void fetch(Robot r) {
        book(r, -1);
        Node n = f.byId(r.from);
        if (r.mend != 0) {
            if (n instanceof Roboport p) r.kit += p.openKit();
            else if (n instanceof LogisticChest c) r.kit += c.extract(r.item, 1) * f.catalog.kitPoints;
            if (r.kit > 0) {
                set(r, Step.REPAIR);
                return;
            }
            mending.remove(r.mend);
            finish(r);
            return;
        }
        int got = n instanceof LogisticChest c ? c.extract(r.item, r.count) : 0;
        r.put(r.item, got);
        r.count = got;
        if (got == 0) finish(r);
        else if (!r.sites.isEmpty()) set(r, Step.SITE);
        else if (r.to != 0) set(r, Step.TARGET);
        else putAway(r);
    }

    private void bring(Robot r) {
        book(r, -1);
        if (f.byId(r.to) instanceof LogisticChest c) {
            int n = Math.min(r.carries(r.item), c.accepts(r.item));
            if (n > 0) {
                c.insert(r.item, n);
                r.take(r.item, n);
            }
        }
        finish(r);
    }

    /** Brings what nobody needs to a storage chest. */
    private void putAway(Robot r) {
        r.flight.at(f.time(), here);
        r.step = Step.TARGET;
        r.to = 0;
        Stack s = r.cargo.get(0);
        RobotNet net = netOf(r);
        if (net == null) {
            if (ports.isEmpty()) {
                halt(r);
                strand(r);
                return;
            }
            Roboport p = nearest(r, null);
            r.port = p.id;
            net = p.robots;
        }
        LogisticChest c = store(net, s.item(), here);
        // Better in a chest of another kind than in the air.
        if (c == null) c = other(net, s.item());
        if (c == null) {
            net.full(f.time());
            halt(r);
            hover(r);
            return;
        }
        r.to = c.id;
        r.item = s.item();
        r.count = Math.min(s.count(), c.room(s.item()));
        set(r, Step.TARGET);
    }

    /** The storage chest for an item: one that is meant for it, or that has some, or else any with room. */
    private static LogisticChest store(RobotNet net, int item, double[] from) {
        LogisticChest best = null;
        double least = Double.MAX_VALUE;
        for (LogisticChest c : net.storages) {
            if (c.filter() != 0 && c.filter() != item) continue;
            double score = far(from, above(c.pos)) + (c.filter() == item ? 0 : c.count(item) > 0 ? 1_000_000 : 2_000_000);
            if (score >= least || c.room(item) == 0) continue;
            least = score;
            best = c;
        }
        return best;
    }

    private LogisticChest other(RobotNet net, int item) {
        LogisticChest best = null;
        double least = Double.MAX_VALUE;
        for (LogisticChest c : net.givers) {
            double far = far(here, above(c.pos));
            if (c.role != Role.PASSIVE || far >= least || c.room(item) == 0) continue;
            least = far;
            best = c;
        }
        return best;
    }

    private void work(Robot r) {
        Order o = r.sites.remove(0);
        o.robot = null;
        if (orders.get(o.pos) == o) {
            Site.Result result = o.brings() && r.carries(o.item) < o.count ? Site.Result.LATER : site.work(o, r::put);
            if (result == Site.Result.DONE && o.brings()) r.take(o.item, o.count);
            if (result == Site.Result.LATER) o.retry = f.time() + RETRY;
            // It may have been followed by another order for the same block.
            else if (orders.get(o.pos) == o) cancel(o.pos);
        }
        if (r.sites.isEmpty()) finish(r);
        else set(r, Step.SITE);
    }

    private void mend(Robot r) {
        mending.remove(r.mend);
        Node n = f.byId(r.mend);
        if (n != null && n.damage > 0) {
            int points = Math.min(r.kit, n.damage);
            n.damage -= points;
            r.kit -= points;
            listener.mended(n);
        }
        if (n != null && n.damage == 0) damaged.remove(n.id);
        r.mend = 0;
        RobotNet net = netOf(r);
        if (r.kit > 0 && net != null) {
            r.flight.at(f.time(), here);
            Node next = null;
            double least = NEXT_REPAIR;
            for (Node d : damaged.values()) {
                double far = far(here, above(d.pos));
                if (far >= least || mending.contains(d.id) || !net.builds(d.pos)) continue;
                least = far;
                next = d;
            }
            if (next != null) {
                r.mend = next.id;
                mending.add(next.id);
                set(r, Step.REPAIR);
                return;
            }
        }
        finish(r);
    }

    // ---- Handing out work ----

    /** One look for work in one network. */
    private final class Pass {
        final RobotNet net;
        final long now = f.time();
        final List<Robot> carriers = new ArrayList<>(), builders = new ArrayList<>();
        int hired;
        /** The chests that give each item, made only when somebody asks. */
        Map<Integer, List<LogisticChest>> stock;

        Pass(RobotNet net) {
            this.net = net;
        }

        void run() {
            for (Robot r : robots) {
                if (r.free() && r.energy >= Robot.BATTERY / 2 && netOf(r) == net) (r.builder ? builders : carriers).add(r);
            }
            if (ready(true)) {
                repair();
                build();
            }
            if (!ready(false)) return;
            supply(net.requesters);
            supply(net.buffers);
            clear();
        }

        /** True while there is a robot for more work. */
        boolean ready(boolean builder) {
            if (hired >= MOST) return false;
            if (!(builder ? builders : carriers).isEmpty()) return true;
            int kind = builder ? f.catalog.constructionRobot : f.catalog.logisticRobot;
            for (Roboport p : net.ports) if (p.powered() && p.holds(kind) > 0) return true;
            return false;
        }

        /** The closest robot that has nothing to do. The caller has checked that there is one. */
        Robot hire(boolean builder, long at) {
            hired++;
            int kind = builder ? f.catalog.constructionRobot : f.catalog.logisticRobot;
            double[] goal = above(at);
            double least = Double.MAX_VALUE;
            Roboport from = null;
            Robot best = null;
            for (Roboport p : net.ports) {
                if (!p.powered() || p.holds(kind) == 0) continue;
                double far = far(above(p.pos), goal);
                if (far >= least) continue;
                least = far;
                from = p;
            }
            for (Robot r : builder ? builders : carriers) {
                r.flight.at(now, here);
                double far = far(here, goal);
                if (far >= least) continue;
                least = far;
                best = r;
            }
            if (best != null) {
                (builder ? builders : carriers).remove(best);
                return best;
            }
            from.extract(kind, 1);
            Robot r = new Robot(nextId++, kind, builder);
            double x = Pos.x(from.pos) + 0.5, y = Pos.y(from.pos) + 0.8, z = Pos.z(from.pos) + 0.5;
            r.flight = new Flight(x, y, z, x, y, z, y, now, 1);
            r.due = now;
            r.port = from.id;
            robots.add(r);
            return r;
        }

        /** The chest that gives this item first: active providers, then storage and buffers, then passive providers, and the closest of them. */
        LogisticChest source(int item, long to, boolean buffers) {
            if (stock == null) {
                stock = new HashMap<>();
                for (LogisticChest c : net.givers) {
                    if (c.role == Role.REQUESTER && !c.clears()) continue;
                    for (int i = 0; i < c.item.length; i++) {
                        if (c.count[i] == 0) continue;
                        List<LogisticChest> have = stock.computeIfAbsent(c.item[i], k -> new ArrayList<>());
                        if (have.isEmpty() || have.get(have.size() - 1) != c) have.add(c);
                    }
                }
            }
            LogisticChest best = null;
            double least = Double.MAX_VALUE;
            double[] goal = above(to);
            for (LogisticChest c : stock.getOrDefault(item, List.of())) {
                int rank = switch (c.role) {
                    case ACTIVE -> 0;
                    case STORAGE -> 1;
                    case BUFFER -> buffers ? 1 : c.clears() && c.spare(item) > 0 ? 0 : -1;
                    case PASSIVE -> 2;
                    case REQUESTER -> c.spare(item) > 0 ? 0 : -1;
                };
                double score = rank * 1_000_000 + far(goal, above(c.pos));
                if (rank < 0 || score >= least || c.pos == to || c.available(item) <= 0) continue;
                least = score;
                best = c;
            }
            return best;
        }

        /** How many a robot can take from this chest for somebody who may use buffers, or may not. */
        int most(LogisticChest c, int item, boolean buffers) {
            return c.role == Role.REQUESTER || c.role == Role.BUFFER && !buffers ? c.spare(item) : c.available(item);
        }

        // ---- Logistic robots ----

        void supply(List<LogisticChest> chests) {
            record Need(LogisticChest c, int item, int[] more) {}
            List<Need> needs = new ArrayList<>();
            int n = chests.size();
            // Everybody gets to be the first one.
            for (int k = 0; k < n; k++) {
                LogisticChest c = chests.get((int) ((now / PASS + k) % n));
                for (int i = 0; i < LogisticChest.REQUESTS; i++) {
                    int item = c.wants(i);
                    if (item == 0) continue;
                    int more = Math.min(c.amount(i) - c.count(item) - c.booked.coming(item), c.room(item));
                    if (more > 0) needs.add(new Need(c, item, new int[]{more}));
                }
            }
            // One robot for each of them in turn, so that a large request does not take all.
            while (!needs.isEmpty()) {
                for (int i = 0; i < needs.size(); i++) {
                    if (!ready(false)) return;
                    Need need = needs.get(i);
                    LogisticChest from = source(need.item, need.c.pos, need.c.fromBuffers());
                    int k = from == null ? 0 : Math.min(Math.min(need.more[0], cargo()), most(from, need.item, need.c.fromBuffers()));
                    if (k > 0) {
                        send(from, need.c, need.item, k);
                        need.more[0] -= k;
                    }
                    if (k <= 0 || need.more[0] <= 0) needs.remove(i--);
                }
            }
        }

        /** Empties active providers, and takes away what other chests do not ask for any more. */
        void clear() {
            List<LogisticChest> full = new ArrayList<>();
            for (LogisticChest c : net.givers) if (c.role == Role.ACTIVE || c.clears()) full.add(c);
            while (!full.isEmpty()) {
                for (int i = 0; i < full.size(); i++) {
                    if (!ready(false)) return;
                    LogisticChest c = full.get(i);
                    int item = 0;
                    for (int s = 0; s < c.item.length && item == 0; s++) if (c.count[s] > 0 && c.spare(c.item[s]) > 0) item = c.item[s];
                    LogisticChest to = item == 0 ? null : store(net, item, above(c.pos));
                    if (to == null) {
                        if (item != 0) net.full(now);
                        full.remove(i--);
                        continue;
                    }
                    send(c, to, item, Math.min(Math.min(cargo(), c.spare(item)), to.room(item)));
                }
            }
        }

        void send(LogisticChest from, LogisticChest to, int item, int n) {
            Robot r = hire(false, from.pos);
            r.from = from.id;
            r.to = to.id;
            r.item = item;
            r.count = n;
            set(r, Step.SOURCE);
        }

        // ---- Construction robots ----

        void repair() {
            if (damaged.isEmpty() || f.catalog.repairKit == 0) return;
            for (Node n : List.copyOf(damaged.values())) {
                if (n.damage <= 0) {
                    damaged.remove(n.id);
                    continue;
                }
                if (mending.contains(n.id) || !net.builds(n.pos)) continue;
                if (!ready(true)) return;
                Roboport kits = null;
                for (Roboport p : net.ports) {
                    if (p.kits() > 0 && (kits == null || far(above(p.pos), above(n.pos)) < far(above(kits.pos), above(n.pos)))) kits = p;
                }
                Node from = kits != null ? kits : source(f.catalog.repairKit, n.pos, true);
                if (from == null) {
                    net.lacks(f.catalog.repairKit, now);
                    return;
                }
                Robot r = hire(true, from.pos);
                mending.add(n.id);
                r.mend = n.id;
                r.from = from.id;
                r.to = 0;
                r.item = f.catalog.repairKit;
                r.count = 1;
                if (r.kit > 0) set(r, Step.REPAIR);
                else set(r, Step.SOURCE);
            }
        }

        void build() {
            if (orders.isEmpty()) return;
            Set<Integer> missing = new HashSet<>();
            // The last robot that was sent for each item, while it has room for more.
            Map<Integer, Robot> open = new HashMap<>();
            List<Order> pointless = new ArrayList<>();
            for (Order o : orders.values()) {
                if (o.robot != null || o.retry > now || o.brings() && missing.contains(o.item) || !net.builds(o.pos)) continue;
                Robot last = o.kind == Order.Kind.BUILD ? open.get(o.item) : null;
                boolean joins = last != null && last.count + o.count <= cargo() && f.byId(last.from) instanceof LogisticChest c && c.available(o.item) >= o.count
                        && far(above(last.sites.get(last.sites.size() - 1).pos), above(o.pos)) <= NEXT_SITE;
                if (!joins && !ready(true)) {
                    if (open.isEmpty()) break;
                    continue;
                }
                LogisticChest from = o.brings() && !joins ? source(o.item, o.pos, true) : null;
                if (o.brings() && !joins && from == null) {
                    missing.add(o.item);
                    net.lacks(o.item, now);
                    continue;
                }
                Site.Result look = site.look(o);
                if (look != Site.Result.DONE) {
                    o.retry = now + RETRY;
                    if (look == Site.Result.POINTLESS) pointless.add(o);
                    continue;
                }
                if (joins) {
                    book(last, -1);
                    last.count += o.count;
                    book(last, 1);
                    last.sites.add(o);
                    o.robot = last;
                    if (last.count >= cargo()) open.remove(o.item);
                    continue;
                }
                // Something comes back, so there has to be a place for it.
                if ((o.kind == Order.Kind.REMOVE || o.kind == Order.Kind.UPGRADE) && store(net, o.kind == Order.Kind.REMOVE ? o.item : 0, above(o.pos)) == null) {
                    net.full(now);
                    continue;
                }
                Robot r = hire(true, from == null ? o.pos : from.pos);
                r.sites.add(o);
                o.robot = r;
                r.to = 0;
                r.item = o.item;
                r.count = o.count;
                r.from = from == null ? 0 : from.id;
                set(r, from == null ? Step.SITE : Step.SOURCE);
                if (o.kind == Order.Kind.BUILD && r.count < cargo()) open.put(o.item, r);
                else open.remove(o.item);
            }
            for (Order o : pointless) cancel(o.pos);
        }
    }

    // ---- Saving ----

    public void save(DataOutput out) throws IOException {
        out.writeLong(nextId);
        out.writeInt(orders.size());
        for (Order o : orders.values()) {
            out.writeByte(o.kind.ordinal());
            out.writeLong(o.pos);
            out.writeUTF(f.catalog.items.name(o.item));
            out.writeInt(o.count);
            out.writeLong(o.retry);
            out.writeInt(o.plan.length);
            out.write(o.plan);
        }
        out.writeInt(robots.size());
        for (Robot r : robots) {
            out.writeLong(r.id);
            out.writeUTF(f.catalog.items.name(r.kind));
            out.writeBoolean(r.builder);
            out.writeByte(r.step.ordinal());
            out.writeByte(r.stage.ordinal());
            Flight w = r.flight;
            for (double d : new double[]{w.x0(), w.y0(), w.z0(), w.x1(), w.y1(), w.z1(), w.top(), w.start()}) out.writeDouble(d);
            out.writeInt(w.ticks());
            out.writeLong(r.due);
            out.writeInt(r.energy);
            out.writeInt(r.spent());
            out.writeByte(r.pad);
            for (long l : new long[]{r.port, r.from, r.to, r.mend}) out.writeLong(l);
            out.writeUTF(f.catalog.items.name(r.item));
            out.writeInt(r.count);
            out.writeInt(r.kit);
            out.writeInt(r.cargo.size());
            for (Stack s : r.cargo) {
                out.writeUTF(f.catalog.items.name(s.item()));
                out.writeInt(s.count());
            }
            out.writeInt(r.sites.size());
            for (Order o : r.sites) out.writeLong(o.pos);
        }
    }

    /** After all machines are there. */
    public void load(DataInput in) throws IOException {
        nextId = in.readLong();
        for (int n = in.readInt(); n > 0; n--) {
            Order.Kind kind = Order.Kind.values()[in.readByte()];
            long pos = in.readLong();
            int item = f.catalog.items.id(in.readUTF()), count = in.readInt();
            long retry = in.readLong();
            byte[] plan = new byte[in.readInt()];
            in.readFully(plan);
            Order o = new Order(kind, pos, item, count, plan);
            o.retry = retry;
            orders.put(pos, o);
        }
        for (int n = in.readInt(); n > 0; n--) {
            Robot r = new Robot(in.readLong(), f.catalog.items.id(in.readUTF()), in.readBoolean());
            r.step = Step.values()[in.readByte()];
            r.stage = Stage.values()[in.readByte()];
            r.flight = new Flight(in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(), in.readInt());
            r.due = in.readLong();
            r.energy = in.readInt();
            r.restoreSpent(in.readInt());
            r.pad = in.readByte();
            r.port = in.readLong();
            r.from = in.readLong();
            r.to = in.readLong();
            r.mend = in.readLong();
            r.item = f.catalog.items.id(in.readUTF());
            r.count = in.readInt();
            r.kit = in.readInt();
            for (int k = in.readInt(); k > 0; k--) r.cargo.add(new Stack(f.catalog.items.id(in.readUTF()), in.readInt()));
            for (int k = in.readInt(); k > 0; k--) {
                long pos = in.readLong();
                Order o = orders.get(pos);
                // One that was called off is only a place to look at.
                if (o == null || o.robot != null) o = new Order(Order.Kind.REMOVE, pos, 0, 0, new byte[0]);
                else o.robot = r;
                r.sites.add(o);
            }
            robots.add(r);
            book(r, 1);
            if (r.mend != 0) mending.add(r.mend);
            if (r.stage != Stage.FLYING && r.stage != Stage.HOVERING && port(r) != null) port(r).guests++;
            if (r.stage == Stage.CHARGING && port(r) != null) port(r).pads[r.pad] = r;
        }
        // Who came first is served first.
        robots.stream().filter(r -> r.stage == Stage.WAITING && port(r) != null).sorted(Comparator.comparingDouble(r -> r.flight.start())).forEach(r -> port(r).queue.add(r));
        dirty = true;
    }
}
