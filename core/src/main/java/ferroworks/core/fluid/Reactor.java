package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.function.IntPredicate;

/**
 * The control block of a nuclear reactor. Fuel cells heat the core, and every column of fuel makes as much heat again
 * for each column beside it, for the same fuel. Water boils in the core and leaves as superheated steam. Output blocks
 * that touch a heat pipe give heat instead.
 *
 * <p>The control rods follow the temperature by themselves, so that the reactor burns no more than is needed, unless a
 * player holds them at some height.
 */
public final class Reactor extends Node implements Big {
    /** Joules in a fuel cell. */
    public static final long CELL = 8_000_000_000L;
    /** Joules that warm one block of fuel by one degree. */
    private static final long PER_DEGREE = 2_500_000;
    /** The rods are all the way up below the first temperature, and all the way down above the second. */
    private static final int WARM = 600, HOT = 950;
    /** After a shutdown it has to cool down to this before it can start again. */
    public static final int RESTART = 800;
    /** Where a reactor without the safety shutdown melts. */
    public static final int MELTING = 1200;
    /** Height of the rods, in thousandths. */
    public static final int UP = 1000;
    private static final int STEP = 10;
    /** For {@link #mode()}: the rods follow the temperature. */
    public static final int AUTO = -1;

    private final Factory f;
    private final Body body;
    private Box[] water = Box.NONE, steam = Box.NONE, pipes = Box.NONE;
    private int cells, used;
    /** What is left of the cell that burns now. */
    private long left;
    /** Joules above {@link Heat#COLD} degrees in the core. */
    private long heat;
    private int rods, mode = AUTO;
    private boolean tripped;
    /** Joules of heat that were made, and joules that left, in the last tick. */
    private long made, given;

