package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Shoots a laser at one enemy at a time. It needs no magazines, but power from the electric network: a little while it
 * waits, and much more to fill its capacitor again after each shot.
 */
public final class LaserTurret extends Turret {
    /** Joules in one shot. */
    public static final long SHOT = 800_000;
    /** Joules that the capacitor holds: two shots. */
    public static final long CAPACITY = 2 * SHOT;
    /** Points of damage of one shot, before research. */
    public static final int DAMAGE = 50;

    /** Joules in the capacitor. */
    private long charge;
    /** Shots fired, for the renderer and the tests. */
    private int shots;

    public LaserTurret(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(f, id, proto, pos, dir);
    }

    public long charge() {
        return charge;
    }

    /** For tests: fills the capacitor from somewhere else. */
    public void charge(long joules) {
        charge = Math.max(0, Math.min(CAPACITY, joules));
    }

    public int shots() {
        return shots;
    }

    @Override
    public int rounds() {
        return shots;
    }

    @Override
    public boolean usesAmmo() {
        return false;
    }

    @Override
    public void tick(Factory f) {
        if (wait > 0) wait--;
        // It always asks for its standby power, and for more while the capacitor is not full.
        long want = drainPerTick() + (charge < CAPACITY ? perTick() : 0);
        demand = want;
        int s = net == null ? 0 : net.satisfaction;
        long got = want * s / FULL;
        charge = Math.min(CAPACITY, charge + got);
        boolean powered = charge >= SHOT;

        long turn = f.time() + id;
        if (foe != 0 && turn % 10 == 0 && !f.foes.valid(foe, pos, proto.reach())) foe = 0;
        if (foe == 0 && turn % 5 == 0) foe = f.foes.find(pos, proto.reach());
        if (!powered) status = s == 0 ? Status.NO_POWER : Status.LOW_POWER;
        else status = foe == 0 ? Status.IDLE : Status.WORKING;
        if (foe == 0 || wait > 0 || !powered) return;
        charge -= SHOT;
        shots++;
        wait = proto.speed();
        f.foes.hit(foe, DAMAGE * (100 + f.research.damageBonus()) / 100, this);
    }

    private long perTick() {
        return proto.watts() / 20;
    }

    private long drainPerTick() {
        return proto.drain() / 20;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeLong(charge);
        out.writeInt(shots);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        charge = Math.min(CAPACITY, in.readLong());
        shots = in.readInt();
    }
}
