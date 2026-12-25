package ferroworks.core.power;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Machine;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Makes electricity while the sun shines on it. */
public final class Solar extends Machine {
    /** Whether nothing stands between it and the sky. */
    private boolean open = true;
    /** Joules that it could make in the last tick. */
    public long output;

    public Solar(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        setPower(0, 0);
        demand = 0;
    }

    public boolean open() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    /** What it can make in this tick. */
    long shine(int sun) {
        output = open ? (long) proto.watts() / 20 * sun / 1000 : 0;
        status = output > 0 ? Status.WORKING : Status.NO_SUN;
        return output;
    }

    /** No pole reaches it. */
    void idle() {
        output = 0;
        status = Status.NO_POWER;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeBoolean(open);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        open = in.readBoolean();
    }
}
