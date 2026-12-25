package ferroworks.core;

import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.core.fluid.Boiler;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.Engine;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Fluids;
import ferroworks.core.fluid.Mover;
import ferroworks.core.fluid.Pump;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.fluid.Segment;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.fluid.Vat;
import ferroworks.core.node.Beacon;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.circuit.Circuits;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Combinator;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Frame;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Part;
import ferroworks.core.node.Pole;
import ferroworks.core.node.Port;
import ferroworks.core.node.RocketSilo;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.Turret;
import ferroworks.core.node.Wall;
import ferroworks.core.power.Battery;
import ferroworks.core.power.Coupler;
import ferroworks.core.power.PowerNet;
import ferroworks.core.power.Solar;
import ferroworks.core.rail.Rail;
import ferroworks.core.rail.RailSignal;
import ferroworks.core.rail.Railway;
import ferroworks.core.rail.TrainStop;
import ferroworks.core.robot.Fleet;
import ferroworks.core.robot.LogisticChest;
import ferroworks.core.robot.Roboport;
import ferroworks.core.swarm.Pollution;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The whole factory of one dimension. It knows nothing about Minecraft and keeps running while chunks are
 * unloaded. The same edits and ticks always give the same result, also across a save and a load.
 */
public final class Factory {
    public final Catalog catalog;
    public final Deposits deposits = new Deposits();
    public final Belts belts;
    /** Shared by the factories of all dimensions. Without technologies everything can be made. */
    public Research research = new Research();
    /** Receives items that are pushed off a belt by an edit. */
    public Belts.Spill spill = (pos, item) -> {};

    /** Told about things that only matter for drawing. */
    public interface Watcher {
        /** The inserter has just picked an item up or put it down. */
        void inserterTurned(Inserter i);

        /** The machine takes or gives other fluids now, so pipes next to it may look different. */
        default void portsChanged(Node n) {}

        /** A big machine was completed, changed or broken. */
        default void reshaped(Body b) {}

        /** A reactor got so hot that it melts. Only happens with {@link Factory#meltdown}. */
        default void melted(Reactor r) {}

        /** A rocket silo has started its launch sequence. */
        default void rocketStarted(RocketSilo silo) {}

        /** A rocket has left the world. With a satellite it brought space science packs. */
        default void rocketLanded(RocketSilo silo, boolean satellite, boolean first) {}
    }

    /** Rockets launched by all rocket silos of this dimension. */
    private int rocketsLaunched;

    public int rocketsLaunched() {
        return rocketsLaunched;
    }

    public void restoreRockets(int n) {
        rocketsLaunched = n;
    }

    public void rocketStarted(RocketSilo silo) {
        watcher.rocketStarted(silo);
    }

    public void rocketLanded(RocketSilo silo, boolean satellite) {
        boolean first = rocketsLaunched == 0;
        rocketsLaunched++;
        watcher.rocketLanded(silo, satellite, first);
    }

    private final List<RocketSilo> silos = new ArrayList<>();

    public List<RocketSilo> silos() {
        return Collections.unmodifiableList(silos);
    }

    public Watcher watcher = i -> {};

    /** What turrets shoot at. Ids are only valid while the game runs; 0 is nothing. */
    public interface Foes {
        /** The enemy a turret here should shoot at, or 0. */
        int find(long pos, int range);

        /** True while the enemy is alive, in range and in sight. */
        boolean valid(int foe, long pos, int range);

        void hit(int foe, int damage, Turret by);
    }

    public Foes foes = new Foes() {
        @Override
        public int find(long pos, int range) {
            return 0;
        }

        @Override
        public boolean valid(int foe, long pos, int range) {
            return false;
        }

        @Override
        public void hit(int foe, int damage, Turret by) {}
    };

    /** Blocks next to the factory that are not part of it, such as chests and machines of other mods. */
    public interface Outside {
        /** Something that takes and gives items on this side of a block, or null when there can never be anything. */
        Node at(long pos, Dir side);

        /** False when a block that is not part of the factory stands here. */
        default boolean free(long pos) {
            return true;
        }
    }

    public Outside outside = (pos, side) -> null;

    /** Whether reactors go on when they are too hot, until they melt, instead of shutting down. */
    public boolean meltdown;
    /** How bright the sun shines, in thousandths. */
    public int sun;

