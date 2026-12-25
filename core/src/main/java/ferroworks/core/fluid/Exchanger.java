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
 * Turns water into superheated steam with the heat of heat pipes. One unit of water makes ten units of steam. In the
 * walls of a big one, the input blocks with a heat pipe in front of them take heat and the others water.
 */
public final class Exchanger extends FluidNode implements Big {
    private final Factory f;
    /** Only for big ones. */
    private final Body body;
    private Box[] water, steam, heat;

    public Exchanger(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
        this.f = f;
        body = proto.shape() == null ? null : new Body(this);
        water = body == null ? new Box[]{boxes[0]} : Box.NONE;
        steam = body == null ? new Box[]{boxes[1]} : Box.NONE;
        heat = body == null ? new Box[]{boxes[2]} : Box.NONE;
        tune();
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public void reshaped() {
        int clean = f.catalog.fluids.id("water"), hot = f.catalog.fluids.id("hot_steam"), warm = f.catalog.fluids.id(Heat.NAME);
        for (Port p : body.ports()) p.open(p.gives() ? hot : p.meets(f, warm) ? warm : clean);
        water = Ways.of(body.ports(), false, clean);
        steam = Ways.of(body.ports(), true, hot);
        heat = Ways.of(body.ports(), false, warm);
        tune();
        changed();
    }

    /** Something was placed or taken away in front of an input block. */
    @Override
    public void beside(Port p) {
        int warm = f.catalog.fluids.id(Heat.NAME);
        if (!body.complete() || p.gives() || p.meets(f, warm) == (p.box().only() == warm)) return;
        f.loosenFluids();
        reshaped();
        f.watcher.portsChanged(this);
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
    public void tick(Factory f) {
        if (body != null && !body.complete()) {
            rest(Status.INCOMPLETE);
            return;
        }
        if (water.length == 0 || steam.length == 0) {
            rest(water.length == 0 ? Status.NO_INPUT_BLOCK : Status.NO_OUTPUT_BLOCK);
            return;
        }
        long most = proto.watts() / 20 / Heat.JOULES_PER_MILLI * cardMachines(), there = Ways.amount(water);
        long hot = Ways.heat(heat) * 1000 / Heat.JOULES_PER_MILLI;
        long make = Math.min(Math.min(most, hot), Math.min(Ways.room(steam, steam[0].only()), there * 10));
        if (make <= 0) {
            rest(there == 0 ? Status.NO_INPUT : hot == 0 ? Status.TOO_COLD : Status.OUTPUT_FULL);
            return;
        }
        status = Status.WORKING;
        Ways.cool(heat, (make * Heat.JOULES_PER_MILLI + 999) / 1000);
        Ways.fill(steam, steam[0].only(), make);
        Ways.drain(water, (make + 9) / 10);
    }

    /** The temperature in front of it. */
    public int degrees() {
        return heat.length == 0 ? Heat.COLD : Heat.degrees(heat[0].segment);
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
