package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.IntPredicate;

/** One placed thing in the factory. The Minecraft block only shows it. */
public abstract class Node {
    public enum Status { IDLE, WORKING, NO_POWER, LOW_POWER, NO_FUEL, NO_RECIPE, NO_INPUT, OUTPUT_FULL, NO_RESOURCES }

    public final long id;
    public final Proto proto;
    /** The corner with the lowest x, y and z. */
    public final long pos;
    public final Dir dir;
    public Status status = Status.IDLE;
    /** Inserters that sleep until this node changes. */
    private Inserter[] sleepers = new Inserter[0];

    protected Node(long id, Proto proto, long pos, Dir dir) {
        this.id = id;
        this.proto = proto;
        this.pos = pos;
        this.dir = dir;
    }

    public final int sizeX() {
        return dir == Dir.EAST || dir == Dir.WEST ? proto.d() : proto.w();
    }

    public final int sizeZ() {
        return dir == Dir.EAST || dir == Dir.WEST ? proto.w() : proto.d();
    }

    /**
     * World position of a cell given relative to a machine that faces north:
     * {@code lx} counts from left to right, {@code lz} from front to back.
     */
    public final long cell(int lx, int ly, int lz) {
        int w = proto.w(), d = proto.d();
        return switch (dir) {
            case EAST -> Pos.add(pos, d - 1 - lz, ly, lx);
            case SOUTH -> Pos.add(pos, w - 1 - lx, ly, d - 1 - lz);
            case WEST -> Pos.add(pos, lz, ly, w - 1 - lx);
            default -> Pos.add(pos, lx, ly, lz);
        };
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

    public final void sleep(Inserter i) {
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
