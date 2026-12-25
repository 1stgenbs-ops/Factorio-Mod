package ferroworks.core.rail;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.circuit.Circuits;
import ferroworks.core.circuit.Signals;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Mover;
import ferroworks.core.fluid.Segment;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rails, train stops, rail signals and the rolling stock of one factory.
 *
 * <p>Rails join the rails on their four sides. Rolling stock stands on rails and is no block. Coupled cars form a
 * {@link Train}, which follows rails from one cell to the next; the cars behind follow the way that the leading car
 * took. Automated trains look for the nearest train stop with the name of the next stop in their schedule, and rail
 * signals keep two trains out of the same stretch of track.
 */
public final class Railway {
    /** Thousandths of a block per tick: 6 blocks a second. */
    public static final int TOP_SPEED = 300, ACCELERATION = 8, BRAKING = 15;
    /** Joules that a moving locomotive burns per tick: 600 kW. */
    public static final long BURN = 30_000;
    /** Thousandths of a unit that a pump moves into or out of a fluid wagon per tick. */
    static final long PUMP_RATE = 1000 * FluidNode.UNIT;
    /** Longest schedule. */
    public static final int STOPS = 16;
    private static final Dir[] SIDES = {Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST};

    private final Factory f;
    private final List<Train> trains = new ArrayList<>();
    private final Map<Long, RollingStock> stock = new LinkedHashMap<>();
    /** The car on each rail. */
    private final Map<Long, RollingStock> occupied = new HashMap<>();
    private final List<TrainStop> stops = new ArrayList<>();
    private final List<RailSignal> signals = new ArrayList<>();
    private long nextId = 1;
    private long revision;

    public Railway(Factory f) {
        this.f = f;
    }

    /** Changes whenever rolling stock comes, goes or moves, so that clients can be told. */
    public long revision() {
        return revision;
    }

    public List<Train> trains() {
        return Collections.unmodifiableList(trains);
    }

    public List<RollingStock> stock() {
        return List.copyOf(stock.values());
    }

    public RollingStock byId(long id) {
        return stock.get(id);
    }

    public List<TrainStop> stops() {
        return Collections.unmodifiableList(stops);
    }

    public List<RailSignal> signals() {
        return Collections.unmodifiableList(signals);
    }

    // ---- Track ----

    public boolean rail(long pos) {
        return f.at(pos) instanceof Rail;
    }

    /** The rails next to this rail. */
    public List<Long> links(long rail) {
        List<Long> out = new ArrayList<>(4);
        for (Dir d : SIDES) {
            long n = Pos.step(rail, d);
            if (rail(n)) out.add(n);
        }
        return out;
    }

    static Dir between(long from, long to) {
        int dx = Pos.x(to) - Pos.x(from), dz = Pos.z(to) - Pos.z(from);
        for (Dir d : SIDES) if (d.dx == dx && d.dz == dz) return d;
        return Dir.NORTH;
    }

    /** The rails from one rail to another, both included, or an empty list when there is no way. */
    public List<Long> route(long from, long to) {
        if (!rail(from) || !rail(to)) return List.of();
        Map<Long, Long> came = new HashMap<>();
        ArrayDeque<Long> todo = new ArrayDeque<>();
        came.put(from, from);
        todo.add(from);
        while (!todo.isEmpty()) {
            long at = todo.poll();
            if (at == to) {
                List<Long> path = new ArrayList<>();
                for (long p = to; ; p = came.get(p)) {
                    path.add(p);
                    if (p == from) break;
                }
                Collections.reverse(path);
                return path;
            }
            for (long n : links(at)) if (!came.containsKey(n)) {
                came.put(n, at);
                todo.add(n);
            }
        }
        return List.of();
    }

    /** The rails next to a train stop. */
    public List<Long> railsOf(TrainStop s) {
        List<Long> out = new ArrayList<>(4);
        for (Dir d : SIDES) {
            long n = Pos.step(s.pos, d);
            if (rail(n)) out.add(n);
        }
        return out;
    }

    /** The rail next to a rail signal, or 0. Signals look along the track, so the rail is to their left or right. */
    public long railOf(RailSignal s) {
        for (Dir d : new Dir[]{s.dir.left(), s.dir.right(), s.dir.opposite(), s.dir}) {
            long n = Pos.step(s.pos, d);
            if (rail(n)) return n;
        }
        return 0;
    }

