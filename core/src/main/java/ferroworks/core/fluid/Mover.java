package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

/** A pump that takes fluid from the pipe behind it and presses it into the one in front, also when that one is fuller. */
public final class Mover extends FluidNode {
    public Mover(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
    }

    @Override
    public void tick(Factory f) {
        if (!f.circuits.enabled(this)) {
            status = Status.DISABLED;
            return;
        }
        Segment from = boxes[0].segment, to = boxes[1].segment;
        // Both ends may meet in one network of pipes.
        long n = from == to || from.amount == 0 ? 0 : Math.min(from.amount, to.room(from.fluid));
        if (n <= 0) {
            rest(from.amount == 0 ? Status.NO_INPUT : Status.OUTPUT_FULL);
            return;
        }
        n = Math.min(n, (long) work(f) * proto.speed() * UNIT / 20 / FULL);
        if (n <= 0) return;
        int fluid = from.fluid;
        to.fill(fluid, from.drain(n));
    }
}
