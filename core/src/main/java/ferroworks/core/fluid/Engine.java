package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

/** Steam engine: makes as much electricity as its network asks for. */
public final class Engine extends FluidNode {
    private long reserved;
    /** Joules made in the last tick. */
    public long output;

    public Engine(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        demand = 0;
    }

    /** Sets steam aside for this tick and returns the energy it could give. */
    public long reserve() {
        Segment s = boxes[0].segment;
        long steam = Math.min(proto.watts() / 20 / Boiler.JOULES_PER_MILLI, s.amount - s.reserved);
        s.reserved += steam;
        return reserved = steam * Boiler.JOULES_PER_MILLI;
    }

    public long reserved() {
        return reserved;
    }

    public void produce(long joules) {
        output = joules;
        Segment s = boxes[0].segment;
        s.reserved -= reserved / Boiler.JOULES_PER_MILLI;
        s.drain((joules + Boiler.JOULES_PER_MILLI - 1) / Boiler.JOULES_PER_MILLI);
        status = joules > 0 ? Status.WORKING : reserved == 0 ? Status.NO_INPUT : Status.IDLE;
    }
}