    /** The train stop next to this rail at which a train stands, or null. */
    public TrainStop stopAt(long rail) {
        for (Dir d : SIDES) if (f.at(Pos.step(rail, d)) instanceof TrainStop s) return s;
        return null;
    }

    // ---- Blocks and rolling stock ----

    public void came(Node n) {
        if (n instanceof TrainStop s) stops.add(s);
        else if (n instanceof RailSignal s) signals.add(s);
        else if (n instanceof Rail) revision++;
    }

    /** A rail, stop or signal is removed. Rolling stock on a removed rail is given back by the caller. */
    public void went(Node n) {
        if (n instanceof TrainStop s) stops.remove(s);
        else if (n instanceof RailSignal s) signals.remove(s);
        revision++;
    }

    /** The rolling stock on this rail, or null. */
    public RollingStock at(long cell) {
        return occupied.get(cell);
    }

    /** A cargo wagon that stands still at a train stop on this rail, or null. Inserters load and unload it. */
    public RollingStock parkedCargo(long cell) {
        RollingStock c = occupied.get(cell);
        return c != null && c.cargo() && c.parked() ? c : null;
    }

    /**
     * Puts rolling stock on a rail. It couples with rolling stock on the rails next to it.
     *
     * @return the new car, or null when there is no rail or the rail is taken
     */
    public RollingStock place(String proto, long cell, Dir dir) {
        Proto p = f.catalog.protos.get(proto);
        if (p == null || !rail(cell) || occupied.containsKey(cell)) return null;
        if (p.kind() != Proto.Kind.LOCOMOTIVE && p.kind() != Proto.Kind.CARGO_WAGON && p.kind() != Proto.Kind.FLUID_WAGON) return null;
        Train t = new Train(f, nextId++);
        RollingStock c = new RollingStock(f, nextId++, p, cell, dir.horizontal() ? dir : Dir.NORTH, t);
        t.cars.add(c);
        trains.add(t);
        stock.put(c.id, c);
        occupied.put(cell, c);
        couple(c);
        revision++;
        wake(cell);
        return c;
    }

    /** Joins the train of this car with trains that end on neighbouring rails. */
    private void couple(RollingStock c) {
        for (long n : links(c.cell)) {
            RollingStock o = occupied.get(n);
            if (o == null || o.train == c.train) continue;
            Train a = c.train, b = o.train;
            if (!end(a, c) || !end(b, o)) continue;
            // a ends with c, b begins with o.
            if (a.cars.get(a.cars.size() - 1) != c) Collections.reverse(a.cars);
            if (b.cars.get(0) != o) Collections.reverse(b.cars);
            a.cars.addAll(b.cars);
            trains.remove(b);
            for (RollingStock x : b.cars) replace(x, a);
            a.reset = true;
            a.route = List.of();
            a.waiting = false;
        }
    }

    private static boolean end(Train t, RollingStock c) {
        return t.cars.get(0) == c || t.cars.get(t.cars.size() - 1) == c;
    }

    private static void replace(RollingStock x, Train t) {
        x.train = t;
    }

    /** Takes one car off the rails and splits its train. Everything inside goes to the sink. */
    public void remove(RollingStock c, Node.ItemSink sink) {
        if (stock.remove(c.id) == null) return;
        occupied.remove(c.cell);
        c.drops(f, sink);
        Train t = c.train;
        int i = t.cars.indexOf(c);
        List<RollingStock> before = new ArrayList<>(t.cars.subList(0, i)), after = new ArrayList<>(t.cars.subList(i + 1, t.cars.size()));
        trains.remove(t);
        for (List<RollingStock> part : List.of(before, after)) {
            if (part.isEmpty()) continue;
            Train n = new Train(f, nextId++);
            n.cars.addAll(part);
            n.automatic = t.automatic;
            n.schedule.addAll(t.schedule);
            for (RollingStock x : part) replace(x, n);
            trains.add(n);
        }
        revision++;
        wake(c.cell);
    }

    /** Rolling stock on this rail, which is being removed. */
    public RollingStock onRail(long cell) {
        return occupied.get(cell);
    }