    public final Pollution pollution = new Pollution();
    public final Fleet fleet = new Fleet(this);
    /** Red and green circuit wires, and the signals on them. */
    public final Circuits circuits = new Circuits(this);
    /** Rails, train stops, rail signals and rolling stock. */
    public final Railway railway = new Railway(this);

    private final Map<Long, Node> cells = new HashMap<>();
    private final Map<Long, Node> byId = new HashMap<>();
    // Each list is in id order, which is also the order of placement.
    private final List<Node> nodes = new ArrayList<>();
    private final List<Drill> drills = new ArrayList<>();
    private final List<Crafter> crafters = new ArrayList<>();
    private final List<Crafter> controls = new ArrayList<>();
    private final List<Lab> labs = new ArrayList<>();
    private final List<Inserter> inserters = new ArrayList<>();
    /** Everything with fluid in it. */
    private final List<Node> fluidNodes = new ArrayList<>();
    private final List<Node> fluidTickers = new ArrayList<>();
    private final List<Turret> turrets = new ArrayList<>();
    private final List<Pole> poles = new ArrayList<>();
    private final List<Coupler> couplers = new ArrayList<>();
    private final List<Solar> solars = new ArrayList<>();
    private final List<Beacon> beacons = new ArrayList<>();
    /** The machines that get something from beacons. */
    private Collection<Machine> shared = List.of();
    private final List<Body> bodies = new ArrayList<>();
    /** Big machines that have to look at their blocks again. */
    private final Set<Body> loose = new LinkedHashSet<>();
    private List<PowerNet> nets = List.of();
    private List<Segment> segments = List.of();
    private final Set<Node> relink = new LinkedHashSet<>();
    private boolean powerDirty, fluidDirty, hallsDirty, beaconsDirty;
    private long nextId = 1;
    private long time;

    public Factory(Catalog catalog) {
        this.catalog = catalog;
        belts = new Belts((pos, item) -> spill.drop(pos, item));
    }

    public long time() {
        return time;
    }

    public long nextId() {
        return nextId;
    }

    public void restoreClock(long time, long nextId) {
        this.time = time;
        this.nextId = nextId;
    }

    // ---- Looking things up ----

    /** The node in a cell, or null. */
    public Node at(long pos) {
        return cells.get(pos);
    }

    /** The node that handles items for a cell, or null. */
    public Node masterAt(long pos) {
        Node n = cells.get(pos);
        return n == null ? null : n.master();
    }

    /** What a machine that touches this side of a cell gives items to and takes them from, or null. */
    public Node partner(long pos, Dir side) {
        Node n = cells.get(pos);
        if (n instanceof Rail) {
            ferroworks.core.rail.RollingStock wagon = railway.parkedCargo(pos);
            return wagon == null ? n : wagon;
        }
        return n == null ? outside.at(pos, side) : n.shut() ? null : n;
    }

    public Node byId(long id) {
        return byId.get(id);
    }

    public List<Node> nodes() {
        return Collections.unmodifiableList(nodes);
    }

    public Collection<PowerNet> nets() {
        flush();
        return nets;
    }

    public List<Coupler> couplers() {
        return Collections.unmodifiableList(couplers);
    }

    public List<Beacon> beacons() {
        flush();
        return Collections.unmodifiableList(beacons);
    }

    public List<Solar> solars() {
        return Collections.unmodifiableList(solars);
    }

    /** Brings a machine power over a cable of its own. All machines in its network share it. */
    public void feed(Machine m, long joules) {
        flush();
        if (m.net == null) nets.add(PowerNet.alone(m));
        m.addIntake(joules);
    }

    public List<Segment> segments() {
        flush();
        return segments;
    }

    /** False while the recipe or one of its results still has to be researched. */
    public boolean unlocked(Recipe r) {
        if (!research.unlocked(r.name())) return false;
        for (Stack s : r.out()) if (!research.unlocked(catalog.items.name(s.item()))) return false;
        return true;
    }

    /** Lets every inserter look again, for changes that reach all machines at once. */
    public void wakeAll() {
        for (Node n : nodes) n.changed();
    }

    // ---- Editing ----

    public Node place(String proto, long pos, Dir dir) {
        return place(proto, pos, dir, false);
    }

