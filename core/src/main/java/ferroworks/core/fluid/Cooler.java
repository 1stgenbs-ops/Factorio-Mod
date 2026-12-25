package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** The control block of a cooling tower, which turns used steam back into water. Ten units of steam give one of water. */
public final class Cooler extends Node implements Big {
    private final Factory f;
    private final Body body;
    private Box[] steam = Box.NONE, water = Box.NONE;
    /** Steam cooled in the last tick, in thousandths of a unit. */
    private long cooled;

    public Cooler(Factory f, long id, Proto proto, long pos, Dir dir) {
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

    /** Most steam in one tick, in thousandths of a unit. */
    public long most() {
        return (long) body.units() * proto.speed() * FluidNode.UNIT / 20;
    }

    public long cooled() {
        return cooled;
    }

    @Override
    public void reshaped() {
        int used = f.catalog.fluids.id("used_steam"), clean = f.catalog.fluids.id("water");
        for (Port p : body.ports()) p.open(p.gives() ? clean : used);
        steam = Ways.of(body.ports(), false, used);
        water = Ways.of(body.ports(), true, clean);
        cooled = 0;
        if (!body.complete()) status = Status.INCOMPLETE;
    }

    @Override
    public void tick(Factory f) {
        cooled = 0;
        if (!body.complete()) {
            status = Status.INCOMPLETE;
            return;
        }
        if (steam.length == 0 || water.length == 0) {
            status = steam.length == 0 ? Status.NO_INPUT_BLOCK : Status.NO_OUTPUT_BLOCK;
            return;
        }
        int clean = water[0].only();
        long in = Ways.amount(steam), room = Ways.room(water, clean);
        cooled = Math.min(Math.min(in, most()), room * 10) / 10 * 10;
        Ways.drain(steam, cooled);
        Ways.fill(water, clean, cooled / 10);
        status = cooled > 0 ? Status.WORKING : in < 10 ? Status.NO_INPUT : Status.OUTPUT_FULL;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        body.load(in, version);
    }
}
