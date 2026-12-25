package ferroworks.core.robot;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Filtered;
import ferroworks.core.node.Node;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

/** A chest that logistic robots bring items to or take them from. */
public final class LogisticChest extends Chest implements Filtered {
    public enum Role {
        /** Gives what is asked for, and is asked last. */
        PASSIVE,
        /** Wants to be empty: robots carry everything away. */
        ACTIVE,
        /** Takes what nobody has asked for. */
        STORAGE,
        /** Asks for items and gives them to builders, and to requesters that want it. */
        BUFFER,
        /** Asks for items and keeps them. */
        REQUESTER;

        /** The category of its machine type. */
        public String category() {
            return name().toLowerCase(Locale.ROOT);
        }

        public boolean asks() {
            return this == BUFFER || this == REQUESTER;
        }
    }

    /** Different items that one chest can ask for, and the most of each. */
    public static final int REQUESTS = 12, MOST = 9999;

    public final Role role;
    /** The items it asks for, and how many of each. 0 is an empty place. */
    private final int[] wants = new int[REQUESTS], amount = new int[REQUESTS];
    /** Requesters: whether robots may take from buffer chests for them. Both kinds: whether they carry away what is not asked for. */
    private boolean fromBuffers, clears;
    /** Storage: the only item that robots bring, or 0. */
    private int filter;
    private final Factory f;
    final Bookings booked = new Bookings();
    /** The robot network that it is in, or null. */
    RobotNet net;

    public LogisticChest(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        this.f = f;
        role = Role.valueOf(proto.category().toUpperCase(Locale.ROOT));
    }

    /** False when no roboport reaches it. */
    public boolean served() {
        return net != null;
    }

    // ---- Settings ----

    /** The item in a place of the list of requests, or 0. */
    public int wants(int i) {
        return wants[i];
    }

    public int amount(int i) {
        return amount[i];
    }

    /** Sets one request. An item can only be in one place. */
    public void request(int i, int item, int n) {
        if (!role.asks()) return;
        n = Math.min(n, MOST);
        if (n <= 0) item = 0;
        for (int k = 0; k < REQUESTS; k++) if (k != i && item != 0 && wants[k] == item) wants[k] = amount[k] = 0;
        wants[i] = item;
        amount[i] = item == 0 ? 0 : n;
    }

    /** How many of this item it asks for. */
    int asked(int item) {
        for (int i = 0; i < REQUESTS; i++) if (wants[i] == item) return amount[i];
        return 0;
    }

    public boolean fromBuffers() {
        return fromBuffers;
    }

    public boolean clears() {
        return clears;
    }

    public void setFromBuffers(boolean on) {
        fromBuffers = on && role == Role.REQUESTER;
    }

    public void setClears(boolean on) {
        clears = on && role.asks();
    }

    @Override
    public int filter() {
        return filter;
    }

    @Override
    public void setFilter(int item) {
        if (role == Role.STORAGE) filter = item;
    }

    // ---- For robots ----

    /** How many of this item robots can still be sent for. */
    int available(int item) {
        return count(item) - booked.leaving(item);
    }

    /** How many of this item somebody else can get, or have carried away: what is not asked for here. */
    int spare(int item) {
        return available(item) - asked(item);
    }

    /** How many of this item still fit in when everything that is on its way has arrived. */
    int room(int item) {
        int free = 0, part = 0, stack = f.catalog.stackSize(item);
        for (int i = 0; i < limit; i++) {
            if (count[i] == 0) free++;
            else if (this.item[i] == item) part += Math.max(0, stack - count[i]);
        }
        for (Map.Entry<Integer, Integer> e : booked.coming().entrySet()) {
            int other = e.getKey(), more = e.getValue();
            if (other == item) {
                part -= more;
                continue;
            }
            int size = f.catalog.stackSize(other);
            for (int i = 0; i < limit && more > 0; i++) if (count[i] > 0 && this.item[i] == other) more -= Math.max(0, size - count[i]);
            if (more > 0) free -= Math.ceilDiv(more, size);
        }
        return Math.max(0, part + Math.max(0, free) * stack);
    }

    // ---- Life ----

    @Override
    protected void follow(Node old) {
        super.follow(old);
        if (!(old instanceof LogisticChest c)) return;
        if (role.asks()) {
            for (int i = 0; i < REQUESTS; i++) request(i, c.wants[i], c.amount[i]);
            setFromBuffers(c.fromBuffers);
            setClears(c.clears);
        }
        setFilter(c.filter);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeByte((fromBuffers ? 1 : 0) | (clears ? 2 : 0));
        saveItem(f, out, filter);
        for (int i = 0; i < REQUESTS; i++) {
            saveItem(f, out, wants[i]);
            out.writeInt(amount[i]);
        }
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        int flags = in.readByte();
        fromBuffers = (flags & 1) != 0;
        clears = (flags & 2) != 0;
        filter = loadItem(f, in);
        for (int i = 0; i < REQUESTS; i++) {
            wants[i] = loadItem(f, in);
            amount[i] = in.readInt();
        }
    }
}