    private void wake(long cell) {
        for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
            Node n = f.at(Pos.add(cell, x, 0, z));
            if (n instanceof Inserter) n.changed();
            if (n != null) f.relink(n);
        }
    }

    // ---- Running ----

    public void tick() {
        for (Train t : trains) drive(t);
        updateSignals();
        fluids();
        for (Train t : trains) park(t);
    }

    private RollingStock leader(Train t) {
        return t.heading > 0 ? t.cars.get(t.cars.size() - 1) : t.cars.get(0);
    }

    /** Lays the path out from where the cars stand. */
    private void layout(Train t) {
        t.path.clear();
        List<RollingStock> order = new ArrayList<>(t.cars);
        if (t.heading < 0) Collections.reverse(order);
        // Behind the last car: the rail that it came from, if that is free and joined.
        RollingStock tail = order.get(0);
        if (tail.prev != 0 && rail(tail.prev) && links(tail.cell).contains(tail.prev) && !order.stream().anyMatch(c -> c.cell == tail.prev)) t.path.add(tail.prev);
        for (RollingStock c : order) t.path.add(c.cell);
        t.lead = t.path.size() - 1;
        t.progress = 0;
        t.reset = false;
    }

    private boolean stopped(Train t) {
        return t.speed == 0 && t.progress == 0;
    }

    private void drive(Train t) {
        if (t.reset) layout(t);
        boolean go = wants(t);
        t.redSignal = 0;
        if (go) {
            // Slow down before the destination and before red signals.
            int left = distanceToStop(t);
            if (left == 0) go = false;
            else {
                int allowed = left < 0 ? TOP_SPEED : (int) Math.min(TOP_SPEED, Math.sqrt(2.0 * BRAKING * Math.max(0, left * 1000 - t.progress)) + BRAKING);
                t.speed = Math.min(t.speed + ACCELERATION, allowed);
            }
        }
        if (!go) t.speed = Math.max(0, t.speed - BRAKING * 2);
        if (t.speed == 0) {
            // Stands still between two rails: roll on to the next one or back to the last one.
            if (t.progress > 0) {
                if (t.progress >= 500 && advance(t)) t.progress = 0;
                else t.progress = 0;
                revision++;
            }
            return;
        }
        if (!burn(t)) {
            t.speed = 0;
            t.state = Train.State.NO_FUEL;
            return;
        }
        t.progress += t.speed;
        while (t.progress >= 1000) {
            if (!advance(t)) {
                t.progress = 0;
                t.speed = 0;
                break;
            }
            t.progress -= 1000;
        }
        revision++;
    }

    /** Takes fuel from the locomotives. */
    private boolean burn(Train t) {
        for (RollingStock c : t.cars) {
            if (c.burner == null || c.burner.empty()) continue;
            if (c.burner.use(f, c, BURN) > 0) return true;
        }
        return false;
    }

    /** Moves the train one rail further, if it may. */
    private boolean advance(Train t) {
        RollingStock lead = leader(t);
        long next = nextCell(t);
        if (next == 0) return false;
        RollingStock there = occupied.get(next);
        if (there != null && there.train != t) {
            t.state = Train.State.BLOCKED;
            return false;
        }
        // The rail that the last car leaves.
        long tail = t.path.get(t.lead - t.cars.size() + 1);
        if (there != null && there.cell != tail) {
            t.state = Train.State.BLOCKED;
            return false;
        }
        for (RollingStock c : t.cars) occupied.remove(c.cell);
        t.lead++;
        List<RollingStock> order = new ArrayList<>(t.cars);
        if (t.heading < 0) Collections.reverse(order);
        for (int i = 0; i < order.size(); i++) {
            RollingStock c = order.get(order.size() - 1 - i);
            long was = c.cell;
            c.cell = t.path.get(t.lead - i);
            c.prev = was == c.cell ? c.prev : was;
            occupied.put(c.cell, c);
        }
        t.routeAt = Math.min(t.routeAt + 1, Math.max(0, t.route.size() - 1));
        wake(tail);
        wake(lead.cell);
        return true;
    }

    /** The rail that the leading car goes to next, or 0. */
    private long nextCell(Train t) {
        if (t.lead + 1 < t.path.size()) return t.path.get(t.lead + 1);
        long here = t.path.get(t.lead);
        long next = 0;
        if (t.routeAt + 1 < t.route.size() && t.route.get(t.routeAt).longValue() == here) next = t.route.get(t.routeAt + 1);
        else {
            // Follow the track while there is only one way.
            long from = t.lead > 0 ? t.path.get(t.lead - 1) : leader(t).prev;
            List<Long> ways = new ArrayList<>();
            for (long n : links(here)) if (n != from && occupied.get(n) == null || n != from && occupied.get(n).train == t) ways.add(n);
            if (ways.size() == 1) next = ways.get(0);
            else if (ways.isEmpty()) {
                // A dead end: go back.
                if (from != 0 && links(here).contains(from)) next = from;
            } else next = ways.get(0);
        }
        if (next == 0 || !links(here).contains(next)) return 0;
        // Never run into the train itself, except into the rail that its last car leaves.
        RollingStock there = occupied.get(next);
        if (there != null && there.train == t && next != t.path.get(t.lead - t.cars.size() + 1)) return 0;
        if (redAhead(t, here, next)) return 0;
        t.path.add(next);
        return next;
    }

    /** How many rails are left to the destination, or -1 when it has none. */
    private int distanceToStop(Train t) {
        if (t.route.isEmpty()) return -1;
        long here = t.path.get(t.lead);
        if (t.route.get(t.routeAt) != here) return -1;
        return t.route.size() - 1 - t.routeAt;
    }

    /** Whether the train wants to move, and works out where to. */
    private boolean wants(Train t) {
        if (t.waiting) {
            if (waitOver(t)) {
                t.waiting = false;
                t.index = t.schedule.isEmpty() ? 0 : (t.index + 1) % t.schedule.size();
                t.route = List.of();
                if (!t.automatic) t.stepping = false;
            } else {
                t.state = Train.State.WAITING;
                return false;
            }
        }
        if (!t.automatic && !t.stepping) {
            t.state = Train.State.MANUAL;
            return false;
        }
        if (t.schedule.isEmpty()) {
            t.state = Train.State.NO_SCHEDULE;
            return false;
        }
        if (t.locomotive() == null) {
            t.state = Train.State.NO_LOCOMOTIVE;
            return false;
        }
        if (t.cars.stream().noneMatch(c -> c.burner != null && !c.burner.empty())) {
            t.state = Train.State.NO_FUEL;
            return false;
        }
        if (arrived(t)) return false;
        if (t.route.isEmpty() || !routeValid(t)) {
            if (!plan(t)) return false;
        }
        if (t.route.size() == 1) {
            arrive(t);
            return false;
        }
        t.state = Train.State.MOVING;
        return true;
    }

    private boolean routeValid(Train t) {
        for (long p : t.route) if (!rail(p)) return false;
        long here = t.path.get(t.lead);
        for (int i = t.routeAt; i < t.route.size(); i++) if (t.route.get(i).longValue() == here) {
            t.routeAt = i;
            return true;
        }
        return false;
    }

    /** Looks for the nearest stop with the name of the current stop of the schedule, in either direction. */
    private boolean plan(Train t) {
        Train.Stop stop = t.current();
        long here = t.path.get(t.lead);
        List<Long> best = null;
        boolean reverse = false;
        boolean any = false;
        for (TrainStop s : stops) {
            if (s.name().isEmpty() || !s.name().equals(stop.name())) continue;
            any = true;
            for (long rail : railsOf(s)) {
                List<Long> r = route(here, rail);
                if (r.isEmpty()) continue;
                if (best == null || r.size() < best.size()) {
                    best = r;
                    reverse = false;
                    t.target = s.pos;
                }
            }
        }
        // The other end of the train can lead, too.
        if (t.cars.size() > 0) {
            RollingStock tail = t.heading > 0 ? t.cars.get(0) : t.cars.get(t.cars.size() - 1);
            for (TrainStop s : stops) {
                if (s.name().isEmpty() || !s.name().equals(stop.name())) continue;
                for (long rail : railsOf(s)) {
                    List<Long> r = route(tail.cell, rail);
                    if (r.isEmpty()) continue;
                    if (best == null || r.size() < best.size()) {
                        best = r;
                        reverse = true;
                        t.target = s.pos;
                    }
                }
            }
        }
        if (best == null) {
            t.state = any ? Train.State.NO_PATH : Train.State.NO_STOP;
            t.stepping = false;
            return false;
        }
        if (reverse && stopped(t)) {
            t.heading = -t.heading;
            layout(t);
        } else if (reverse) {
            return false;
        }
        t.route = best;
        t.routeAt = 0;
        // Drop rails ahead that belong to an old way.
        while (t.path.size() > t.lead + 1) t.path.remove(t.path.size() - 1);
        if (best.size() == 1) {
            arrive(t);
            return false;
        }
        return true;
    }

    private boolean arrived(Train t) {
        if (t.route.isEmpty() || !stopped(t)) return false;
        if (t.routeAt >= t.route.size() - 1 && t.route.get(t.route.size() - 1).longValue() == t.path.get(t.lead).longValue()) {
            arrive(t);
            return true;
        }
        return false;
    }

    private void arrive(Train t) {
        t.waiting = true;
        t.waitedSince = f.time();
        t.changedAt = f.time();
        t.route = List.of();
        t.state = Train.State.WAITING;
        park(t);
    }

    private boolean waitOver(Train t) {
        Train.Stop s = t.current();
        if (s == null) return true;
        long waited = f.time() - t.waitedSince;
        return switch (s.condition()) {
            case Train.Wait.TIME -> waited >= s.seconds() * 20L;
            case Train.Wait.FULL -> cargoFull(t);
            case Train.Wait.EMPTY -> cargoEmpty(t);
            case Train.Wait.INACTIVITY -> f.time() - t.changedAt >= s.seconds() * 20L;
            case Train.Wait.CIRCUIT -> circuit(t);
        };
    }

    private boolean cargoFull(Train t) {
        boolean any = false;
        for (RollingStock c : t.cars) {
            if (c.cargo()) {
                any = true;
                if (!c.full()) return false;
            } else if (c.fluidWagon()) {
                any = true;
                if (c.fluidAmount < c.capacity()) return false;
            }
        }
        return any || f.time() - t.waitedSince >= 20;
    }

    private boolean cargoEmpty(Train t) {
        for (RollingStock c : t.cars) {
            if (c.cargo() && !c.empty()) return false;
            if (c.fluidWagon() && c.fluidAmount > 0) return false;
        }
        return true;
    }

    /** The circuit condition of the stop that it waits at, or true when the stop has none. */
    private boolean circuit(Train t) {
        if (t.target == 0 || !(f.at(t.target) instanceof TrainStop)) return true;
        Circuits.Setup s = f.circuits.setting(t.target);
        if (s == null || !s.condition) return true;
        return s.test(f.circuits.input(t.target, Circuits.IN));
    }

    /** A train stands at a stop while it waits there, or while it stands still in manual mode next to one. */
    private void park(Train t) {
        boolean still = stopped(t);
        boolean atStop = false;
        if (still) for (RollingStock c : t.cars) if (stopAt(c.cell) != null) atStop = true;
        boolean now = still && atStop;
        if (now != t.parked) {
            t.parked = now;
            for (RollingStock c : t.cars) {
                c.changed();
                wake(c.cell);
            }
        }
    }

    /**
     * Where a car is drawn: x, y, z of its middle in blocks, and the yaw in degrees of the way that it looks.
     * {@code partial} is how far the next tick is, from 0 to 1.
     */
    public double[] pose(RollingStock c, double partial) {
        Train t = c.train;
        double f = t.progress / 1000.0;
        if (t.speed > 0) f = Math.min(1, f + t.speed * partial / 1000.0);
        long ahead = ahead(c);
        double x = Pos.x(c.cell) + 0.5, y = Pos.y(c.cell), z = Pos.z(c.cell) + 0.5;
        double yaw;
        if (ahead != 0 && f > 0) {
            Dir in = c.prev != 0 && c.prev != c.cell ? between(c.prev, c.cell) : between(c.cell, ahead);
            Dir out = between(c.cell, ahead);
            if (in == out || in == out.opposite()) {
                x += out.dx * f;
                z += out.dz * f;
                yaw = yaw(out);
            } else {
                // A quarter circle from the side that it came from to the side that it goes to.
                double cx = x - in.dx * 0.5 + out.dx * 0.5, cz = z - in.dz * 0.5 + out.dz * 0.5;
                double a0 = Math.atan2(z - cz, x - cx), a1 = Math.atan2(out.dz * 0.5, out.dx * 0.5);
                double d = a1 - a0;
                while (d > Math.PI) d -= 2 * Math.PI;
                while (d < -Math.PI) d += 2 * Math.PI;
                double a = a0 + d * f;
                x = cx + 0.5 * Math.cos(a);
                z = cz + 0.5 * Math.sin(a);
                double tx = -Math.sin(a) * Math.signum(d), tz = Math.cos(a) * Math.signum(d);
                yaw = Math.toDegrees(Math.atan2(tz, tx));
            }
        } else {
            Dir look = c.prev != 0 && c.prev != c.cell && links(c.cell).contains(c.prev) ? between(c.prev, c.cell) : c.dir;
            // Cars behind the leading end look back along the train.
            yaw = yaw(look);
        }
        return new double[]{x, y, z, yaw};
    }

    private static double yaw(Dir d) {
        return Math.toDegrees(Math.atan2(d.dz, d.dx));
    }

    /** The rail that this car moves to next, or 0. */
    private long ahead(RollingStock c) {
        Train t = c.train;
        if (t.reset || t.path.isEmpty()) return 0;
        List<RollingStock> order = new ArrayList<>(t.cars);
        if (t.heading < 0) Collections.reverse(order);
        int i = order.indexOf(c);
        if (i < 0) return 0;
        int at = t.lead - (order.size() - 1 - i);
        return at + 1 < t.path.size() ? t.path.get(at + 1) : 0;
    }

    public boolean moving(RollingStock c) {
        return c.train.speed > 0;
    }

    // ---- Signals ----

    /** The block behind a signal: the rails that a train reaches after passing it, up to the next signals. */
    private Set<Long> block(RailSignal s) {
        Set<Long> block = new HashSet<>();
        long rail = railOf(s);
        if (rail == 0) return block;
        ArrayDeque<Long> todo = new ArrayDeque<>();
        block.add(rail);
        todo.add(rail);
        while (!todo.isEmpty()) {
            long at = todo.poll();
            for (long n : links(at)) {
                if (block.contains(n)) continue;
                if (guarded(n)) continue;
                block.add(n);
                todo.add(n);
            }
        }
        return block;
    }

    /** True when a rail signal stands next to this rail. */
    private boolean guarded(long rail) {
        for (RailSignal s : signals) if (railOf(s) == rail) return true;
        return false;
    }

    private void updateSignals() {
        for (RailSignal s : signals) {
            boolean free = true;
            for (long rail : block(s)) if (occupied.containsKey(rail)) free = false;
            s.green = free;
        }
    }

    /** True when a red signal stands at the rail that the train would enter, looking the way that it goes. */
    private boolean redAhead(Train t, long here, long next) {
        Dir dir = between(here, next);
        for (RailSignal s : signals) {
            if (s.dir != dir || railOf(s) != next) continue;
            // Red only because of another train.
            for (long rail : block(s)) {
                RollingStock c = occupied.get(rail);
                if (c != null && c.train != t) {
                    t.redSignal = s.pos;
                    t.state = Train.State.RED_SIGNAL;
                    return true;
                }
            }
        }
        return false;
    }

    public boolean green(RailSignal s) {
        return s.green;
    }

    // ---- Fluids ----

    private void fluids() {
        for (RollingStock w : stock.values()) {
            if (!w.fluidWagon() || !w.parked()) continue;
            for (Dir d : SIDES) {
                Node n = f.at(Pos.step(w.cell, d));
                if (!(n instanceof FluidNode fn)) continue;
                Dir side = d.opposite();
                if (n instanceof Mover m) {
                    if (m.dir == side.opposite()) {
                        // The pump presses into the wagon.
                        Box out = m.boxes()[1];
                        pull(w, out.segment, PUMP_RATE);
                    } else if (m.dir == side) {
                        // The pump takes from the wagon.
                        Box in = m.boxes()[0];
                        push(w, in.segment, PUMP_RATE);
                    }
                    continue;
                }
                Box b = Box.at(n, side);
                if (b == null || b.segment == null) continue;
                Segment s = b.segment;
                // Pipes and tanks level out with the wagon.
                long room = w.capacity();
                if (s.amount > 0 && (w.fluid == 0 || w.fluidAmount == 0 || s.fluid == w.fluid)) {
                    long total = s.amount + w.fluidAmount, capacity = s.capacity + room;
                    long want = capacity == 0 ? 0 : total * room / capacity;
                    if (want > w.fluidAmount) pull(w, s, Math.min(PUMP_RATE, want - w.fluidAmount + 1));
                    else if (want < w.fluidAmount) push(w, s, Math.min(PUMP_RATE, w.fluidAmount - want + 1));
                } else if (s.amount == 0 && w.fluidAmount > 0) {
                    long total = w.fluidAmount, capacity = s.capacity + room;
                    long want = total * room / capacity;
                    if (want < w.fluidAmount) push(w, s, Math.min(PUMP_RATE, w.fluidAmount - want + 1));
                }
            }
        }
    }

    private static void pull(RollingStock w, Segment s, long most) {
        if (s == null || s.amount == 0) return;
        if (w.fluidAmount > 0 && w.fluid != s.fluid) return;
        long room = w.capacity() - w.fluidAmount;
        long n = Math.min(Math.min(most, room), s.amount);
        if (n <= 0) return;
        w.fluid = s.fluid;
        w.fluidAmount += s.drain(n);
        w.train.touched();
    }

    private static void push(RollingStock w, Segment s, long most) {
        if (s == null || w.fluidAmount == 0) return;
        long n = s.fill(w.fluid, Math.min(most, w.fluidAmount));
        if (n <= 0) return;
        w.fluidAmount -= n;
        if (w.fluidAmount == 0) w.fluid = 0;
        w.train.touched();
    }

    // ---- Circuit network ----

    /** What a train stop or rail signal puts on the circuit networks that it is wired to. */
    public void circuitOutputs(Node n, java.util.function.BiConsumer<String, Integer> out) {
        if (n instanceof RailSignal s) {
            if (!s.green) out.accept(Signals.VIRTUAL + "red", 1);
            return;
        }
        if (!(n instanceof TrainStop s)) return;
        Set<Train> seen = new HashSet<>();
        for (long rail : railsOf(s)) {
            RollingStock c = occupied.get(rail);
            if (c == null || !c.parked() || !seen.add(c.train)) continue;
            for (RollingStock x : c.train.cars) {
                if (x.cargo()) for (int i = 0; i < x.item.length; i++) {
                    if (x.count[i] > 0) out.accept(f.catalog.items.name(x.item[i]), x.count[i]);
                }
                if (x.fluidWagon() && x.fluidAmount >= UNIT && x.fluid != 0) out.accept(Signals.fluid(f.catalog.fluids.name(x.fluid)), (int) (x.fluidAmount / UNIT));
            }
            out.accept(Signals.VIRTUAL + "t", 1);
        }
    }

    private static final long UNIT = RollingStock.UNIT;

    // ---- Saving ----

    public void save(DataOutput out) throws IOException {
        out.writeLong(nextId);
        out.writeInt(trains.size());
        for (Train t : trains) {
            out.writeLong(t.id);
            out.writeBoolean(t.automatic);
            out.writeInt(t.index);
            out.writeByte(t.heading);
            out.writeBoolean(t.waiting);
            out.writeLong(t.waitedSince);
            out.writeLong(t.changedAt);
            out.writeLong(t.target);
            out.writeInt(t.schedule.size());
            for (Train.Stop s : t.schedule) {
                out.writeUTF(s.name());
                out.writeByte(s.condition().ordinal());
                out.writeInt(s.seconds());
            }
            out.writeInt(t.cars.size());
            for (RollingStock c : t.cars) {
                out.writeUTF(c.proto.name());
                out.writeLong(c.id);
                out.writeByte(c.dir.ordinal());
                c.saveStock(f, out);
            }
        }
    }

    public void load(DataInput in, int version) throws IOException {
        if (version < 13) return;
        nextId = in.readLong();
        for (int n = in.readInt(); n > 0; n--) {
            Train t = new Train(f, in.readLong());
            t.automatic = in.readBoolean();
            t.index = in.readInt();
            t.heading = in.readByte();
            t.waiting = in.readBoolean();
            t.waitedSince = in.readLong();
            t.changedAt = in.readLong();
            t.target = in.readLong();
            for (int k = in.readInt(); k > 0; k--) {
                String name = in.readUTF();
                int wait = in.readByte(), seconds = in.readInt();
                t.schedule.add(new Train.Stop(name, Train.Wait.values()[Math.floorMod(wait, Train.Wait.values().length)], seconds));
            }
            for (int k = in.readInt(); k > 0; k--) {
                String name = in.readUTF();
                long id = in.readLong();
                Dir dir = Dir.ALL[in.readByte() & 7];
                Proto p = f.catalog.protos.get(name);
                RollingStock c = new RollingStock(f, id, p == null ? f.catalog.protos.get("cargo_wagon") : p, 0, dir, t);
                c.loadStock(f, in);
                if (p == null || !rail(c.cell) || occupied.containsKey(c.cell)) continue;
                t.cars.add(c);
                stock.put(c.id, c);
                occupied.put(c.cell, c);
            }
            if (!t.cars.isEmpty()) trains.add(t);
            t.reset = true;
        }
        trains.sort(Comparator.comparingLong(t -> t.id));
    }
}
