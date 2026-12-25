package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Port;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * The control block of a steam turbine. Steam comes in through the input blocks in its walls. Superheated steam carries
 * more than three times the energy. Output blocks let the used steam out; without them, or when their pipe is full, it
 * blows off. The control block of a big steam engine works the same way, but takes only ordinary steam and uses it up.
 */
public final class Turbine extends Machine implements Big, Generator {
    private final Factory f;
    private final Body body;
    private Box[] ways = Box.NONE, exhaust = Box.NONE;
    private final int steam, hot, spent;
    /** Steam that is set aside in the segment of each way. */
    private long[] held = {};
    private long reserved;
    /** Joules made in the last tick. */
    public long output;
    /** Whether the steam that came last was superheated. */
    private boolean superheated;

    public Turbine(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        setPower(0, 0);
        demand = 0;
        status = Status.INCOMPLETE;
        body = new Body(this);
        steam = f.catalog.fluids.id("steam");
        hot = f.catalog.fluids.id("hot_steam");
        spent = f.catalog.fluids.id("used_steam");
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public boolean shut() {
        return true;
    }

    /** True for a big steam engine. */
    public boolean isEngine() {
        return body.shape == Shape.ENGINE;
    }

    /** Most joules in one tick, with the steam that it gets. */
    public long most() {
        return flow() * joules(superheated ? hot : steam);
    }

    /** The kind of steam that it gets. */
    public int steam() {
        return superheated ? hot : steam;
    }

    /** Most steam in one tick, in thousandths of a unit. It is the same for both kinds. */
    private long flow() {
        return proto.watts() / 20 / Boiler.JOULES_PER_MILLI * body.units();
    }

    /** Joules in a thousandth of a unit, or 0 for what is no steam. */
    private long joules(int fluid) {
        return fluid == 0 ? 0 : fluid == steam ? Boiler.JOULES_PER_MILLI : fluid == hot ? Heat.JOULES_PER_MILLI : 0;
    }

    @Override
    public void reshaped() {
        for (Port p : body.ports()) {
            if (p.gives()) p.open(isEngine() ? Box.CLOSED : spent);
            else if (isEngine()) p.open(steam);
            else p.either(steam, hot);
        }
        ways = Ways.of(body.ports(), false, isEngine() ? steam : 0);
        exhaust = Ways.of(body.ports(), true, spent);
        held = new long[ways.length];
        reserved = output = 0;
        if (!body.complete()) status = Status.INCOMPLETE;
    }

    @Override
    public long reserve() {
        long left = flow();
        reserved = 0;
        for (int i = 0; i < ways.length; i++) {
            Segment s = ways[i].segment;
            held[i] = joules(s.fluid) == 0 ? 0 : Math.min(left, s.amount - s.reserved);
            s.reserved += held[i];
            left -= held[i];
            reserved += held[i] * joules(s.fluid);
            if (held[i] > 0) superheated = s.fluid == hot;
        }
        return reserved;
    }

    @Override
    public long reserved() {
        return reserved;
    }

    @Override
    public void produce(long joules) {
        output = joules;
        long left = joules, used = 0;
        for (int i = 0; i < ways.length; i++) {
            Segment s = ways[i].segment;
            s.reserved -= held[i];
            long each = joules(s.fluid);
            if (each == 0 || left <= 0) continue;
            long n = s.drain(Math.min((left + each - 1) / each, held[i]));
            left -= n * each;
            used += n;
        }
        Ways.fill(exhaust, spent, used);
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
        body.load(in, version);
    }
}
