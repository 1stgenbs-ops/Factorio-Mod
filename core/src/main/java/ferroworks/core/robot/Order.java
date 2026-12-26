package ferroworks.core.robot;

/**
 * Something that construction robots shall do to one block. The factory knows only what has to be brought there; what
 * is done with it is up to {@link Site}.
 */
public final class Order {
    public enum Kind {
        /** Put a block here. */
        BUILD,
        /** Take the block away, with everything in it. */
        REMOVE,
        /** Put another kind of block in the place of this one, and take the old one away. */
        UPGRADE,
        /** Put something into the machine here. */
        FILL
    }

    public final Kind kind;
    public final long pos;
    /** What a robot has to bring. For {@link Kind#REMOVE} the item of the block, and nothing has to be brought. */
    public final int item, count;
    /** Whatever the site needs to know about it. */
    public final byte[] plan;
    /** The robot that is on its way, or null. */
    Robot robot;
    /** Tick at which it is worth trying again. */
    long retry;

    public Order(Kind kind, long pos, int item, int count, byte[] plan) {
        this.kind = kind;
        this.pos = pos;
        this.item = item;
        this.count = count;
        this.plan = plan;
    }

    boolean brings() {
        return kind != Kind.REMOVE;
    }

    public boolean taken() {
        return robot != null;
    }

    /** True when somebody may begin with it. */
    public boolean open(long now) {
        return robot == null && retry <= now;
    }

    /** Nobody begins with it before this tick, because someone outside of the fleet is at it. */
    public void hold(long until) {
        retry = until;
    }
}
