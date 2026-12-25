package ferroworks.core.fluid;

import ferroworks.core.node.Port;

import java.util.ArrayList;
import java.util.List;

/** The boxes through which a machine takes or gives one fluid. Some of them may belong to the same segment. */
public final class Ways {
    private Ways() {}

    /** The boxes of all ports that let this fluid through in one direction. */
    public static Box[] of(List<Port> ports, boolean gives, int fluid) {
        List<Box> found = new ArrayList<>();
        for (Port p : ports) if (p.gives() == gives && p.box().only() == fluid) found.add(p.box());
        return found.toArray(Box.NONE);
    }

    private static boolean seen(Box[] ways, int i) {
        for (int k = 0; k < i; k++) if (ways[k].segment == ways[i].segment) return true;
        return false;
    }

    /** How much there is, in thousandths of a unit. */
    public static long amount(Box[] ways) {
        long n = 0;
        for (int i = 0; i < ways.length; i++) if (!seen(ways, i)) n += ways[i].segment.amount;
        return n;
    }

    /** How much of this fluid fits in. */
    public static long room(Box[] ways, int fluid) {
        long n = 0;
        for (int i = 0; i < ways.length; i++) if (!seen(ways, i)) n += ways[i].segment.room(fluid);
        return n;
    }

    /** Kilojoules of heat that can be taken out before the pipes are too cold to boil water. */
    static long heat(Box[] ways) {
        long n = 0;
        for (int i = 0; i < ways.length; i++) if (!seen(ways, i)) n += Heat.above(ways[i].segment);
        return n;
    }

    /** Takes out some of that heat. */
    static void cool(Box[] ways, long n) {
        for (Box b : ways) n -= b.segment.drain(Math.min(n, Heat.above(b.segment)));
    }

    /** True when there is at least this much, in thousandths of a unit. */
    public static boolean hold(Box[] ways, long n) {
        return amount(ways) >= n;
    }

    public static void drain(Box[] ways, long n) {
        for (Box b : ways) n -= b.segment.drain(n);
    }

    /** True when all of this fits in. */
    public static boolean take(Box[] ways, int fluid, long n) {
        return room(ways, fluid) >= n;
    }

    public static void fill(Box[] ways, int fluid, long n) {
        for (Box b : ways) n -= b.segment.fill(fluid, n);
    }
}
