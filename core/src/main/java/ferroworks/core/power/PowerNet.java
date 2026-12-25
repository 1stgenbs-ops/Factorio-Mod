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
    public final List<Solar> solars = new ArrayList<>();
    public final List<Battery> batteries = new ArrayList<>();
    /** Share of the demand that was met, 0 to {@link Machine#FULL}. */
    public int satisfaction;
    /** Joules in the last tick. What couplers give away and batteries store is not part of the demand. */
    public long demand, supply, capacity;
    /** Joules that solar panels could make in the last tick, and that batteries took in, or gave if it is negative. */
    public long sunlight, charging;

    /**
     * Uses sunlight first, then what the cables of other mods bring, then steam, and batteries last. Couplers and then
     * batteries get what is left.
     *
     * @param sun how bright it is, in thousandths
     */
    public void solve(int sun) {
        demand = sunlight = 0;
        long own = 0, brought = 0, wanted = 0, steam = 0, stored = 0, room = 0;
        for (int i = 0, n = consumers.size(); i < n; i++) {
            Machine m = consumers.get(i);
            demand += m.demand;
            own += m.intake();
        }
        for (Coupler c : couplers) {
            brought += c.brings();
            wanted += c.wants();
        }
        for (Solar s : solars) sunlight += s.shine(sun);
        for (Generator e : engines) steam += e.reserve();
        for (Battery b : batteries) {
            stored += b.gives();
            room += b.takes();
        }
        capacity = sunlight + own + brought + steam;

        long left = demand;
        long fromSun = Math.min(left, sunlight);
        left -= fromSun;
        long fromOwn = Math.min(left, own);
        left -= fromOwn;
        long fromCables = Math.min(left, brought);
        left -= fromCables;
        long fromSteam = Math.min(left, steam);
        left -= fromSteam;
        long fromBatteries = Math.min(left, stored);
        supply = demand - left + fromBatteries;
        satisfaction = demand == 0 ? (capacity + stored > 0 ? Machine.FULL : 0) : (int) (supply * Machine.FULL / demand);

        // What is given away and stored comes from the sun first, too. Cables only fill batteries.
        long given = Math.min(wanted, sunlight - fromSun + steam - fromSteam);
        long spare = Math.min(given, sunlight - fromSun);
        fromSteam += given - spare;
        long over = sunlight - fromSun - spare, charge = fromBatteries > 0 ? 0 : Math.min(room, over + brought - fromCables + steam - fromSteam);
        long rest = charge - Math.min(charge, over), more = Math.min(rest, brought - fromCables);
        fromCables += more;
        fromSteam += rest - more;

        for (int i = 0, n = consumers.size(); i < n && fromOwn > 0; i++) fromOwn -= consumers.get(i).useIntake(fromOwn);
        for (Coupler c : couplers) {
            long part = c.gives() ? Math.min(c.wants(), given) : Math.min(c.brings(), fromCables);
            c.move(part);
            if (c.gives()) given -= part;
            else fromCables -= part;
        }
        left = fromSteam;
        for (int i = 0; i < engines.size(); i++) {
            Generator e = engines.get(i);
            // Same share for every engine; the last one also takes what rounding left over.
            long share = steam == 0 ? 0 : i == engines.size() - 1 ? left : fromSteam * e.reserved() / steam;
            share = Math.min(share, e.reserved());
            e.produce(share);
            left -= share;
        }
        charging = charge - fromBatteries;
        left = Math.abs(charging);
        for (int i = 0; i < batteries.size(); i++) {
            Battery b = batteries.get(i);
            long most = charging < 0 ? b.gives() : b.takes(), all = charging < 0 ? stored : room;
            // Rounded up, so that nothing is left at the end.
            long part = all == 0 ? 0 : Math.min(Math.min(left, most), (long) Math.ceil((double) Math.abs(charging) * most / all));
            b.move(charging < 0 ? -part : part);
            left -= part;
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
                        if (n instanceof Machine m && (m.needsElectricity() || m instanceof Coupler || m instanceof Generator || m instanceof Solar || m instanceof Battery) && m.net == null) m.net = p.net;
                    }
                }
            }
        }
        for (Node n : nodes) {
            if (n instanceof Generator g) {
                if (((Machine) n).net != null) ((Machine) n).net.engines.add(g);
                else if (n instanceof Turbine t) t.idle();
            } else if (n instanceof Coupler c && c.net != null) c.net.couplers.add(c);
            else if (n instanceof Solar s) {
                if (s.net != null) s.net.solars.add(s);
                else s.idle();
            } else if (n instanceof Battery b) {
                if (b.net != null) b.net.batteries.add(b);
                else b.idle();
            }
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
