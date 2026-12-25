package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.function.IntPredicate;

public class Chest extends Node {
    public final int[] item, count;
    /** Slots that automation may fill. Players use this to throttle production. */
    public int limit;
    private final Factory f;

    public Chest(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        item = new int[proto.supply()];
        count = new int[proto.supply()];
        limit = item.length;
    }

    /** How many of this item are inside. */
    public final int count(int id) {
        int n = 0;
        for (int i = 0; i < item.length; i++) if (count[i] > 0 && item[i] == id) n += count[i];
        return n;
    }

    @Override
    public int accepts(int id) {
        int room = 0, stack = f.catalog.stackSize(id);
        for (int i = 0; i < limit; i++) {
            if (count[i] == 0) room += stack;
            else if (item[i] == id) room += Math.max(0, stack - count[i]);
        }
        return room;
    }

    @Override
    public void insert(int id, int n) {
        int stack = f.catalog.stackSize(id);
        for (int i = 0; i < limit && n > 0; i++) {
            if (count[i] > 0 && item[i] == id) n -= fill(i, id, Math.min(n, stack - count[i]));
        }
        for (int i = 0; i < limit && n > 0; i++) {
            if (count[i] == 0) n -= fill(i, id, Math.min(n, stack));
        }
        if (n > 0) throw new IllegalStateException("chest overfilled");
        changed();
    }

    private int fill(int slot, int id, int n) {
        if (n <= 0) return 0;
        item[slot] = id;
        count[slot] += n;
        return n;
    }

    @Override
    public int offers(IntPredicate wanted) {
        for (int i = 0; i < item.length; i++) if (count[i] > 0 && wanted.test(item[i])) return item[i];
        return 0;
    }

    @Override
    public int extract(int id, int max) {
        int left = max;
        for (int i = item.length - 1; i >= 0 && left > 0; i--) {
            if (count[i] == 0 || item[i] != id) continue;
            int n = Math.min(left, count[i]);
            count[i] -= n;
            if (count[i] == 0) item[i] = 0;
            left -= n;
        }
        if (left < max) changed();
        return max - left;
    }

    /** Direct slot access for the chest screen. */
    public void set(int slot, int id, int n) {
        item[slot] = n == 0 ? 0 : id;
        count[slot] = n;
        changed();
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        for (int i = 0; i < item.length; i++) if (count[i] > 0) sink.accept(item[i], count[i]);
    }

    @Override
    protected void follow(Node old) {
        Chest c = (Chest) old;
        limit = c.limit == c.item.length ? item.length : Math.min(c.limit, item.length);
    }

    /** Slots beyond the limit may hold something, too, when a player has put it there. */
    @Override
    protected int put(Factory f, int id, int n) {
        int keep = limit;
        limit = item.length;
        int fits = Math.min(n, accepts(id));
        insert(id, fits);
        limit = keep;
        return fits;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        out.writeInt(limit);
        out.writeInt(item.length);
        for (int i = 0; i < item.length; i++) {
            saveItem(f, out, item[i]);
            out.writeInt(count[i]);
        }
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        limit = Math.min(in.readInt(), item.length);
        int n = in.readInt();
        for (int i = 0; i < n; i++) {
            int id = loadItem(f, in), c = in.readInt();
            if (i < item.length) {
                item[i] = id;
                count[i] = c;
            }
        }
    }
}
