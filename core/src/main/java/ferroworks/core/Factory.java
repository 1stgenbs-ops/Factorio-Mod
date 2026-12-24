package ferroworks.core;

import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.core.fluid.Boiler;
import ferroworks.core.fluid.Engine;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Fluids;
import ferroworks.core.fluid.Pump;
import ferroworks.core.fluid.Segment;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Pole;
import ferroworks.core.power.PowerNet;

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
    /** Receives items that are pushed off a belt by an edit. */
    public Belts.Spill spill = (pos, item) -> {};

    /** Told about things that only matter for drawing. */
    public interface Watcher {
        /** The inserter has just picked an item up or put it down. */
        void inserterTurned(Inserter i);
    }

    public Watcher watcher = i -> {};

    private final Map<Long, Node> cells = new HashMap<>();
    private final Map<Long, Node> byId = new HashMap<>();
    // Each list is in id order, which is also the order of placement.
    private final List<Node> nodes = new ArrayList<>();
    private final List<Drill> drills = new ArrayList<>();
    private final List<Crafter> crafters = new ArrayList<>();
    private final List<Inserter> inserters = new ArrayList<>();
    private final List<FluidNode> fluidNodes = new ArrayList<>();
    private final List<FluidNode> fluidTickers = new ArrayList<>();
    private final List<Pole> poles = new ArrayList<>();
    private List<PowerNet> nets = List.of();
    private List<Segment> segments = List.of();
    private final Set<Node> relink = new LinkedHashSet<>();
    private boolean powerDirty, fluidDirty;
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

    /** The node that covers a cell, or null. */
    public Node at(long pos) {
        return cells.get(pos);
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

    public List<Segment> segments() {
        flush();
        return segments;
    }

    // ---- Editing ----

    /** True when nothing is in the way of this machine. {@code pos} is its lowest corner. */
    public boolean fits(Proto proto, long pos, Dir dir) {
        boolean turned = dir == Dir.EAST || dir == Dir.WEST;
        int sx = turned ? proto.d() : proto.w(), sz = turned ? proto.w() : proto.d();
        for (int y = 0; y < proto.h(); y++) {
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) if (cells.containsKey(Pos.add(pos, x, y, z))) return false;
            }
        }
        return true;
    }

    public Node place(String proto, long pos, Dir dir) {
        return place(proto, pos, dir, false);
    }

    /** @param exit for undergrounds: true for the end where items come up */
    public Node place(String proto, long pos, Dir dir, boolean exit) {
        Proto p = catalog.protos.get(proto);
        if (p == null) throw new IllegalArgumentException("unknown machine " + proto);
        if (!fits(p, pos, dir)) throw new IllegalStateException(Pos.str(pos) + " is taken");
        Node n = create(nextId++, p, pos, dir, exit);
        add(n);
        return n;
    }

    /** Makes a node without adding it. */
    public Node create(long id, Proto p, long pos, Dir dir, boolean exit) {
        return switch (p.kind()) {
            case BELT, UNDERGROUND, SPLITTER -> new BeltNode(id, p, pos, dir, exit);
            case INSERTER -> new Inserter(this, id, p, pos, dir);
            case CHEST -> new Chest(this, id, p, pos, dir);
            case CRAFTER, FURNACE -> new Crafter(this, id, p, pos, dir);
            case DRILL -> new Drill(this, id, p, pos, dir);
            case POLE -> new Pole(id, p, pos, dir);
            case PIPE -> new FluidNode(this, id, p, pos, dir);
            case PUMP -> new Pump(this, id, p, pos, dir);
            case BOILER -> new Boiler(this, id, p, pos, dir);
            case ENGINE -> new Engine(this, id, p, pos, dir);
        };
    }

    public void add(Node n) {
        eachCell(n, c -> cells.put(c, n));
        byId.put(n.id, n);
        nodes.add(n);
        switch (n) {
            case BeltNode b -> {
                for (Belt belt : b.belts) belts.add(belt);
            }
            case Inserter i -> inserters.add(i);
            case Crafter c -> crafters.add(c);
            case Drill d -> drills.add(d);
            case Pole p -> poles.add(p);
            case FluidNode f -> {
                fluidNodes.add(f);
                if (f instanceof Pump || f instanceof Boiler) fluidTickers.add(f);
                loosenFluids();
            }
            default -> {}
        }
        powerDirty |= !(n instanceof BeltNode || n instanceof Chest);
        touchAround(n);
    }

    /** Puts nodes in id order. Needed once after loading, because regions are read one after the other. */
    public void sort() {
        for (List<? extends Node> l : List.of(nodes, drills, crafters, inserters, fluidNodes, fluidTickers, poles)) {
            l.sort(Comparator.comparingLong(n -> n.id));
        }
    }

    /** Removes a node and hands everything inside it to the sink. The block itself is not included. */
    public void remove(Node n, Node.ItemSink sink) {
        if (byId.remove(n.id) == null) return;
        n.drops(this, sink);
        eachCell(n, cells::remove);
        nodes.remove(n);
        switch (n) {
            case BeltNode b -> {
                for (Belt belt : b.belts) for (int item : belts.remove(belt.pos)) sink.accept(item, 1);
            }
            case Inserter i -> inserters.remove(i);
            case Crafter c -> crafters.remove(c);
            case Drill d -> drills.remove(d);
            case Pole p -> poles.remove(p);
            case FluidNode f -> {
                loosenFluids();
                fluidNodes.remove(f);
                fluidTickers.remove(f);
            }
            default -> {}
        }
        powerDirty |= !(n instanceof BeltNode || n instanceof Chest);
        relink.remove(n);
        touchAround(n);
    }

    private void loosenFluids() {
        if (fluidDirty) return;
        Fluids.share(segments);
        segments = List.of();
        fluidDirty = true;
    }

    private interface CellVisitor {
        void visit(long cell);
    }

    private static void eachCell(Node n, CellVisitor v) {
        for (int y = 0; y < n.proto.h(); y++) {
            for (int z = 0; z < n.sizeZ(); z++) {
                for (int x = 0; x < n.sizeX(); x++) v.visit(Pos.add(n.pos, x, y, z));
            }
        }
    }

    /** Marks every node that may reach into this one. Arms are at most two blocks long. */
    private void touchAround(Node n) {
        for (int y = 0; y < n.proto.h(); y++) {
            for (int z = -2; z < n.sizeZ() + 2; z++) {
                for (int x = -2; x < n.sizeX() + 2; x++) {
                    Node other = cells.get(Pos.add(n.pos, x, y, z));
                    if (other != null) relink.add(other);
                }
            }
        }
    }

    private void flush() {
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
        for (PowerNet net : nets) net.solve();
        for (int i = 0, n = fluidTickers.size(); i < n; i++) fluidTickers.get(i).tick(this);
        for (int i = 0, n = drills.size(); i < n; i++) drills.get(i).tick(this);
        for (int i = 0, n = crafters.size(); i < n; i++) crafters.get(i).tick(this);
        for (int i = 0, n = inserters.size(); i < n; i++) inserters.get(i).tick(this);
        belts.tick();
        time++;
    }
}
