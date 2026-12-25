package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * The control block of a rocket silo: a 5 x 4 x 5 casing multiblock with an open launch bay in its roof.
 *
 * <p>It takes light structures, rocket fuel and rocket control units and builds {@link #PARTS} rocket parts, one after the
 * other. When the rocket is complete it can be launched, by hand or, with a satellite in the payload slot and
 * {@link #autoLaunch} on, by itself. A launch takes {@link #LAUNCH_TICKS} ticks, in which the rocket rises out of the bay.
 * A rocket that carried a satellite sends {@link #SCIENCE} space science packs back into the output buffer.
 */
public final class RocketSilo extends Machine implements Big {
    /** Rocket parts in one rocket, as in the game that this one follows. */
    public static final int PARTS = 100;
    /** Ticks to build one rocket part at full power. */
    public static final int PART_TICKS = 20;
    /** Ticks of the launch sequence. */
    public static final int LAUNCH_TICKS = 100;
    /** Space science packs that come back from a rocket with a satellite. */
    public static final int SCIENCE = 1000;
    /** How many items fit in each ingredient slot and in the payload slot. */
    public static final int LIMIT = 100, PAYLOAD_LIMIT = 10;
    /** How many space science packs fit in the output buffer. */
    public static final int OUTPUT_LIMIT = 2000;

    /** Slots, in the order of the menu: three ingredients, the payload, and the output. */
    public static final int LIGHT_STRUCTURE = 0, ROCKET_FUEL = 1, CONTROL_UNIT = 2, PAYLOAD = 3, OUTPUT = 4, SLOTS = 5;

    public static final String LIGHT_STRUCTURE_ITEM = "ferroworks:light_structure", ROCKET_FUEL_ITEM = "ferroworks:rocket_fuel",
            CONTROL_UNIT_ITEM = "ferroworks:rocket_control_unit", SATELLITE_ITEM = "ferroworks:satellite", SCIENCE_ITEM = "ferroworks:space_science_pack";

    private final Factory f;
    private final Body body;
    private final int[] count = new int[SLOTS];
    /** Rocket parts built so far, and ticks of work on the next one. */
    private int parts;
    private long work;
    /** Ticks left of the launch sequence, 0 when no rocket is on its way. */
    private int launch;
    /** Whether the rocket that is on its way carries a satellite. */
    private boolean satellite;
    private boolean autoLaunch;
    private int launched;

    public RocketSilo(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        body = new Body(this);
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public void reshaped() {
        changed();
    }

    // ---- Items ----

    private int item(String name) {
        return f.catalog.items.id(name);
    }

    /** The item that belongs in this slot, or 0 when the datapack does not have it. */
    public int itemOf(int slot) {
        return item(switch (slot) {
            case LIGHT_STRUCTURE -> LIGHT_STRUCTURE_ITEM;
            case ROCKET_FUEL -> ROCKET_FUEL_ITEM;
            case CONTROL_UNIT -> CONTROL_UNIT_ITEM;
            case PAYLOAD -> SATELLITE_ITEM;
            default -> SCIENCE_ITEM;
        });
    }

    public int count(int slot) {
        return count[slot];
    }

    /** Direct access for the machine screen. */
    public void set(int slot, int item, int n) {
        if (slot < 0 || slot >= SLOTS) return;
        if (n > 0 && item != itemOf(slot)) return;
        count[slot] = Math.max(0, Math.min(n, limit(slot)));
        changed();
    }

    public static int limit(int slot) {
        return slot == OUTPUT ? OUTPUT_LIMIT : slot == PAYLOAD ? PAYLOAD_LIMIT : LIMIT;
    }

    private int slotFor(int item) {
        if (item == 0) return -1;
        for (int slot = 0; slot < OUTPUT; slot++) if (itemOf(slot) == item) return slot;
        return -1;
    }

    @Override
    public int accepts(int item) {
        int slot = slotFor(item);
        return slot < 0 ? 0 : limit(slot) - count[slot];
    }

    @Override
    public void insert(int item, int n) {
        int slot = slotFor(item);
        if (slot < 0) return;
        count[slot] += n;
        changed();
    }

    @Override
    public int offers(java.util.function.IntPredicate wanted) {
        int science = itemOf(OUTPUT);
        return count[OUTPUT] > 0 && science != 0 && wanted.test(science) ? science : 0;
    }

    @Override
    public int extract(int item, int max) {
        if (item == 0 || item != itemOf(OUTPUT)) return 0;
        int n = Math.min(max, count[OUTPUT]);
        count[OUTPUT] -= n;
        if (n > 0) changed();
        return n;
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        super.drops(f, sink);
        for (int slot = 0; slot < SLOTS; slot++) if (count[slot] > 0) sink.accept(itemOf(slot), count[slot]);
    }

    // ---- State ----

    public int parts() {
        return parts;
    }

    /** How far the rocket is built, in thousandths, including the part that is being built. */
    public int progress() {
        if (launching()) return 1000;
        return (int) Math.min(1000, (parts * 1000L + work * 1000 / (PART_TICKS * (long) FULL)) / PARTS);
    }

    /** How far the rocket is built, in percent. */
    public int percent() {
        return progress() / 10;
    }

    public boolean ready() {
        return parts >= PARTS && launch == 0;
    }

    public boolean launching() {
        return launch > 0;
    }

    /** Ticks since the rocket started to rise, for drawing it. */
    public int launchTicks() {
        return launch == 0 ? 0 : LAUNCH_TICKS - launch;
    }

    public boolean hasSatellite() {
        return count[PAYLOAD] > 0;
    }

    public boolean autoLaunch() {
        return autoLaunch;
    }

    public void setAutoLaunch(boolean on) {
        autoLaunch = on;
        changed();
    }

    public int launched() {
        return launched;
    }

    /** Whether a rocket with a satellite would find room for its space science packs. */
    private boolean roomForScience() {
        return count[OUTPUT] + SCIENCE <= OUTPUT_LIMIT;
    }

    /**
     * Starts the launch of a finished rocket. A rocket with a satellite only goes when its space science packs fit in
     * the output buffer.
     *
     * @return true when the rocket started
     */
    public boolean launch() {
        if (!ready() || !body.complete()) return false;
        if (hasSatellite() && !roomForScience()) return false;
        satellite = hasSatellite();
        if (satellite) count[PAYLOAD]--;
        parts = 0;
        work = 0;
        launch = LAUNCH_TICKS;
        status = Status.WORKING;
        changed();
        f.rocketStarted(this);
        return true;
    }

    private void landed() {
        launch = 0;
        launched++;
        boolean carried = satellite;
        satellite = false;
        if (carried) count[OUTPUT] = Math.min(OUTPUT_LIMIT, count[OUTPUT] + SCIENCE);
        changed();
        f.rocketLanded(this, carried);
    }

    @Override
    public void tick(Factory f) {
        if (!body.complete()) {
            rest(Status.INCOMPLETE);
            return;
        }
        if (launch > 0) {
            // The launch itself needs no power.
            demand = 0;
            status = Status.WORKING;
            if (--launch == 0) landed();
            return;
        }
        if (parts >= PARTS) {
            if (autoLaunch && hasSatellite() && roomForScience() && launch()) return;
            rest(Status.IDLE);
            return;
        }
        for (int slot = 0; slot < PAYLOAD; slot++) {
            if (count[slot] > 0) continue;
            rest(body.hasPort(false) ? Status.NO_INPUT : Status.NO_INPUT_BLOCK);
            return;
        }
        int speed = work(f);
        if (speed == 0) return;
        work += speed;
        if (work < (long) PART_TICKS * FULL) return;
        work -= (long) PART_TICKS * FULL;
        for (int slot = 0; slot < PAYLOAD; slot++) count[slot]--;
        parts++;
        changed();
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        for (int c : count) out.writeInt(c);
        out.writeInt(parts);
        out.writeLong(work);
        out.writeInt(launch);
        out.writeBoolean(satellite);
        out.writeBoolean(autoLaunch);
        out.writeInt(launched);
        body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        for (int slot = 0; slot < SLOTS; slot++) count[slot] = in.readInt();
        parts = Math.min(PARTS, in.readInt());
        work = in.readLong();
        launch = in.readInt();
        satellite = in.readBoolean();
        autoLaunch = in.readBoolean();
        launched = in.readInt();
        body.load(in, version);
    }
}
