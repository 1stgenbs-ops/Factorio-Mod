package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.fluid.Box;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Sprays burning oil at enemies in a cone in front of it. It takes crude oil, heavy oil or light oil from pipes on any
 * side, and refined oil burns hotter: light oil does the most damage, crude oil the least.
 */
public final class FlameTurret extends Turret {
    /** Thousandths of a unit of oil in one burst. */
    public static final long BURST = 3_000;
    /** Points of damage of one burst with crude oil, before the bonus of the oil and research. */
    public static final int DAMAGE = 30;
    /** How much oil fits in it, in thousandths. */
    public static final long CAPACITY = 100_000;

    private final Factory f;
    private final Box[] boxes;
    /** Bursts fired, for the renderer. */
    private int bursts;

    public FlameTurret(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        this.f = f;
        boxes = new Box[]{Box.of(this, Box.Flow.IN, CAPACITY, 0, Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST)};
        boxes[0].anyOf(f.catalog.fluids.id("crude_oil"), f.catalog.fluids.id("heavy_oil"), f.catalog.fluids.id("light_oil"));
    }

    @Override
    public Box[] boxes() {
        return boxes;
    }

    @Override
    public boolean usesAmmo() {
        return false;
    }

    @Override
    public int rounds() {
        return bursts;
    }

    /** The oil in it, or 0. */
    public int fuel() {
        return boxes[0].segment == null ? 0 : boxes[0].segment.fluid;
    }

    /** Thousandths of a unit of oil in it. */
    public long amount() {
        return boxes[0].segment == null ? 0 : boxes[0].segment.amount;
    }

    /** How much harder the oil burns than crude oil, in percent. */
    public int bonus(int fluid) {
        if (fluid == 0) return 0;
        String name = f.catalog.fluids.name(fluid);
        return switch (name) {
            case "light_oil" -> 30;
            case "heavy_oil" -> 10;
            default -> 0;
        };
    }

    @Override
    public void tick(Factory f) {
        if (wait > 0) wait--;
        long turn = f.time() + id;
        if (foe != 0 && turn % 10 == 0 && !f.foes.valid(foe, pos, proto.reach())) foe = 0;
        if (foe == 0 && turn % 5 == 0) foe = f.foes.find(pos, proto.reach());
        boolean fueled = amount() >= BURST;
        if (!fueled) status = Status.NO_FUEL;
        else status = foe == 0 ? Status.IDLE : Status.WORKING;
        if (foe == 0 || wait > 0 || !fueled) return;
        int fluid = fuel();
        boxes[0].segment.drain(BURST);
        bursts++;
        wait = proto.speed();
        int damage = DAMAGE * (100 + bonus(fluid)) / 100 * (100 + f.research.damageBonus()) / 100;
        f.foes.hit(foe, damage, this);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        Box.save(f, boxes, out);
        out.writeInt(bursts);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        Box.load(f, boxes, in);
        bursts = in.readInt();
    }
}
