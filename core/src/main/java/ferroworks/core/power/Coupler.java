package ferroworks.core.power;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Machine;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Joins an electric network to the cables of other mods. It either takes power in or gives away what the steam engines
 * can make beyond the needs of the network.
 */
public final class Coupler extends Machine {
    /** True while it gives power away. */
    private boolean gives;
    /** Joules on their way, from the cables or to them. */
    private long stored;
    /** Joules that passed between it and the network in the last tick. */
    public long moved;

    public Coupler(long id, Proto proto, long pos, Dir dir, boolean gives) {
        super(id, proto, pos, dir);
        setPower(0, 0);
        demand = 0;
        this.gives = gives;
    }

    public boolean gives() {
        return gives;
    }

    /** Turns it round. What is on its way goes back the way it came. */
    public void turn(boolean gives) {
        this.gives = gives;
    }

    /** Most joules in one tick. */
    public long rate() {
        return proto.watts() / 20;
    }

    public long stored() {
        return stored;
    }

    public long room() {
        return Math.max(0, 2 * rate() - stored);
    }

    public void add(long joules) {
        stored += joules;
    }

    public void take(long joules) {
        stored -= joules;
    }

    /** What it brings the network in this tick. */
    long brings() {
        return gives ? 0 : Math.min(rate(), stored);
    }

    /** What it would like to have from the network in this tick. */
    long wants() {
        return gives ? Math.min(rate(), room()) : 0;
    }

    void move(long joules) {
        moved = joules;
        stored += gives ? joules : -joules;
        status = net == null ? Status.NO_POWER : joules > 0 ? Status.WORKING : Status.IDLE;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeBoolean(gives);
        out.writeLong(stored);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        gives = in.readBoolean();
        stored = in.readLong();
    }
}