    /** @param exit for undergrounds: true for the end where items come up. For couplers: true when they give power away */
    public Node place(String proto, long pos, Dir dir, boolean exit) {
        Proto p = catalog.protos.get(proto);
        if (p == null) throw new IllegalArgumentException("unknown machine " + proto);
        if (cells.containsKey(pos)) throw new IllegalStateException(Pos.str(pos) + " is taken");
        Node n = create(nextId++, p, pos, dir, exit);
        add(n);
        return n;
    }

    /** Makes a node without adding it. */
    public Node create(long id, Proto p, long pos, Dir dir, boolean exit) {
        return switch (p.kind()) {
            case BELT, UNDERGROUND, SPLITTER -> new BeltNode(id, p, pos, dir, exit);
            case INSERTER -> new Inserter(this, id, p, pos, dir);
            case CHEST -> p.category().isEmpty() ? new Chest(this, id, p, pos, dir) : new LogisticChest(this, id, p, pos, dir);
            case CRAFTER, FURNACE -> new Crafter(this, id, p, pos, dir);
            case DRILL -> new Drill(this, id, p, pos, dir);
            case POLE -> new Pole(id, p, pos, dir);
            case LAB -> new Lab(this, id, p, pos, dir);
            case FRAME -> new Frame(id, p, pos, dir);
            case WALL -> new Wall(id, p, pos, dir);
            case TURRET -> switch (p.category()) {
                case Turret.LASER -> new LaserTurret(this, id, p, pos, dir);
                case Turret.FLAME -> new FlameTurret(this, id, p, pos, dir);
                default -> new Turret(this, id, p, pos, dir);
            };
            case PIPE, TUNNEL, TANK, HEAT_PIPE -> new FluidNode(this, id, p, pos, dir);
            case PUMP -> new Pump(this, id, p, pos, dir);
            case PUMPJACK -> new Pumpjack(this, id, p, pos, dir);
            case BOILER -> new Boiler(this, id, p, pos, dir);
            case ENGINE -> p.isControl() ? new Turbine(this, id, p, pos, dir) : new Engine(this, id, p, pos, dir);
            case COUPLER -> new Coupler(id, p, pos, dir, exit);
            case PORT -> new Port(id, p, pos, dir);
            case CASING, GLASS, INNER -> new Part(id, p, pos, dir);
            case TURBINE -> new Turbine(this, id, p, pos, dir);
            case VAT -> new Vat(this, id, p, pos, dir);
            case REACTOR -> new Reactor(this, id, p, pos, dir);
            case COOLER -> new Cooler(this, id, p, pos, dir);
            case EXCHANGER -> new Exchanger(this, id, p, pos, dir);
            case MOVER -> new Mover(this, id, p, pos, dir);
            case SOLAR -> new Solar(id, p, pos, dir);
            case BATTERY -> new Battery(id, p, pos, dir);
            case BEACON -> new Beacon(this, id, p, pos, dir);
            case ROBOPORT -> new Roboport(this, id, p, pos, dir);
            case COMBINATOR -> new Combinator(id, p, pos, dir);
            case RAIL -> new Rail(id, p, pos, dir);
            case TRAIN_STOP -> new TrainStop(id, p, pos, dir);
            case RAIL_SIGNAL -> new RailSignal(id, p, pos, dir);
            case ROCKET_SILO -> new RocketSilo(this, id, p, pos, dir);
            case LOCOMOTIVE, CARGO_WAGON, FLUID_WAGON -> throw new IllegalArgumentException(p.name() + " is placed on rails");
        };
    }

