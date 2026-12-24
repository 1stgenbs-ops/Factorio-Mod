package ferroworks.core;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * How much ore is left in each deposit cell. Cells are asked for once and remembered from then on, so drills
 * keep working while their chunk is unloaded. Empty cells stay in the list until the block has been replaced.
 */
public final class Deposits {
    /** Looks at the world. Returns null where there is no deposit or the chunk is not loaded. */
    public interface Source {
        Stack look(long pos);
    }

    public interface Listener {
        void emptied(long pos);
    }

    private final Map<Long, Stack> cells = new HashMap<>();
    public Source source = pos -> null;
    public Listener listener = pos -> {};

    public Stack at(long pos) {
        Stack s = cells.get(pos);
        if (s == null) {
            s = source.look(pos);
            if (s != null) cells.put(pos, s);
        }
        return s;
    }

    /** What is already known about a cell, without looking at the world. */
    public Stack known(long pos) {
        return cells.get(pos);
    }

    public int amount(long pos) {
        Stack s = at(pos);
        return s == null ? 0 : s.count();
    }

    /** Takes one item out of a cell and returns it, or 0 when the cell is empty. */
    public int mine(long pos) {
        Stack s = at(pos);
        if (s == null || s.count() <= 0) return 0;
        cells.put(pos, new Stack(s.item(), s.count() - 1));
        if (s.count() == 1) listener.emptied(pos);
        return s.item();
    }

    /** Takes oil out of a cell, which loses strength down to a floor but never runs dry. Returns the strength before. */
    public int tap(long pos, int floor) {
        Stack s = at(pos);
        if (s == null) return 0;
        if (s.count() > floor) cells.put(pos, new Stack(s.item(), s.count() - 1));
        return s.count();
    }

    public void set(long pos, int item, int count) {
        cells.put(pos, new Stack(item, count));
    }

    public void forget(long pos) {
        cells.remove(pos);
    }

    public Set<Map.Entry<Long, Stack>> all() {
        return cells.entrySet();
    }
}
