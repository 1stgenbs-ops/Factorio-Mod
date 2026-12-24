package ferroworks.core.fluid;

import java.util.ArrayList;
import java.util.List;

/** Connected boxes. They share one fluid at one level, so there is no flow to simulate. */
public final class Segment {
    public final List<Box> boxes = new ArrayList<>();
    public int fluid;
    /** The only fluid the boxes allow, or 0. */
    int only;
    /** In thousandths of a unit. */
    public long amount, capacity;
    /** Promised to generators during the current tick. */
    long reserved;

    /** Adds up to {@code n} and returns how much fitted. */
    public long fill(int id, long n) {
        if (fluid != 0 && fluid != id || only != 0 && only != id) return 0;
        n = Math.min(n, capacity - amount);
        if (n <= 0) return 0;
        fluid = id;
        amount += n;
        return n;
    }

    /** Whether all of this would fit. */
    public boolean takes(int id, long n) {
        return (fluid == 0 || fluid == id) && (only == 0 || only == id) && capacity - amount >= n;
    }

    public long drain(long n) {
        n = Math.min(n, amount);
        amount -= n;
        if (amount == 0) fluid = 0;
        return n;
    }
}