    public void add(Node n) {
        cells.put(n.pos, n);
        byId.put(n.id, n);
        nodes.add(n);
        switch (n) {
            case BeltNode b -> belts.add(b.belt);
            case Inserter i -> inserters.add(i);
            case Crafter c -> {
                crafters.add(c);
                if (c.proto.isHall()) controls.add(c);
                hallsDirty |= !controls.isEmpty();
            }
            case Frame fr -> hallsDirty |= !controls.isEmpty();
            case Port p -> hallsDirty |= !controls.isEmpty();
            case Drill d -> drills.add(d);
            case Lab l -> labs.add(l);
            case RocketSilo s -> silos.add(s);
            case Turret t -> turrets.add(t);
            case Pole p -> poles.add(p);
            case Coupler c -> couplers.add(c);
            case Solar s -> solars.add(s);
            case Beacon b -> beacons.add(b);
            case FluidNode f when f instanceof Pump || f instanceof Boiler || f instanceof Pumpjack || f instanceof Exchanger || f instanceof Mover -> fluidTickers.add(f);
            case Vat v -> fluidTickers.add(v);
            case Reactor r -> fluidTickers.add(r);
            case Cooler c -> fluidTickers.add(c);
            default -> {}
        }
        if (n instanceof Big b && b.body() != null) {
            bodies.add(b.body());
            loose.add(b.body());
        }
        loosenBodies(n.pos);
        if (n.boxes().length > 0) {
            fluidNodes.add(n);
            loosenFluids();
        }
        powerDirty |= matters(n);
        beaconsDirty |= n.proto.slots() > 0;
        fleet.came(n);
        railway.came(n);
        touchAround(n);
    }

    /** True for what changes the electric networks when it comes or goes. */
    private static boolean matters(Node n) {
        return !(n instanceof BeltNode || n instanceof Chest || n instanceof Turret t && !t.needsElectricity() || n instanceof Wall || n instanceof Port || n instanceof Part);
    }

    private void loosenBodies(long pos) {
        for (Body b : bodies) if (b.covers(pos)) loose.add(b);
    }

    /** Lets a big machine look at its blocks again, for changes that the factory cannot see. */
    public void recheck(Body b) {
        loose.add(b);
    }

    /** Lets everything around this node look up again what it touches. */
    public void relink(Node n) {
        touchAround(n);
    }

    /**
     * The control block of the larger machine that this place belongs to, or would belong to if it were finished. Of
     * several, one that only has to be joined comes first, and then the nearest one. Null when there is none.
     */
    public Node controlFor(long pos) {
        flush();
        Node n = masterAt(pos);
        if (n instanceof Port p && p.control() != null) return p.control();
        if (n != null && n.proto.isControl()) return n;
        Node best = null;
        long least = Long.MAX_VALUE;
        for (Body b : bodies) {
            if (b.complete() || !b.covers(pos)) continue;
            long far = apart(b.control.pos, pos) + (b.fault() == Body.Fault.APART ? 0 : FAR);
            if (far >= least) continue;
            best = b.control;
            least = far;
        }
        return best;
    }

    /** More than any distance within a big machine. */
    private static final int FAR = 1 << 20;

    /** The square of the distance. */
    private static long apart(long a, long b) {
        long x = Pos.x(a) - Pos.x(b), y = Pos.y(a) - Pos.y(b), z = Pos.z(a) - Pos.z(b);
        return x * x + y * y + z * z;
    }

    /** Makes one machine out of the blocks around this control block. Returns false when they do not fit yet. */
    public boolean join(Node control) {
        flush();
        if (control instanceof Big b && b.body() != null) {
            Body body = b.body();
            body.settle(this);
            flush();
            if (body.fault() == Body.Fault.APART) {
                body.join(true);
                recheck(body);
                flush();
            }
            return body.complete();
        }
        return false;
    }

    /** The control block for each block that came together with it, and every other machine itself. */
    public Node whole(Node n) {
        if (n == null || !n.proto.isBrought()) return n;
        Body b = wholeAt(n.pos);
        return b == null ? n : b.control;
    }

    /** The machine that is a single item and has a block in this place, or null. */
    public Body wholeAt(long pos) {
        for (Body b : bodies) if (b.control.pos == pos ? b.shape.isWhole() : b.brought(pos)) return b;
        return null;
    }

    /** Says that the blocks around this control block belong together as soon as all of them are there, as in a copy. */
    public void expect(Node control) {
        if (control instanceof Big b && b.body() != null) {
            b.body().join(true);
            recheck(b.body());
        }
    }

    public List<Lab> labs() {
        return Collections.unmodifiableList(labs);
    }

    public List<Turret> turrets() {
        return Collections.unmodifiableList(turrets);
    }

    /** The control blocks of all big machines. */
    public List<Body> bodies() {
        return Collections.unmodifiableList(bodies);
    }

