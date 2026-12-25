package ferroworks.core.belt;

import ferroworks.core.Dir;

import java.util.ArrayList;
import java.util.List;

/** One belt block in the graph. Moving items belong to its {@link Line}. */
public final class Belt {
    public enum Kind { PLAIN, ENTRY, EXIT, SPLIT }

    public final long id;
    public final long pos;
    public final Dir dir;
    public final Kind kind;
    /** Units per tick. */
    public final int speed;
    /** Most blocks between an underground entry and its exit. */
    public final int gap;
    /** Set while this is one half of a working splitter. A splitter block on its own is a plain belt. */
    Splitter splitter;
    /** For the left half of a splitter: a bit per lane, set when the right output is next, and then the same for the inputs. */
    public int turn;
    /** For half of a splitter: the only item that leaves here. All others take the other half. 0 for no filter. */
    int filter;
    /** For half of a splitter: whether its output is filled first and its input is emptied first. */
    int first;
    public static final int FIRST_OUT = 1, FIRST_IN = 2;

    Belt out;
    /** On a client: the server ends a line at this belt. */
    boolean cut;
    final List<Belt> ins = new ArrayList<>(3);
    Line line;
    /** Distance from the end of this block to the end of its line. */
    int start;
    /** Length on the line. An underground entry includes the hidden part up to its exit. */
    int len = Belts.TILE;

    public Belt(long id, long pos, Dir dir, Kind kind, int speed, int gap) {
        this.id = id;
        this.pos = pos;
        this.dir = dir;
        this.kind = kind;
        this.speed = speed;
        this.gap = gap;
    }

    /** True for half of a working splitter. */
    public boolean paired() {
        return splitter != null;
    }

    public boolean isPairedWith(Belt other) {
        return splitter != null && splitter == other.splitter;
    }

    public int filter() {
        return filter;
    }

    /** Only one half of a splitter has a filter, so this clears the other one. */
    public void setFilter(int item) {
        filter = item;
        if (item != 0 && splitter != null) splitter.other(this).filter = 0;
    }

    public int first() {
        return first;
    }

    public void setFirst(int flags) {
        first = flags & (FIRST_OUT | FIRST_IN);
    }

    public Belt out() {
        return out;
    }

    public List<Belt> ins() {
        return ins;
    }

    public Line line() {
        return line;
    }

    public int start() {
        return start;
    }

    public int length() {
        return len;
    }

    /** Where the part of this block that is above ground begins, as a distance from the end of the line. */
    public int visibleStart() {
        return start + len - Belts.TILE;
    }
}
