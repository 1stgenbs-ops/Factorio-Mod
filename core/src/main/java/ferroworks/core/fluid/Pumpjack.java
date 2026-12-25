package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.Stack;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Port;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Pumps crude oil out of the seep below it, or below the middle of a big one. A giant one has its well at the front. A seep gets weaker with use but never runs
 * dry.
 */
public final class Pumpjack extends FluidNode implements Big {
    /** What a seep loses in one cycle, as parts of a percent of its yield. */
    public static final int PER_PERCENT = 300;
    /** Seeps stop getting weaker at 20 percent. */
    public static final int FLOOR = 20 * PER_PERCENT;
    /** Pumps ten units in each cycle at a yield of 100 percent. */
    private static final long MILLI_PER_PERCENT = 100;
    /** How far below the machine a seep is found. */
    private static final int DEPTH = 3;
    private static final long NEEDED = 1000L * 1000 * FULL;

    private final Factory f;
    /** Only for big ones. */
    private final Body body;
    /** Where the oil goes out. */
    private Box[] out;
    private long progress;

    public Pumpjack(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        this.f = f;
        body = proto.shape() == null ? null : new Body(this);
        out = boxes;
        tune();
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public void reshaped() {
        for (Port p : body.ports()) p.open(p.gives() ? f.catalog.fluids.id("crude_oil") : Box.CLOSED);
        out = Ways.of(body.ports(), true, f.catalog.fluids.id("crude_oil"));
        tune();
        changed();
    }

    @Override
    public boolean shut() {
        return body != null;
    }

    @Override
    protected int cardMachines() {
        return body == null ? 1 : body.units();
    }

    /** The block above the place where the seep has to be. */
    private long middle() {
        return body == null || body.shape == Shape.GIANT ? pos : Pos.step(pos, dir, -(body.size().depth() / 2));
    }

    /** Yield of the seep below in {@link #PER_PERCENT}, or 0 without one. */
    public int yield(Factory f) {
        long seep = seep(f);
        return seep == Long.MIN_VALUE ? 0 : f.deposits.amount(seep);
    }

    @Override
    public long rate(Factory f) {
        return 60L * this.yield(f) * MILLI_PER_PERCENT / PER_PERCENT * proto.speed() / 1000 * cardMachines() * cardSpeed() / 1000 * (1000 + allExtra(f)) / 1000;
    }

    /** Extra oil from cards and research, in thousandths. */
    private int allExtra(Factory f) {
        return cardExtra() + 10 * f.research.miningBonus();
    }

    private long seep(Factory f) {
        for (int y = 1; y <= DEPTH; y++) {
            long cell = Pos.add(middle(), 0, -y, 0);
            Stack s = f.deposits.at(cell);
            if (s != null && s.item() == f.catalog.oil) return cell;
        }
        return Long.MIN_VALUE;
    }

    @Override
    public void tick(Factory f) {
        if (body != null && !body.complete()) {
            rest(Status.INCOMPLETE);
            return;
        }
        long seep = seep(f);
        if (seep == Long.MIN_VALUE) {
            rest(Status.NO_RESOURCES);
            return;
        }
        if (out.length == 0) {
            rest(Status.NO_OUTPUT_BLOCK);
            return;
        }
        int oil = out[0].only();
        long amount = f.deposits.amount(seep) * MILLI_PER_PERCENT / PER_PERCENT;
        if (!Ways.take(out, oil, amount)) {
            rest(Status.OUTPUT_FULL);
            return;
        }
        progress += (long) work(f) * proto.speed() * cardMachines() * cardSpeed() / 20;
        if (progress < NEEDED) return;
        progress -= NEEDED;
        f.deposits.tap(seep, FLOOR);
        Ways.fill(out, oil, amount * (1000 + allExtra(f)) / 1000);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeLong(progress);
        if (body != null) body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        progress = in.readLong();
        if (body != null) body.load(in, version);
    }
}
