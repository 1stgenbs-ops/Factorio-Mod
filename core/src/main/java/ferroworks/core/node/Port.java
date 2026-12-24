package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.belt.Belt;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.function.IntPredicate;

/**
 * The input or output block of a larger machine, in the place of one of its frames. By itself it takes what the
 * machine needs from belts and storage beside it, or puts there what the machine has made.
 */
public final class Port extends Node implements Filtered {
    /** What one item uses up of {@link #budget}. */
    private static final int ITEM = 1000;

    private final Factory f;
    /** The control block of the machine that this is a part of, or null. */
    private Crafter control;
    private int filter;
    /** How much may still be moved, in thousandths of an item. */
    private int budget;
    /** The side that is next, so that all of them get their share, and the lane of a belt that is next. */
    private int turn, lane;
    /** Set after finding nothing to do. The port then looks around less often. */
    private boolean idle;

    private final Belt[] belts = new Belt[Dir.ALL.length];
    private final Node[] others = new Node[Dir.ALL.length];
    private boolean atBelt;

    public Port(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
    }

    /** True for an output block, false for an input block. */
    public boolean gives() {
        return proto.supply() > 0;
    }

    public Crafter control() {
        return control;
    }

    void join(Crafter control) {
        this.control = control;
        changed();
    }

    @Override
    public int filter() {
        return filter;
    }

    @Override
    public void setFilter(int item) {
        filter = item;
    }

    public boolean passes(int item) {
        return filter == 0 || filter == item;
    }

    @Override
    public void link(Factory f) {
        atBelt = false;
        for (Dir d : Dir.ALL) {
            long to = Pos.step(pos, d);
            Belt b = f.belts.at(to);
            // Nothing is taken from a belt that starts here, or put on one that ends here.
            belts[d.ordinal()] = b != null && b.dir != (gives() ? d.opposite() : d) ? b : null;
            Node n = b == null ? f.partner(to, d.opposite()) : null;
            others[d.ordinal()] = n instanceof Inserter || n instanceof Port ? null : n;
            atBelt |= belts[d.ordinal()] != null;
        }
    }

    // ---- For inserters and pipes ----

    /** What the machine takes and makes changes without a word to its ports. */
    @Override
    public boolean silent() {
        return true;
    }

    @Override
    public int accepts(int item) {
        return control == null || gives() || !passes(item) ? 0 : control.accepts(item);
    }

    @Override
    public void insert(int item, int count) {
        control.insert(item, count);
    }

    @Override
    public int offers(IntPredicate wanted) {
        return control == null || !gives() ? 0 : control.offers(item -> passes(item) && wanted.test(item));
    }

    @Override
    public int extract(int item, int max) {
        return control == null || !gives() || !passes(item) ? 0 : control.extract(item, max);
    }

    // ---- By itself ----

    @Override
    public void tick(Factory f) {
        if (control == null) {
            status = Status.INCOMPLETE;
            return;
        }
        budget = Math.min(budget + proto.speed(), proto.speed() + ITEM);
        // Items on a belt would pass by in the meantime.
        if (budget < ITEM || idle && !atBelt && (f.time() + id) % LOOK != 0) return;
        idle = true;
        while (budget >= ITEM && move()) {
            budget -= ITEM;
            idle = false;
        }
        if (!idle) status = Status.WORKING;
        else status = gives() && control.offers(this::passes) != 0 ? Status.OUTPUT_FULL : Status.NO_INPUT;
    }

    private boolean move() {
        for (int i = 0; i < Dir.ALL.length; i++) {
            int side = (turn + i) % Dir.ALL.length;
            if (!(gives() ? give(side) : take(side))) continue;
            turn = (side + 1) % Dir.ALL.length;
            return true;
        }
        return false;
    }

    private boolean take(int side) {
        Node from = others[side];
        int item = 0;
        if (belts[side] != null) {
            item = f.belts.take(belts[side], n -> accepts(n) > 0);
        } else if (from != null && from != control) {
            item = from.offers(n -> accepts(n) > 0);
            if (item != 0 && from.extract(item, 1) == 0) return false;
        }
        if (item == 0) return false;
        control.insert(item, 1);
        return true;
    }

    private boolean give(int side) {
        Node to = others[side];
        if (belts[side] != null) {
            int item = control.offers(this::passes);
            if (item == 0) return false;
            if (!f.belts.put(belts[side], lane, item)) {
                if (!f.belts.put(belts[side], 1 - lane, item)) return false;
            } else {
                lane = 1 - lane;
            }
            control.extract(item, 1);
            return true;
        }
        if (to == null || to == control) return false;
        int item = control.offers(n -> passes(n) && to.accepts(n) > 0);
        if (item == 0) return false;
        control.extract(item, 1);
        to.insert(item, 1);
        return true;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        saveItem(f, out, filter);
        out.writeInt(budget);
        out.writeByte(turn);
        out.writeByte(lane);
        out.writeBoolean(idle);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        filter = loadItem(f, in);
        budget = in.readInt();
        turn = in.readByte();
        lane = in.readByte();
        idle = in.readBoolean();
    }
}
