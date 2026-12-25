package ferroworks.core.fluid;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.node.Node;

import java.util.ArrayList;
import java.util.List;

/** Builds the fluid segments of a factory. */
public final class Fluids {
    private Fluids() {}

    /** Gives every box its share of the segment back, so that segments can be rebuilt or saved. */
    public static void share(List<Segment> segments) {
        for (Segment s : segments) {
            long left = s.amount, room = s.capacity;
            for (Box b : s.boxes) {
                // Proportional, and exact in total, because the last box gets all that is left.
                b.amount = room == 0 ? 0 : mulDiv(left, b.capacity, room);
                b.fluid = b.amount == 0 ? 0 : s.fluid;
                left -= b.amount;
                room -= b.capacity;
            }
        }
    }

    private static long mulDiv(long a, long b, long c) {
        return a / c * b + a % c * b / c;
    }

    public static List<Segment> build(Factory f, List<Node> nodes) {
        List<Segment> segments = new ArrayList<>();
        int heat = f.catalog.fluids.id(Heat.NAME);
        for (Node n : nodes) for (Box b : n.boxes()) b.segment = null;
        for (Node n : nodes) {
            for (Box start : n.boxes()) {
                if (start.segment != null) continue;
                Segment s = new Segment();
                segments.add(s);
                join(s, start);
                if (start.only() == Box.CLOSED) continue;
                for (int i = 0; i < s.boxes.size(); i++) {
                    Box b = s.boxes.get(i);
                    for (Box.Port p : b.ports) {
                        Box other = facing(f, p);
                        if (other != null && other.segment == null && fits(s, other, heat)) join(s, other);
                    }
                }
            }
        }
        return segments;
    }

    private static boolean fits(Segment s, Box b, int heat) {
        // An empty pipe takes any fluid, but never heat.
        if ((s.only == heat) != (b.only() == heat)) return false;
        int a = s.fluid != 0 ? s.fluid : s.only, c = b.fluid != 0 ? b.fluid : b.only();
        return (a == 0 || c == 0 || a == c) && (a == 0 || b.allows(a)) && (c == 0 || s.allows(c));
    }

    private static void join(Segment s, Box b) {
        b.segment = s;
        s.boxes.add(b);
        s.capacity += b.capacity;
        s.amount += b.amount;
        if (b.amount > 0) s.fluid = b.fluid;
        if (b.only() != 0) s.only = b.only();
        if (b.choosy()) s.choosy = b;
    }

    /** The box whose port meets this port, or null. */
    private static Box facing(Factory f, Box.Port p) {
        for (int i = 1; i <= p.reach(); i++) {
            long cell = Pos.step(p.cell(), p.face(), i);
            Node n = f.at(cell);
            if (n == null) continue;
            for (Box b : n.boxes()) {
                if (b.only() == Box.CLOSED) continue;
                for (Box.Port q : b.ports) {
                    if (q.cell() == cell && q.face() == p.face().opposite() && q.reach() == p.reach()) return b;
                }
            }
            if (p.reach() == 1) return null;
        }
        return null;
    }
}
