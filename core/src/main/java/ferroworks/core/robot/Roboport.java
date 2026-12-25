package ferroworks.core.robot;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.node.Machine;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** Where robots live and charge. It holds robots and repair kits, and electricity for bad times. */
public final class Roboport extends Machine {
    /** The first slots are for robots and the others for repair kits. */
    public static final int ROBOTS = 7, KITS = 7, PADS = 4;
    /** Joules that fit in, and that each pad gives in a tick. */
    public static final long BUFFER = 100_000_000, PAD = 500_000 / 20;
    /** Joules in a tick for itself. */
    private static final long OWN = 50_000 / 20;

    private final Factory f;
    public final int[] item = new int[ROBOTS + KITS], count = new int[ROBOTS + KITS];
    private long energy;
    /** Points left in opened repair kits. */
    int opened;
    RobotNet robots;
    final Bookings booked = new Bookings();
    final Robot[] pads = new Robot[PADS];
    final List<Robot> queue = new ArrayList<>();
    /** Robots that are here to charge, or on their way to do so or to rest. */
    int guests;

    public Roboport(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        demand = most();
    }

    /** Most joules that come in in a tick. */
    private long most() {
        return proto.watts() / 20;
    }

    public long energy() {
        return energy;
    }

    /** The robots that it shares its work with. Null until the next tick after it was placed. */
    public RobotNet robotNet() {
        return robots;
    }

    /** Robots that charge here at the moment. */
    public int charging() {
        int n = 0;
        for (Robot r : pads) if (r != null) n++;
        return n;
    }

    public int waiting() {
        return queue.size();
    }

    boolean powered() {
        return energy >= PAD;
    }

    // ---- Areas ----

    private boolean within(long at, int border) {
        return Math.abs(Pos.x(at) - Pos.x(pos)) <= border && Math.abs(Pos.z(at) - Pos.z(pos)) <= border;
    }

    /** True when logistic robots serve chests here. All heights are part of the area. */
    public boolean covers(long at) {
        return within(at, proto.reach());
    }

    /** True when construction robots build here. */
    public boolean builds(long at) {
        return within(at, proto.supply());
    }

    boolean touches(Roboport o) {
        return within(o.pos, proto.reach() + o.proto.reach() + 1);
    }

    // ---- Items ----

    private int first(int id) {
        return f.catalog.isRobot(id) ? 0 : id != 0 && id == f.catalog.repairKit ? ROBOTS : -1;
    }

    /** True when this slot is for this item. */
    public boolean fits(int slot, int id) {
        return first(id) == (slot < ROBOTS ? 0 : ROBOTS);
    }

    int room(int id) {
        int from = first(id), room = 0, stack = f.catalog.stackSize(id);
        if (from < 0) return 0;
        for (int i = from; i < from + (from == 0 ? ROBOTS : KITS); i++) {
            if (count[i] == 0) room += stack;
            else if (item[i] == id) room += Math.max(0, stack - count[i]);
        }
        return room;
    }

    int holds(int id) {
        int n = 0;
        for (int i = 0; i < item.length; i++) if (count[i] > 0 && item[i] == id) n += count[i];
        return n;
    }

    /** Robots that are out keep their places. */
    @Override
    public int accepts(int id) {
        return Math.max(0, room(id) - (first(id) == 0 ? guests : 0));
    }

    @Override
    public void insert(int id, int n) {
        int from = first(id), to = from + (from == 0 ? ROBOTS : KITS), stack = f.catalog.stackSize(id);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = from; i < to && n > 0; i++) {
                if (pass == 0 ? count[i] == 0 || item[i] != id : count[i] != 0) continue;
                int k = Math.min(n, stack - count[i]);
                if (k <= 0) continue;
                item[i] = id;
                count[i] += k;
                n -= k;
            }
        }
        changed();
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
            set(i, id, count[i] - n);
            left -= n;
        }
        return max - left;
    }

    /** Direct slot access for the screen. */
    public void set(int slot, int id, int n) {
        item[slot] = n == 0 ? 0 : id;
        count[slot] = n;
        changed();
    }

    // ---- Repair ----

    /** How many robots can still get something to repair with here. */
    int kits() {
        int kit = f.catalog.repairKit;
        return kit == 0 ? 0 : holds(kit) + (opened > 0 ? 1 : 0) - booked.leaving(kit);
    }

    /** Takes out what is left of an opened kit, or a new one. */
    int openKit() {
        int points = opened;
        opened = 0;
        return points > 0 ? points : extract(f.catalog.repairKit, 1) * f.catalog.kitPoints;
    }

    // ---- Life ----

    /** Takes in electricity and charges the robots on its pads. Returns true when one of them is done. */
    boolean charge(long now) {
        int s = net == null ? 0 : net.satisfaction;
        energy = Math.max(0, Math.min(BUFFER, energy + demand * s / FULL - OWN));
        boolean done = false, busy = false;
        for (Robot r : pads) {
            if (r == null || now < r.due) continue;
            long n = Math.min(Math.min(PAD, energy), Robot.BATTERY - r.energy);
            energy -= n;
            r.energy += (int) n;
            busy |= n > 0;
            done |= r.energy == Robot.BATTERY;
        }
        demand = OWN + Math.min(most() - OWN, BUFFER - energy);
        status = energy < PAD ? s == 0 ? Status.NO_POWER : Status.LOW_POWER : busy || guests > 0 ? Status.WORKING : Status.IDLE;
        return done;
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        super.drops(f, sink);
        for (int i = 0; i < item.length; i++) if (count[i] > 0) sink.accept(item[i], count[i]);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeLong(energy);
        out.writeInt(opened);
        for (int i = 0; i < item.length; i++) {
            saveItem(f, out, item[i]);
            out.writeInt(count[i]);
        }
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        energy = in.readLong();
        opened = in.readInt();
        for (int i = 0; i < item.length; i++) {
            item[i] = loadItem(f, in);
            count[i] = in.readInt();
        }
    }
}
