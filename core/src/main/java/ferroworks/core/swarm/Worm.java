package ferroworks.core.swarm;

import java.util.random.RandomGenerator;

/** Worms that guard nests. They never move, but spit acid further than anything else. In points, like {@link Species}. */
public enum Worm {
    SMALL(200, 36, 0, 22, 0),
    MEDIUM(500, 48, 5, 26, 0.3),
    BIG(1500, 72, 10, 30, 0.5),
    GIANT(3000, 96, 10, 34, 0.9);

    public static final Worm[] ALL = values();

    public final int health, damage, armour;
    /** In blocks. */
    public final int range;
    /** How dangerous a place has to be, from 0 to 1. */
    private final double from;

    Worm(int health, int damage, int armour, int range, double from) {
        this.health = health;
        this.damage = damage;
        this.armour = armour;
        this.range = range;
        this.from = from;
    }

    /** One for a place that is this dangerous: the strongest that lives there, or the next smaller one. */
    public static Worm pick(double danger, RandomGenerator random) {
        int i = ALL.length - 1;
        while (i > 0 && ALL[i].from > danger) i--;
        return ALL[i > 0 && random.nextBoolean() ? i - 1 : i];
    }

    public double afterArmour(double damage) {
        return Species.afterArmour(damage, armour, 0);
    }
}
