package ferroworks.core.swarm;

import java.util.random.RandomGenerator;

/**
 * The kinds of enemies that walk. Health, damage and armour are in points, five of which are one of Minecraft's.
 * Saved by number, so new ones go at the end.
 */
public enum Species {
    SMALL(15, 7, 0, 0, 4, 12, 0, new double[][]{{0, 0.3}, {0.6, 0}}),
    MEDIUM(75, 15, 4, 10, 20, 12, 0, new double[][]{{0.2, 0}, {0.6, 0.3}, {0.7, 0.1}}),
    BIG(375, 30, 8, 10, 80, 12, 0, new double[][]{{0.5, 0}, {1, 0.4}}),
    GIANT(3000, 90, 12, 10, 400, 17, 0, new double[][]{{0.9, 0}, {1, 0.3}}),
    SMALL_SPITTER(10, 12, 0, 0, 4, 33, 13, new double[][]{{0.25, 0}, {0.5, 0.3}, {0.7, 0}}),
    MEDIUM_SPITTER(50, 24, 0, 0, 12, 33, 14, new double[][]{{0.4, 0}, {0.7, 0.3}, {0.9, 0.1}}),
    BIG_SPITTER(200, 36, 0, 0, 30, 33, 15, new double[][]{{0.5, 0}, {1, 0.4}}),
    GIANT_SPITTER(1500, 60, 0, 0, 200, 33, 16, new double[][]{{0.9, 0}, {1, 0.3}});

    public static final Species[] ALL = values();
    /** Points in one of Minecraft's health points. */
    public static final int POINTS = 5;

    public final int health, damage;
    /** Taken off every hit, first the fixed part and then the percentage. */
    public final int armour, resists;
    /** Pollution that a nest uses up to send one. */
    public final int cost;
    public final int attackTicks;
    /** Blocks that it spits acid, or 0 for one that bites. */
    public final int range;
    /** How often it hatches at which evolution: corners of a line. */
    private final double[][] weights;

    Species(int health, int damage, int armour, int resists, int cost, int attackTicks, int range, double[][] weights) {
        this.health = health;
        this.damage = damage;
        this.armour = armour;
        this.resists = resists;
        this.cost = cost;
        this.attackTicks = attackTicks;
        this.range = range;
        this.weights = weights;
    }

    double weight(double evolution) {
        double[] last = weights[0];
        for (double[] w : weights) {
            if (evolution < w[0]) return w == last ? w[1] : last[1] + (w[1] - last[1]) * (evolution - last[0]) / (w[0] - last[0]);
            last = w;
        }
        return last[1];
    }

    public boolean spits() {
        return range > 0;
    }

    /** From 0 to 3, the same for one that bites and one that spits. */
    public int size() {
        return ordinal() % 4;
    }

    /** Every third one spits, as soon as there are any that do. */
    public static Species pick(double evolution, RandomGenerator random) {
        boolean spits = random.nextInt(3) == 0;
        double sum = 0;
        for (Species s : ALL) if (s.spits() == spits) sum += s.weight(evolution);
        double r = random.nextDouble() * sum;
        for (Species s : ALL) if (s.spits() == spits && (r -= s.weight(evolution)) < 0) return s;
        return SMALL;
    }

    /** What is left of a hit, in points. Armour never stops a hit completely. */
    public double afterArmour(double damage) {
        return afterArmour(damage, armour, resists);
    }

    static double afterArmour(double damage, int armour, int resists) {
        double left = damage - armour;
        if (left < 1) left = 1 / (armour - damage + 2);
        return Math.min(damage, left) * (100 - resists) / 100;
    }
}