    /** Puts nodes in id order. Needed once after loading, because regions are read one after the other. */
    public void sort() {
        for (List<? extends Node> l : List.of(nodes, drills, crafters, controls, labs, silos, turrets, inserters, fluidNodes, fluidTickers, poles, couplers, solars, beacons)) {
            l.sort(Comparator.comparingLong(n -> n.id));
        }
        bodies.sort(Comparator.comparingLong(b -> b.control.id));
        fleet.sort();
    }

    /** Removes a node and hands everything inside it to the sink. The block itself is not included. */
    public void remove(Node n, Node.ItemSink sink) {
        if (byId.remove(n.id) == null) return;
        n.drops(this, sink);
        if (n instanceof Rail) {
            ferroworks.core.rail.RollingStock car = railway.onRail(n.pos);
            if (car != null) {
                railway.remove(car, sink);
            }
        }
        circuits.removed(n.pos);
        cells.remove(n.pos);
        nodes.remove(n);
        switch (n) {
            case BeltNode b -> {
                for (int item : belts.remove(b.pos)) sink.accept(item, 1);
            }
            case Inserter i -> inserters.remove(i);
            case Crafter c -> {
                crafters.remove(c);
                hallsDirty |= !controls.isEmpty();
                if (controls.remove(c)) {
                    c.open(List.of());
                    c.dissolve().forEach(this::touchAround);
                }
            }
            case Frame fr -> hallsDirty |= !controls.isEmpty();
            case Port p -> hallsDirty |= !controls.isEmpty();
            case Drill d -> drills.remove(d);
            case Lab l -> labs.remove(l);
            case RocketSilo s -> silos.remove(s);
            case Turret t -> turrets.remove(t);
            case Pole p -> poles.remove(p);
            case Coupler c -> couplers.remove(c);
            case Solar s -> solars.remove(s);
            case Beacon b -> beacons.remove(b);
            case FluidNode f -> fluidTickers.remove(f);
            case Vat v -> fluidTickers.remove(v);
            case Reactor r -> fluidTickers.remove(r);
            case Cooler c -> fluidTickers.remove(c);
            default -> {}
        }
        if (n instanceof Big b && b.body() != null) {
            Body gone = b.body();
            bodies.remove(gone);
            loose.remove(gone);
            if (gone.complete()) {
                gone.end(this);
                watcher.reshaped(gone);
            }
            for (Body o : bodies) if (!o.complete() && o.touches(gone)) loose.add(o);
        }
        loosenBodies(n.pos);
        if (n.boxes().length > 0) {
            loosenFluids();
            fluidNodes.remove(n);
        }
        powerDirty |= matters(n);
        beaconsDirty |= n.proto.slots() > 0;
        fleet.went(n);
        railway.went(n);
        relink.remove(n);
        touchAround(n);
    }

    /**
     * Puts another machine in the place of this one, or the same one looking another way, and returns it. Settings and
     * what was inside go along as far as they fit, and the rest goes to the sink.
     */
    public Node swap(Node old, Proto p, Dir dir, boolean exit, Node.ItemSink sink) {
        prepareSave();
        belts.lines();
        List<Circuits.Wire> kept = List.copyOf(circuits.wiresAt(old.pos));
        String setting = circuits.describe(old.pos);
        Node now = create(nextId++, p, old.pos, dir, exit);
        now.damage = Math.min(old.damage, p.health() - 1);
        if (now instanceof BeltNode b) {
            int[][] items = belts.tileItems(((BeltNode) old).belt);
            remove(old, (item, n) -> {});
            b.takeOver(this, (BeltNode) old, items, sink);
        } else {
            now.takeOver(this, old, sink);
            // Looking another way, it would be the front of another place.
            if (dir != old.dir && now instanceof Big b && b.body() != null && b.body().shape != Shape.JOINED) b.body().join(false);
            if (dir != old.dir && now instanceof Crafter c) c.join(false);
            remove(old, (item, n) -> {});
        }
        add(now);
        if (Circuits.connects(now)) {
            for (Circuits.Wire w : kept) circuits.connect(w.a(), w.sideA(), w.b(), w.sideB(), w.color());
            if (now.proto == old.proto || Circuits.controlled(now) && Circuits.controlled(old)) circuits.apply(now.pos, setting);
        }
        return now;
    }

