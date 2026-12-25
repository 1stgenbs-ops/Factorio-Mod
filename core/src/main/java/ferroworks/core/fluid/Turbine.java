package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Port;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** The control block of a steam turbine. Steam comes in through the input blocks in its walls. */
public final class Turbine extends Machine implements Big, Generator {
    private final Factory f;
    private final Body body;
    private Box[] ways = Box.NONE;
    /** Steam that is set aside in the segment of each way. */
    private long[] held = {};
    private long reserved;
    /** Joules made in the last tick. */
    public long output;

    public Turbine(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        setPower(0, 0);
        demand = 0;
        status = Status.INCOMPLETE;
        body = new Body(this);
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public boolean shut() {
        return true;
    }

    /** Most joules in one tick. */
    public long most() {
        return (long) proto.watts() / 20 * body.units();
    }

    @Override
    public void reshaped() {
        int steam = f.catalog.fluids.id("steam");
        for (Port p : body.ports()) p.open(p.gives() ? Box.CLOSED : steam);
        ways = Ways.of(body.ports(), false, steam);
        held = new long[ways.length];
        reserved = output = 0;
        if (!body.complete()) status = Status.INCOMPLETE;
    }

    @Override
    public long reserve() {
        long wanted = most() / Boiler.JOULES_PER_MILLI, left = wanted;
        for (int i = 0; i < ways.length; i++) {
            Segment s = ways[i].segment;
            held[i] = Math.min(left, s.amount - s.reserved);
            s.reserved += held[i];
            left -= held[i];
        }
        return reserved = (wanted - left) * Boiler.JOULES_PER_MILLI;
    }

    @Override
    public long reserved() {
        return reserved;
    }

    @Override
    public void produce(long joules) {
        output = joules;
        long steam = (joules + Boiler.JOULES_PER_MILLI - 1) / Boiler.JOULES_PER_MILLI;
        for (int i = 0; i < ways.length; i++) {
            Segment s = ways[i].segment;
            s.reserved -= held[i];
            steam -= s.drain(Math.min(steam, held[i]));
        }
        status = !body.complete() ? Status.INCOMPLETE : ways.length == 0 ? Status.NO_INPUT_BLOCK
                : joules > 0 ? Status.WORKING : reserved == 0 ? Status.NO_INPUT : Status.IDLE;
    }

    /** Says what is wrong with a turbine that no pole reaches. */
    public void idle() {
        output = 0;
        status = !body.complete() ? Status.INCOMPLETE : Status.NO_POWER;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        body.load(in);
    }
}
