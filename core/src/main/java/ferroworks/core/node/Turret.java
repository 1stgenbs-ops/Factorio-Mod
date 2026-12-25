package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * Shoots at enemies by itself, as long as it has magazines. Laser turrets and flamethrower turrets are turrets too, see
 * {@link LaserTurret} and {@link FlameTurret}; they are told apart by the category of their type.
 */
public class Turret extends Machine {
    /** The category of a laser turret, which shoots with power from the electric network. */
    public static final String LASER = "laser";
    /** The category of a flamethrower turret, which burns oil from a pipe. */
    public static final String FLAME = "flame";

    /** Shots in one magazine. */
    public static final int ROUNDS = 10;
    /** Inserters stop here; players can put in more. */
    private static final int WANTED = 10;
    /** Ticks between two looks for an enemy, and between two checks that it is still in sight. */
    private static final int SEARCH = 5, CHECK = 10;

    private final Factory f;
    public int item, count;
    /** Shots left in the opened magazine, and the damage of each. */
    private int rounds, power;
    protected int foe, wait;

    public Turret(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
    }

    /** The enemy it is shooting at, or 0. */
    public int foe() {
        return foe;
    }

    public int rounds() {
        return rounds;
    }

    /** True for a turret that takes magazines. */
    public boolean usesAmmo() {
        return true;
    }

    @Override
    public int accepts(int id) {
        if (!usesAmmo()) return 0;
        return f.catalog.ammo(id) == 0 || count > 0 && item != id ? 0 : Math.max(0, WANTED - count);
    }

    @Override
    public void insert(int id, int n) {
        set(id, count + n);
    }

    /** Direct access for the machine screen. */
    public void set(int id, int n) {
        item = n == 0 ? 0 : id;
        count = n;
        changed();
    }

    @Override
    public void tick(Factory f) {
        if (wait > 0) wait--;
        if (rounds == 0 && count == 0) {
            foe = 0;
            status = Status.NO_AMMO;
            return;
        }
        long turn = f.time() + id;
        if (foe != 0 && turn % CHECK == 0 && !f.foes.valid(foe, pos, proto.reach())) foe = 0;
        if (foe == 0 && turn % SEARCH == 0) foe = f.foes.find(pos, proto.reach());
        status = foe == 0 ? Status.IDLE : Status.WORKING;
        if (foe == 0 || wait > 0) return;
        if (rounds == 0) {
            rounds = ROUNDS;
            power = f.catalog.ammo(item);
            set(item, count - 1);
        }
        rounds--;
        wait = proto.speed();
        f.foes.hit(foe, power * (100 + f.research.damageBonus()) / 100, this);
    }

    /** The enemy is dead, so that the next one can be found at once. */
    public void lost() {
        foe = 0;
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        if (count > 0) sink.accept(item, count);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        saveItem(f, out, item);
        out.writeInt(count);
        out.writeInt(rounds);
        out.writeInt(power);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        // Before format 11 turrets were no machines and saved nothing of one.
        if (version >= 11) super.load(f, in, version);
        item = loadItem(f, in);
        count = in.readInt();
        rounds = in.readInt();
        power = in.readInt();
    }
}
