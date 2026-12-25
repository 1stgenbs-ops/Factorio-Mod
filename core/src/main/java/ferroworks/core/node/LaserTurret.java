package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Burns one enemy at a time with a continuous laser beam. It needs no magazines, but power from the electric network: a
 * little while it waits, and more to keep its capacitor filled. While it has an enemy and enough charge it beams on every
 * tick, using a twelfth of the old shot each tick and dealing a twelfth of the old damage, so that power and damage stay
 * the same over time.
 */
public final class LaserTurret extends Turret {
    /** Joules of one of the old shots: twelve ticks of the beam. */
    public static final long SHOT = 800_000;
    /** Joules that the capacitor holds: two old shots, a buffer that keeps the beam steady through small dips. */
    public static final long CAPACITY = 2 * SHOT;
    /** Ticks of the beam that one old shot paid for. */
    public static final int SHOT_TICKS = 12;
    /** Joules of one tick of the beam, about 1.33 MW. */
    public static final long BEAM_TICK_JOULES = SHOT / SHOT_TICKS + 1;
    /** Points of damage of one old shot, before research, spread over {@link #SHOT_TICKS} ticks of the beam. */
    public static final int DAMAGE = 50;
    /** Charge that the capacitor needs before the beam starts: a quarter of an old shot, so that it does not flicker. */
    public static final long START = SHOT / 4;

    /** Joules in the capacitor. */
    private long charge;
    /** Ticks of the beam so far, for the renderer and the tests. */
    private int shots;
    /** True while the beam burns, this tick. */
    private boolean firing;
    /** Damage in twelfths that is not dealt yet, so that the beam deals the same damage as the old shots. */
    private int owed;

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

    /** True while the beam burns. */
    public boolean firing() {
        return firing;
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
        long turn = f.time() + id;
        if (foe != 0 && turn % 10 == 0 && !f.foes.valid(foe, pos, proto.reach())) foe = 0;
        if (foe == 0 && turn % 5 == 0) foe = f.foes.find(pos, proto.reach());
        // A beam that burned last tick keeps going while the capacitor holds one tick; a new beam waits for START.
        boolean ready = charge >= (firing ? BEAM_TICK_JOULES : START);
        // While it beams, the power of the beam already keeps the capacitor where it is, so it does not ask for more.
        long want = drainPerTick() + (foe != 0 ? BEAM_TICK_JOULES : charge < CAPACITY ? perTick() : 0);
        demand = want;
        int s = net == null ? 0 : net.satisfaction;
        long got = want * s / FULL;
        charge = Math.min(CAPACITY, charge + got);
        firing = false;
        if (!ready) status = s == 0 ? Status.NO_POWER : Status.LOW_POWER;
        else status = foe == 0 ? Status.IDLE : Status.WORKING;
        if (foe == 0 || !ready || charge < BEAM_TICK_JOULES) {
            owed = 0;
            return;
        }
        charge -= BEAM_TICK_JOULES;
        firing = true;
        shots++;
        // The damage of this tick, with the rest kept for the next ticks.
        owed += DAMAGE * (100 + f.research.damageBonus()) / 100;
        int damage = owed / SHOT_TICKS;
        owed -= damage * SHOT_TICKS;
        f.foes.hit(foe, damage, this);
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
