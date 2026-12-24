package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.function.IntPredicate;

/**
 * The input or output block of a larger machine, in the place of one of its frames. It moves nothing by itself.
 * Inserters, and pipes of other mods, put things into the machine through its input blocks and take them out through
 * its output blocks. All other blocks of the machine are shut.
 */
public final class Port extends Node implements Filtered {
    /** The control block of the machine that this is a part of, or null. */
    private Crafter control;
    private int filter;

    public Port(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        status = Status.INCOMPLETE;
    }

    /** True for an output block, false for an input block. */
    public boolean gives() {
        return proto.supply() > 0;
    }

    public Crafter control() {
        return control;
    }

    void join(Crafter now) {
        wake();
        control = now;
        status = now == null ? Status.INCOMPLETE : Status.IDLE;
    }

    /** Wakes inserters at this block. They wait for the control block, which knows when something has changed. */
    private void wake() {
        changed();
        if (control != null) control.changed();
    }

    @Override
    public void sleep(Inserter i) {
        if (control == null) super.sleep(i);
        else control.sleep(i);
    }

    @Override
    public int filter() {
        return filter;
    }

    @Override
    public void setFilter(int item) {
        filter = item;
        wake();
    }

    public boolean passes(int item) {
        return filter == 0 || filter == item;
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

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        saveItem(f, out, filter);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        filter = loadItem(f, in);
    }
}
