package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

/** Offshore pump: endless water, no power needed. */
public final class Pump extends FluidNode {
    /** 1,200 units per second. */
    private static final long PER_TICK = 60 * UNIT;

    public Pump(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
    }

    @Override
    public void tick(Factory f) {
        if (!f.circuits.enabled(this)) {
            status = Status.DISABLED;
            return;
        }
        status = boxes[0].segment.fill(boxes[0].only(), PER_TICK) > 0 ? Status.WORKING : Status.OUTPUT_FULL;
    }
}
