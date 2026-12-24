package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

/** Burns fuel to turn water into steam at 165 degrees. One unit of water makes ten units of steam. */
public final class Boiler extends FluidNode {
    /** Heating steam from 15 to 165 degrees takes 0.2 kJ per degree and unit. */
    public static final long JOULES_PER_MILLI = 30;

    private final Factory f;

    public Boiler(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        this.f = f;
    }

    @Override
    public int accepts(int item) {
        return burner.accepts(f, item);
    }

    @Override
    public void insert(int item, int n) {
        burner.insert(item, n);
        changed();
    }

    @Override
    public void tick(Factory f) {
        Segment water = boxes[0].segment, steam = boxes[1].segment;
        long full = proto.watts() / 20 / JOULES_PER_MILLI;
        long make = Math.min(full, Math.min(steam.capacity - steam.amount, water.amount * 10));
        if (make <= 0) {
            rest(water.amount == 0 ? Status.NO_INPUT : Status.OUTPUT_FULL);
            return;
        }
        // Burn only what this tick needs, so that an idle power plant does not waste fuel.
        long got = burner.use(f, this, make * JOULES_PER_MILLI) / JOULES_PER_MILLI;
        status = got == 0 ? Status.NO_FUEL : Status.WORKING;
        if (got == 0) return;
        steam.fill(boxes[1].only(), got);
        water.drain((got + 9) / 10);
    }
}
