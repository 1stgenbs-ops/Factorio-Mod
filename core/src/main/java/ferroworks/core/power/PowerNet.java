package ferroworks.core.power;

import ferroworks.core.Pos;
import ferroworks.core.Factory;
import ferroworks.core.fluid.Generator;
import ferroworks.core.fluid.Turbine;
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
    public final List<Generator> engines = new ArrayList<>();
    public final List<Coupler> couplers = new ArrayList<>();
    /** Share of the demand that was met, 0 to {@link Machine#FULL}. */
    public int satisfaction;
    /** Joules in the last tick. What couplers give away is not part of the demand. */
    public long demand, supply, capacity;

    /** Uses power from the cables of other mods first, then steam. */
    public void solve() {
        demand = 0;
        long cables = 0, wanted = 0, steam = 0;
        for (int i = 0, n = consumers.size(); i < n; i++) {
            Machine m = consumers.get(i);
            demand += m.demand;
            cables += m.intake();
        }
        for (Coupler c : couplers) {
            cables += c.brings();
            wanted += c.wants();
        }
        for (Generator e : engines) steam += e.reserve();
        capacity = cables + steam;
        supply = Math.min(demand, capacity);
        satisfaction = demand == 0 ? (capacity > 0 ? Machine.FULL : 0) : (int) (supply * Machine.FULL / demand);

        long left = Math.min(demand, cables);
        long used = supply - left, spare = Math.min(wanted, steam - used);
        if (cables > 0) {
            for (int i = 0, n = consumers.size(); i < n && left > 0; i++) left -= consumers.get(i).useIntake(left);
        }
        for (Coupler c : couplers) {
            long part = c.gives() ? Math.min(c.wants(), spare) : Math.min(c.brings(), left);
            c.move(part);
            if (c.gives()) spare -= part;
            else left -= part;
            if (c.gives()) used += part;
        }
        left = used;
        for (int i = 0; i < engines.size(); i++) {
            Generator e = engines.get(i);
            // Same share for every engine; the last one also takes what rounding left over.
            long share = steam == 0 ? 0 : i == engines.size() - 1 ? left : used * e.reserved() / steam;
            share = Math.min(share, e.reserved());
            e.produce(share);
            left -= share;
        }
    }

    /** A network without poles, for one machine that has a cable of its own. */
    public static PowerNet alone(Machine m) {
        PowerNet net = new PowerNet();
        net.consumers.add(m);
        m.net = net;
        return net;
    }

    /** Builds all networks of a factory from its poles. */
    public static List<PowerNet> build(Factory f, List<Pole> poles, List<Node> nodes) {
        for (Node n : nodes) if (n instanceof Machine m) m.net = null;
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
            int half = p.proto.supply() / 2;
            for (int y = -half; y <= half; y++) {
                for (int z = -half; z <= half; z++) {
                    for (int x = -half; x <= half; x++) {
                        Node n = f.at(Pos.add(p.pos, x, y, z));
                        if (n != null) n = n.master();
                        if (n instanceof Machine m && (m.needsElectricity() || m instanceof Coupler || m instanceof Generator) && m.net == null) m.net = p.net;
                    }
                }
            }
        }
        for (Node n : nodes) {
            if (n instanceof Generator g) {
                if (((Machine) n).net != null) ((Machine) n).net.engines.add(g);
                else if (n instanceof Turbine t) t.idle();
            } else if (n instanceof Coupler c && c.net != null) c.net.couplers.add(c);
            else if (n instanceof Machine m && m.net != null) m.net.consumers.add(m);
            else if (n instanceof Machine m && m.intake() > 0) nets.add(alone(m));
        }
        return nets;
    }

    private static long gridKey(long pos, int dx, int dz) {
        return Pos.of((Pos.x(pos) >> 5) + dx, 0, (Pos.z(pos) >> 5) + dz);
    }

    /** Distance between the poles, against the shorter of the two wires. */
    private static boolean inReach(Pole a, Pole b) {
        int reach = Math.min(a.proto.reach(), b.proto.reach());
        long dx = 4L * (Pos.x(a.pos) - Pos.x(b.pos));
        long dy = 4L * (Pos.y(a.pos) - Pos.y(b.pos));
        long dz = 4L * (Pos.z(a.pos) - Pos.z(b.pos));
        return dx * dx + dy * dy + dz * dz <= (long) reach * reach;
    }
}
