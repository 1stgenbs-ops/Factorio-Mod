package ferroworks.core.power;

import ferroworks.core.Pos;
import ferroworks.core.Factory;
import ferroworks.core.fluid.Engine;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Pole;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One electric network: everything reachable over the wires between poles. */
public final class PowerNet {
    public final List<Pole> poles = new ArrayList<>();
    public final List<Machine> consumers = new ArrayList<>();
    public final List<Engine> engines = new ArrayList<>();
    /** Share of the demand that was met, 0 to {@link Machine#FULL}. */
    public int satisfaction;
    /** Joules in the last tick. */
    public long demand, supply, capacity;

    public void solve() {
        demand = 0;
        capacity = 0;
        for (int i = 0, n = consumers.size(); i < n; i++) demand += consumers.get(i).demand;
        for (Engine e : engines) capacity += e.reserve();
        supply = Math.min(demand, capacity);
        satisfaction = demand == 0 ? (capacity > 0 ? Machine.FULL : 0) : (int) (supply * Machine.FULL / demand);
        long left = supply;
        for (int i = 0; i < engines.size(); i++) {
            Engine e = engines.get(i);
            // Same share for every engine; the last one also takes what rounding left over.
            long share = capacity == 0 ? 0 : i == engines.size() - 1 ? left : supply * e.reserved() / capacity;
            share = Math.min(share, e.reserved());
            e.produce(share);
            left -= share;
        }
    }

    /** Builds all networks of a factory from its poles. */
    public static List<PowerNet> build(Factory f, List<Pole> poles, List<Node> nodes) {
        for (Node n : nodes) {
            if (n instanceof Machine m) m.net = null;
            if (n instanceof Engine e) e.net = null;
        }
        Map<Long, List<Pole>> grid = new HashMap<>();
        for (Pole p : poles) {
            p.net = null;
            p.wires.clear();
            grid.computeIfAbsent(gridKey(p.pos, 0, 0), k -> new ArrayList<>()).add(p);
        }
        for (Pole p : poles) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (Pole q : grid.getOrDefault(gridKey(p.pos, dx, dz), List.of())) {
                        if (p != q && inReach(p, q)) p.wires.add(q);
                    }
                }
            }
        }
        List<PowerNet> nets = new ArrayList<>();
        for (Pole start : poles) {
            if (start.net != null) continue;
            PowerNet net = new PowerNet();
            nets.add(net);
            start.net = net;
            net.poles.add(start);
            for (int i = 0; i < net.poles.size(); i++) {
                for (Pole q : net.poles.get(i).wires) {
                    if (q.net != null) continue;
                    q.net = net;
                    net.poles.add(q);
                }
            }
        }
        // In id order, so that a machine covered by two networks always joins the older one.
        for (Pole p : poles) {
            int half = (p.proto.supply() - p.sizeX()) / 2;
            for (int y = -half; y < p.proto.h() + half; y++) {
                for (int z = -half; z < p.sizeZ() + half; z++) {
                    for (int x = -half; x < p.sizeX() + half; x++) {
                        Node n = f.at(Pos.add(p.pos, x, y, z));
                        if (n instanceof Engine e && e.net == null) e.net = p.net;
                        else if (n instanceof Machine m && m.burner == null && m.net == null && m.proto.watts() > 0) m.net = p.net;
                    }
                }
            }
        }
        for (Node n : nodes) {
            if (n instanceof Engine e && e.net != null) e.net.engines.add(e);
            else if (n instanceof Machine m && m.net != null) m.net.consumers.add(m);
        }
        return nets;
    }

    private static long gridKey(long pos, int dx, int dz) {
        return Pos.of((Pos.x(pos) >> 5) + dx, 0, (Pos.z(pos) >> 5) + dz);
    }

    /** Distance between the middles of the poles, against the shorter of the two wires. */
    private static boolean inReach(Pole a, Pole b) {
        int reach = Math.min(a.proto.reach(), b.proto.reach());
        long dx = 4L * (Pos.x(a.pos) - Pos.x(b.pos)) + 2L * (a.sizeX() - b.sizeX());
        long dy = 4L * (Pos.y(a.pos) - Pos.y(b.pos));
        long dz = 4L * (Pos.z(a.pos) - Pos.z(b.pos)) + 2L * (a.sizeZ() - b.sizeZ());
        return dx * dx + dy * dy + dz * dz <= (long) reach * reach;
    }
}
