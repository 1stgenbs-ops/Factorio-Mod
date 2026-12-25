package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * The control block of a storage tank of any size. It keeps the fluid itself, so that a hole in the wall loses nothing.
 * Input blocks let fluid in until the tank is as full as the pipe, output blocks fill their pipe up.
 */
public final class Vat extends Node implements Big {
    private final Factory f;
    private final Body body;
    private int fluid;
    private long amount;

    public Vat(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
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

    /** What is inside, or 0. */
    public int fluid() {
        return fluid;
    }

    /** In thousandths of a unit. */
    public long amount() {
        return amount;
    }

    public long capacity() {
        return body.units() * (long) proto.supply() * FluidNode.UNIT;
    }

    /** Lets everything inside go. */
    public void empty() {
        fluid = 0;
        amount = 0;
    }

    @Override
    public void reshaped() {
        for (Port p : body.ports()) p.open(0);
        // A smaller tank cannot keep all of it.
        if (body.complete()) amount = Math.min(amount, capacity());
    }

    @Override
    public void tick(Factory f) {
        if (!body.complete()) {
            status = Status.INCOMPLETE;
            return;
        }
        long room = capacity(), moved = 0;
        for (Port p : body.ports()) {
            Segment s = p.box().segment;
            if (p.gives()) {
                long n = amount == 0 ? 0 : s.fill(fluid, amount);
                amount -= n;
                moved += n;
            } else if (s.amount > 0 && (amount == 0 || s.fluid == fluid)) {
                // As much as makes both equally full, and no less than a little, so that it ends.
                double level = (double) (s.amount + amount) / (s.capacity + room);
                long n = Math.min(room - amount, Math.min(s.amount, (long) Math.ceil(s.amount - level * s.capacity)));
                if (n <= 0) continue;
                fluid = s.fluid;
                amount += s.drain(n);
                moved += n;
            }
        }
        if (amount == 0) fluid = 0;
        status = moved > 0 ? Status.WORKING : body.ports().isEmpty() ? Status.NO_INPUT_BLOCK : Status.IDLE;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        out.writeUTF(f.catalog.fluids.name(fluid));
        out.writeLong(amount);
        body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        fluid = f.catalog.fluids.id(in.readUTF());
        amount = in.readLong();
        body.load(in, version);
    }
}
