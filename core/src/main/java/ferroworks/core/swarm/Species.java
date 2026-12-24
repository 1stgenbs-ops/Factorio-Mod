package ferroworks.core.swarm;

import java.util.random.RandomGenerator;

/** The kinds of enemies. Health, damage and armour are in points, five of which are one of Minecraft's. */
public enum Species {
    SMALL(15, 7, 0, 0, 4, 12, new double[][]{{0, 0.3}, {0.6, 0}}),
    MEDIUM(75, 15, 4, 10, 20, 12, new double[][]{{0.2, 0}, {0.6, 0.3}, {0.7, 0.1}}),
    BIG(375, 30, 8, 10, 80, 12, new double[][]{{0.5, 0}, {1, 0.4}}),
    GIANT(3000, 90, 12, 10, 400, 17, new double[][]{{0.9, 0}, {1, 0.3}});

    public static final Species[] ALL = values();
    /** Points in one of Minecraft's health points. */
    public static final int POINTS = 5;

    public final int health, damage;
    /** Taken off every hit, first the fixed part and then the percentage. */
    public final int armour, resists;
    /** Pollution that a nest uses up to send one. */
    public final int cost;
    public final int attackTicks;
    /** How often it hatches at which evolution: corners of a line. */
    private final double[][] weights;

    Species(int health, int damage, int armour, int resists, int cost, int attackTicks, double[][] weights) {
        this.health = health;
        this.damage = damage;
        this.armour = armour;
        this.resists = resists;
        this.cost = cost;
        this.attackTicks = attackTicks;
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

    public static Species pick(double evolution, RandomGenerator random) {
        double sum = 0;
        for (Species s : ALL) sum += s.weight(evolution);
        double r = random.nextDouble() * sum;
        for (Species s : ALL) if ((r -= s.weight(evolution)) < 0) return s;
        return SMALL;
    }

    /** What is left of a hit, in points. Armour never stops a hit completely. */
    public double afterArmour(double damage) {
        double left = damage - armour;
        if (left < 1) left = 1 / (armour - damage + 2);
        return Math.min(damage, left) * (100 - resists) / 100;
    }
}