    public Reactor(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        status = Status.INCOMPLETE;
        body = new Body(this);
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public boolean shut() {
        return true;
    }

    // ---- What it is like ----

    /** Blocks of fuel in full columns. */
    private int fuel() {
        return body.groups() * Shape.fuel(body.size());
    }

    public int degrees() {
        return fuel() == 0 ? Heat.COLD : Heat.COLD + (int) (heat / (fuel() * PER_DEGREE));
    }

    private long heatAt(int degrees) {
        return (degrees - Heat.COLD) * PER_DEGREE * fuel();
    }

    /** Most joules of heat in one tick. */
    public long most() {
        return (long) proto.watts() / 20 * body.units();
    }

    public long made() {
        return made;
    }

    public long given() {
        return given;
    }

    /** How far the rods are up, in thousandths. */
    public int rods() {
        return rods;
    }

    /** Where a player wants the rods, or {@link #AUTO}. */
    public int mode() {
        return mode;
    }

    public void setMode(int height) {
        mode = height < 0 ? AUTO : Math.min(UP, height);
    }

    /** It got too hot and has shut itself down. */
    public boolean tripped() {
        return tripped;
    }

    /** Lets a reactor work again after a shutdown. Returns false while it is still too hot. */
    public boolean restart() {
        if (degrees() > RESTART) return false;
        tripped = false;
        return true;
    }

    public int cells() {
        return cells;
    }

    public int used() {
        return used;
    }

    /** What is left of the burning cell, in thousandths. */
    public int burning() {
        return (int) ((left * 1000 + CELL - 1) / CELL);
    }

    /** Enough cells for a few minutes, but no more than a stack. */
    private int limit() {
        return Math.max(5, Math.min(50, fuel() / 2));
    }

    // ---- Ports ----

    @Override
    public void reshaped() {
        if (!body.complete()) {
            water = steam = pipes = Box.NONE;
            status = Status.INCOMPLETE;
            rods = 0;
            made = given = 0;
            return;
        }
        int clean = f.catalog.fluids.id("water"), hot = f.catalog.fluids.id("hot_steam"), warm = f.catalog.fluids.id(Heat.NAME);
        for (Port p : body.ports()) p.open(!p.gives() ? clean : p.meets(f, warm) ? warm : hot);
        water = Ways.of(body.ports(), false, clean);
        steam = Ways.of(body.ports(), true, hot);
        pipes = Ways.of(body.ports(), true, warm);
        // A smaller core cannot be hotter than a large one was.
        heat = Math.min(heat, heatAt(Heat.MOST) - 1);
        changed();
    }

    /** Something was placed or taken away in front of an output block. */
    @Override
    public void beside(Port p) {
        int warm = f.catalog.fluids.id(Heat.NAME);
        if (!body.complete() || !p.gives() || p.meets(f, warm) == (p.box().only() == warm)) return;
        f.loosenFluids();
        reshaped();
        f.watcher.portsChanged(this);
    }

    // ---- Items ----

    @Override
    public int accepts(int item) {
        return item == f.catalog.fuelCell && body.complete() ? Math.max(0, limit() - cells) : 0;
    }

    @Override
    public void insert(int item, int count) {
        cells += count;
        changed();
    }

    @Override
    public int offers(IntPredicate wanted) {
        return used > 0 && wanted.test(f.catalog.usedCell) ? f.catalog.usedCell : 0;
    }

    @Override
    public int extract(int item, int max) {
        if (item != f.catalog.usedCell) return 0;
        int n = Math.min(max, used);
        used -= n;
        changed();
        return n;
    }

    /** Direct access for the machine screen. */
    public void setCells(int n) {
        cells = n;
        changed();
    }

    public void setUsed(int n) {
        used = n;
        changed();
    }

    // ---- Work ----

    @Override
    public void tick(Factory f) {
        made = given = 0;
        if (!body.complete()) {
            status = Status.INCOMPLETE;
            return;
        }
        steer();
        boolean starved = !burn();
        cool();
        if (degrees() >= Heat.MOST) {
            if (!f.meltdown) {
                tripped = true;
                rods = 0;
            } else if (degrees() >= MELTING) {
                f.watcher.melted(this);
                return;
            }
        }
        status = tripped ? Status.OVERHEATED : !body.hasPort(false) ? Status.NO_INPUT_BLOCK : !body.hasPort(true) ? Status.NO_OUTPUT_BLOCK
                : starved ? used > limit() ? Status.OUTPUT_FULL : Status.NO_FUEL : made > 0 || given > 0 ? Status.WORKING : Status.IDLE;
    }

    private void steer() {
        if (tripped) {
            rods = 0;
            return;
        }
        int want = mode != AUTO ? mode : Math.max(0, Math.min(UP, (HOT - degrees()) * UP / (HOT - WARM)));
        rods += Math.max(-STEP, Math.min(STEP, want - rods));
    }

    /** Returns false when there is nothing to burn. */
    private boolean burn() {
        long wanted = (long) proto.watts() / 20 * fuel() * rods / UP, burnt = 0;
        while (burnt < wanted) {
            if (left == 0) {
                if (cells == 0 || used > limit()) break;
                cells--;
                left = CELL;
                changed();
            }
            long n = Math.min(left, wanted - burnt);
            left -= n;
            burnt += n;
            if (left == 0) {
                used++;
                changed();
            }
        }
        made = burnt * body.units() / fuel();
        heat += made;
        return burnt > 0 || wanted == 0 || left > 0;
    }

    private void cool() {
        int hot = steam.length == 0 ? 0 : steam[0].only();
        long can = Math.min(Math.max(0, heat - heatAt(Heat.BOILING)), most() * 3 / 2) / Heat.JOULES_PER_MILLI;
        long make = hot == 0 ? 0 : Math.min(can, Math.min(Ways.amount(water) * 10, Ways.room(steam, hot)));
        if (make > 0) {
            Ways.fill(steam, hot, make);
            Ways.drain(water, (make + 9) / 10);
            heat -= make * Heat.JOULES_PER_MILLI;
            given += make * Heat.JOULES_PER_MILLI;
        }
        // Heat pipes become as hot as the core, and no hotter.
        long core = heat / 1000, room = heatAt(Heat.MOST) / 1000;
        for (Box b : pipes) {
            Segment s = b.segment;
            double level = (double) (core + s.amount) / (room + s.capacity);
            long n = Math.min(core, (long) (level * s.capacity) - s.amount);
            if (n <= 0) continue;
            n = s.fill(b.only(), n);
            core -= n;
            heat -= n * 1000;
            given += n * 1000;
        }
    }

    // ---- Saving ----

    @Override
    public void drops(Factory f, ItemSink sink) {
        if (cells > 0) sink.accept(f.catalog.fuelCell, cells);
        if (used > 0) sink.accept(f.catalog.usedCell, used);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        body.save(out);
        out.writeInt(cells);
        out.writeInt(used);
        out.writeLong(left);
        out.writeLong(heat);
        out.writeShort(rods);
        out.writeShort(mode);
        out.writeBoolean(tripped);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        body.load(in, version);
        cells = in.readInt();
        used = in.readInt();
        left = in.readLong();
        heat = in.readLong();
        rods = in.readShort();
        mode = in.readShort();
        tripped = in.readBoolean();
    }
}
