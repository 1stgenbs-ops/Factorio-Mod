package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.fluid.Box;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.IntPredicate;

/** One placed thing in the factory. The Minecraft block only shows it. */
public abstract class Node {
    public enum Status { IDLE, WORKING, NO_POWER, LOW_POWER, NO_FUEL, NO_RECIPE, NO_INPUT, OUTPUT_FULL, NO_RESOURCES, INCOMPLETE, NO_RESEARCH, NO_AMMO,
        /** A larger machine without an input or output block, which it needs now. */
        NO_INPUT_BLOCK, NO_OUTPUT_BLOCK,
        /** A reactor that has shut itself down, and a heat exchanger whose heat pipes cannot boil water yet. */
        OVERHEATED, TOO_COLD,
        /** Solar panels at night or under a roof. */
        NO_SUN }

    public final long id;
    public final Proto proto;
    public final long pos;
    public final Dir dir;
    public Status status = Status.IDLE;
    /** Health taken away by enemies. */
    public int damage;
    /** Inserters that sleep until this node changes. */
    private Inserter[] sleepers = new Inserter[0];

    protected Node(long id, Proto proto, long pos, Dir dir) {
        this.id = id;
        this.proto = proto;
        this.pos = pos;
        this.dir = dir;
    }

    /** Who handles items for this block: itself, or the larger machine that it is a part of. */
    public Node master() {
        return this;
    }

    /** True for a part of a larger machine that inserters and pipes cannot use, because it has input and output blocks for them. */
    public boolean shut() {
        return false;
    }

    /** The fluids inside, or nothing. */
    public Box[] boxes() {
        return Box.NONE;
    }

    /** What it gives off while it works, in thousandths per minute. */
    public int pollution() {
        return proto.pollution();
    }

    // ---- Items ----

    /** How many of this item the node takes right now. */
    public int accepts(int item) {
        return 0;
    }

    /** Adds items. The caller has checked {@link #accepts}. */
    public void insert(int item, int count) {
        throw new UnsupportedOperationException();
    }

    /** Item that can be taken out and passes the test, or 0. */
    public int offers(IntPredicate wanted) {
        return 0;
    }

    /** Takes up to {@code max} items out and returns how many. */
    public int extract(int item, int max) {
        return 0;
    }

    /** Ticks between two looks at something that never calls {@link #changed}. */
    static final int LOOK = 8;

    /** True for something outside of the factory, which never says when it has changed. */
    public boolean silent() {
        return false;
    }

    public void sleep(Inserter i) {
        for (Inserter s : sleepers) if (s == i) return;
        sleepers = Arrays.copyOf(sleepers, sleepers.length + 1);
        sleepers[sleepers.length - 1] = i;
    }

    /** Wakes inserters. Call after every change to what the node holds or accepts. */
    public final void changed() {
        if (sleepers.length == 0) return;
        for (Inserter s : sleepers) s.asleep = false;
        sleepers = new Inserter[0];
    }

    // ---- Life ----

    /** Called when the neighbourhood of the node has changed, so that it can look up what it touches. */
    public void link(Factory f) {}

    public void tick(Factory f) {}

    /** Everything a player gets back when the node is removed, besides the block itself. */
    public void drops(Factory f, ItemSink sink) {}

    public interface ItemSink {
        void accept(int item, int count);
    }

    public void save(Factory f, DataOutput out) throws IOException {}

    public void load(Factory f, DataInput in, int version) throws IOException {}

    protected static void saveItem(Factory f, DataOutput out, int item) throws IOException {
        out.writeUTF(f.catalog.items.name(item));
    }

    protected static int loadItem(Factory f, DataInput in) throws IOException {
        return f.catalog.items.id(in.readUTF());
    }
}
