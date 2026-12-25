package ferroworks.core.power;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Machine;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Stores electricity that nothing needs and gives it back when there is too little. A single block, or the control
 * block of a battery bank, which holds as much as all cells in it.
 */
public final class Battery extends Machine implements Big {
    /** Only for a bank. */
    private final Body body;
    /** In joules. It stays when a wall of a bank breaks. */
    private long charge;
    /** Joules that went in during the last tick, or out if it is negative. */
    public long moved;

    public Battery(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        setPower(0, 0);
        demand = 0;
        body = proto.shape() == null ? null : new Body(this);
        if (body != null) status = Status.INCOMPLETE;
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public boolean shut() {
        return body != null;
    }

    private int cells() {
        return body == null ? 1 : body.units();
    }

    public long charge() {
        return charge;
    }

    /** In joules. 0 for a bank that is not complete. */
    public long capacity() {
        return cells() * (long) proto.supply() * 1000;
    }

    /** Most joules that go in or out in one tick. */
    public long rate() {
        return cells() * (long) proto.watts() / 20;
    }

    /** What it can give in this tick. */
    public long gives() {
        return Math.min(rate(), charge);
    }

    /** What it can take in this tick. */
    public long takes() {
        return Math.max(0, Math.min(rate(), capacity() - charge));
    }

    /** For cables of other mods. */
    public void add(long joules) {
        charge += joules;
    }

    void move(long joules) {
        charge += joules;
        moved = joules;
        status = body != null && !body.complete() ? Status.INCOMPLETE : joules != 0 ? Status.WORKING : Status.IDLE;
    }

    /** No pole reaches it. */
    void idle() {
        moved = 0;
        status = body != null && !body.complete() ? Status.INCOMPLETE : Status.NO_POWER;
    }

    @Override
    public void reshaped() {
        // A smaller bank cannot keep all of it.
        if (body.complete()) charge = Math.min(charge, capacity());
        else status = Status.INCOMPLETE;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeLong(charge);
        if (body != null) body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        charge = in.readLong();
        if (body != null) body.load(in, version);
    }
}