    /** The other end of an underground belt, or the other half of a splitter, or null. */
    public BeltNode mate(BeltNode b) {
        flush();
        belts.lines();
        if (b.isSplitter()) {
            if (!b.belt.paired()) return null;
            for (Dir side : new Dir[]{b.dir.left(), b.dir.right()}) {
                if (at(Pos.step(b.pos, side)) instanceof BeltNode o && b.belt.isPairedWith(o.belt)) return o;
            }
            return null;
        }
        if (b.belt.kind == Belt.Kind.ENTRY) return b.belt.out() == null ? null : (BeltNode) at(b.belt.out().pos);
        if (b.belt.kind == Belt.Kind.EXIT) for (Belt in : b.belt.ins()) if (in.kind == Belt.Kind.ENTRY && in.dir == b.dir) return (BeltNode) at(in.pos);
        return null;
    }

    /** Takes health away and returns true when nothing is left. The caller then removes the machine. */
    public boolean hurt(Node n, int damage) {
        n.damage += damage;
        fleet.hurt(n);
        return n.damage >= n.proto.health();
    }

    /** Takes the segments apart. Every box then holds its own share until they are built again. */
    public void loosenFluids() {
        if (fluidDirty) return;
        Fluids.share(segments);
        segments = List.of();
        fluidDirty = true;
    }

    /** Works out again what beacons do, after their cards or their power have changed. */
    public void shareCards() {
        beaconsDirty = true;
    }

    /** Marks every node that may reach into this one. Arms are at most two blocks long. */
    private void touchAround(Node n) {
        for (int z = -2; z <= 2; z++) {
            for (int x = -2; x <= 2; x++) {
                Node other = cells.get(Pos.add(n.pos, x, 0, z));
                if (other != null) relink.add(other);
            }
        }
        // Input and output blocks may look up or down.
        for (int y = -1; y <= 1; y += 2) if (cells.get(Pos.add(n.pos, 0, y, 0)) instanceof Port p) relink.add(p);
        // Ore falls from the output blocks of a big drill onto belts below them.
        for (Dir d : Dir.ALL) if (d.dy == 0 && cells.get(Pos.add(n.pos, d.dx, 1, d.dz)) instanceof Port p) relink.add(p);
    }

    private void flush() {
        hallsDirty = false;
        if (!loose.isEmpty()) {
            List<Body> todo = List.copyOf(loose);
            loose.clear();
            for (Body b : Body.update(this, todo, bodies)) {
                powerDirty = beaconsDirty = true;
                for (Port p : b.ports()) touchAround(p);
                watcher.reshaped(b);
            }
        }
        if (beaconsDirty) {
            beaconsDirty = false;
            if (!beacons.isEmpty() || !shared.isEmpty()) shared = Beacon.share(beacons, shared);
        }
        if (!relink.isEmpty()) {
            for (Node n : relink) n.link(this);
            relink.clear();
        }
        if (fluidDirty) {
            segments = Fluids.build(this, fluidNodes);
            fluidDirty = false;
        }
        if (powerDirty) {
            nets = PowerNet.build(this, poles, nodes);
            powerDirty = false;
        }
    }

    /** Makes the stored fluid amounts of all boxes current, for saving. */
    public void prepareSave() {
        flush();
        Fluids.share(segments);
    }

    // ---- Running ----

    /** One Minecraft tick, a twentieth of a second. */
    public void tick() {
        flush();
        circuits.tick();
        for (PowerNet net : nets) net.solve(sun);
        for (int i = 0, n = fluidTickers.size(); i < n; i++) fluidTickers.get(i).tick(this);
        for (int i = 0, n = drills.size(); i < n; i++) drills.get(i).tick(this);
        for (int i = 0, n = crafters.size(); i < n; i++) crafters.get(i).tick(this);
        for (int i = 0, n = labs.size(); i < n; i++) labs.get(i).tick(this);
        for (int i = 0, n = silos.size(); i < n; i++) silos.get(i).tick(this);
        for (int i = 0, n = beacons.size(); i < n; i++) beacons.get(i).tick(this);
        for (int i = 0, n = inserters.size(); i < n; i++) inserters.get(i).tick(this);
        for (int i = 0, n = turrets.size(); i < n; i++) turrets.get(i).tick(this);
        belts.tick();
        pollution.tick(nodes, time);
        fleet.tick();
        railway.tick();
        time++;
    }
}
