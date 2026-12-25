package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Stack;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Pumps crude oil out of the seep below it. A seep gets weaker with use but never runs dry. */
public final class Pumpjack extends FluidNode {
    /** What a seep loses in one cycle, as parts of a percent of its yield. */
    public static final int PER_PERCENT = 300;
    /** Seeps stop getting weaker at 20 percent. */
    public static final int FLOOR = 20 * PER_PERCENT;
    /** Pumps ten units in each cycle at a yield of 100 percent. */
    private static final long MILLI_PER_PERCENT = 100;
    /** How far below the machine a seep is found. */
    private static final int DEPTH = 3;
    private static final long NEEDED = 1000L * 1000 * FULL;

    private long progress;

    public Pumpjack(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
    }

    /** Yield of the seep below in {@link #PER_PERCENT}, or 0 without one. */
    public int yield(Factory f) {
        long seep = seep(f);
        return seep == Long.MIN_VALUE ? 0 : f.deposits.amount(seep);
    }

    @Override
    public long rate(Factory f) {
        return 60L * this.yield(f) * MILLI_PER_PERCENT / PER_PERCENT * proto.speed() / 1000 * cardSpeed() / 1000 * (1000 + allExtra(f)) / 1000;
    }

    /** Extra oil from cards and research, in thousandths. */
    private int allExtra(Factory f) {
        return cardExtra() + 10 * f.research.miningBonus();
    }

    private long seep(Factory f) {
        for (int y = 1; y <= DEPTH; y++) {
            long cell = Pos.add(pos, 0, -y, 0);
            Stack s = f.deposits.at(cell);
            if (s != null && s.item() == f.catalog.oil) return cell;
        }
        return Long.MIN_VALUE;
    }

    @Override
    public void tick(Factory f) {
        long seep = seep(f);
        if (seep == Long.MIN_VALUE) {
            rest(Status.NO_RESOURCES);
            return;
        }
        Segment out = boxes[0].segment;
        long amount = f.deposits.amount(seep) * MILLI_PER_PERCENT / PER_PERCENT;
        if (!out.takes(boxes[0].only(), amount)) {
            rest(Status.OUTPUT_FULL);
            return;
        }
        progress += (long) work(f) * proto.speed() * cardSpeed() / 20;
        if (progress < NEEDED) return;
        progress -= NEEDED;
        f.deposits.tap(seep, FLOOR);
        out.fill(boxes[0].only(), amount * (1000 + allExtra(f)) / 1000);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeLong(progress);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        progress = in.readLong();
    }
}
