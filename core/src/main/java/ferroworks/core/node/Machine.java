package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.power.PowerNet;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Something that uses electricity or fuel to work. */
public abstract class Machine extends Node {
    /** Full power, as a fixed-point fraction. */
    public static final int FULL = 1 << 16;

    /** Null for electric machines. */
    public final Burner burner;
    /** Electric network, or null. */
    public PowerNet net;
    /** Joules wanted from the network in the next tick. */
    public long demand;
    private long perTick, drainPerTick;
    /** Ticks of full work that a cable of another mod can bring in advance. */
    private static final int INTAKE = 10;
    /** Joules from such a cable that are not used yet. */
    private long intake;

    protected Machine(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        burner = proto.burner() ? new Burner() : null;
        setPower(proto.watts(), proto.drain());
        demand = drainPerTick;
    }

    protected final void setPower(long watts, long drain) {
        perTick = watts / 20;
        drainPerTick = drain / 20;
    }

    public final boolean needsElectricity() {
        return burner == null && perTick > 0;
    }

    public final long intake() {
        return intake;
    }

    /** Most joules that can wait. */
    public final long intakeLimit() {
        return needsElectricity() ? INTAKE * (perTick + drainPerTick) : 0;
    }

    /** Only for {@link Factory#feed}. */
    public final void addIntake(long joules) {
        intake += joules;
    }

    /** Uses up to this much of what the cable has brought and returns how much there was. */
    public final long useIntake(long joules) {
        long n = Math.min(intake, joules);
        intake -= n;
        return n;
    }

    /** Uses one tick of energy and returns how much of full speed it buys, from 0 to {@link #FULL}. */
    protected final int work(Factory f) {
        if (burner != null) {
            long got = burner.use(f, this, perTick);
            status = got == 0 ? Status.NO_FUEL : Status.WORKING;
            return (int) (got * FULL / perTick);
        }
        // The network was solved with last tick's demand; the first tick of work therefore starts one tick late.
        boolean asked = demand > drainPerTick;
        demand = drainPerTick + perTick;
        int s = net == null ? 0 : net.satisfaction;
        status = s == 0 ? Status.NO_POWER : s < FULL ? Status.LOW_POWER : Status.WORKING;
        return asked ? s : 0;
    }

    /** Does nothing for one tick. */
    protected final void rest(Status why) {
        demand = drainPerTick;
        status = why;
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        if (burner != null && burner.count > 0) sink.accept(burner.item, burner.count);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        out.writeLong(demand);
        if (burner != null) burner.save(f, out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        demand = in.readLong();
        if (burner != null) burner.load(f, in);
    }
}
