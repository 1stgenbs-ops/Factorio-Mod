package ferroworks.core.fluid;

import java.util.ArrayList;
import java.util.List;

/** Connected boxes. They share one fluid at one level, so there is no flow to simulate. */
public final class Segment {
    public final List<Box> boxes = new ArrayList<>();
    public int fluid;
    /** The only fluid the boxes allow, or 0. */
    int only;
    /** A box that takes one of two fluids, or null. */
    Box choosy;
    /** In thousandths of a unit. */
    public long amount, capacity;
    /** Promised to generators during the current tick. */
    long reserved;

    /** How much of this fluid fits in. */
    public long room(int id) {
        return (fluid == 0 || fluid == id) && allows(id) ? capacity - amount : 0;
    }

    boolean allows(int id) {
        return (only == 0 || only == id) && (choosy == null || choosy.allows(id));
    }

    /** Adds up to {@code n} and returns how much fitted. */
    public long fill(int id, long n) {
        n = Math.min(n, room(id));
        if (n <= 0) return 0;
        fluid = id;
        amount += n;
        return n;
    }

    /** Whether all of this would fit. */
    public boolean takes(int id, long n) {
        return room(id) >= n;
    }

    public long drain(long n) {
        n = Math.min(n, amount);
        amount -= n;
        if (amount == 0) fluid = 0;
        return n;
    }
}
