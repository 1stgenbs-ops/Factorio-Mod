package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Port;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Burns fuel to turn water into steam at 165 degrees. One unit of water makes ten units of steam. A big one gets fuel
 * and water through its input blocks and gives steam through its output blocks.
 */
public final class Boiler extends FluidNode implements Big {
    /** Heating steam from 15 to 165 degrees takes 0.2 kJ per degree and unit. */
    public static final long JOULES_PER_MILLI = 30;

    private final Factory f;
    /** Only for big ones. */
    private final Body body;
    private Box[] water, steam;

    public Boiler(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        this.f = f;
        body = proto.shape() == null ? null : new Body(this);
        water = body == null ? new Box[]{boxes[0]} : Box.NONE;
        steam = body == null ? new Box[]{boxes[1]} : Box.NONE;
        tune();
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public void reshaped() {
        int clean = f.catalog.fluids.id("water"), hot = f.catalog.fluids.id("steam");
        for (Port p : body.ports()) p.open(p.gives() ? hot : clean);
        water = Ways.of(body.ports(), false, clean);
        steam = Ways.of(body.ports(), true, hot);
        tune();
        changed();
    }

    @Override
    public boolean shut() {
        return body != null;
    }

    @Override
    protected int cardMachines() {
        return body == null ? 1 : body.units();
    }

    @Override
    public int accepts(int item) {
        return burner.accepts(f, item, cardMachines());
    }

    @Override
    public void insert(int item, int n) {
        burner.insert(item, n);
        changed();
    }

    @Override
    public void tick(Factory f) {
        if (body != null && !body.complete()) {
            rest(Status.INCOMPLETE);
            return;
        }
        if (water.length == 0 || steam.length == 0) {
            rest(water.length == 0 ? Status.NO_INPUT_BLOCK : Status.NO_OUTPUT_BLOCK);
            return;
        }
        long full = proto.watts() / 20 / JOULES_PER_MILLI * cardMachines(), there = Ways.amount(water);
        int hot = steam[0].only();
        long make = Math.min(full, Math.min(Ways.room(steam, hot), there * 10));
        if (make <= 0) {
            rest(there == 0 ? Status.NO_INPUT : Status.OUTPUT_FULL);
            return;
        }
        // Burn only what this tick needs, so that an idle power plant does not waste fuel.
        long got = burner.use(f, this, make * JOULES_PER_MILLI) / JOULES_PER_MILLI;
        status = got == 0 ? Status.NO_FUEL : Status.WORKING;
        if (got == 0) return;
        Ways.fill(steam, hot, got);
        Ways.drain(water, (got + 9) / 10);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        if (body != null) body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        if (body != null) body.load(in, version);
    }
}
