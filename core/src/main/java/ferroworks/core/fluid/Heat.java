package ferroworks.core.fluid;

/**
 * Heat runs through heat pipes the way a fluid runs through pipes: all pipes that touch share it at one level. Its
 * amount is counted in kilojoules above {@link #COLD} degrees, and a full pipe is at {@link #MOST} degrees.
 */
public final class Heat {
    private Heat() {}

    /** Name of the fluid that stands for heat. */
    public static final String NAME = "heat";
    public static final int COLD = 15, MOST = 1000;
    /** Water boils to superheated steam from here on. */
    public static final int BOILING = 500;
    /** What a heat pipe or heat exchanger holds at {@link #MOST} degrees. It takes a megajoule per degree. */
    public static final long PIPE = 1000 * (MOST - COLD);
    /** Joules in a thousandth of a unit of superheated steam: from 15 to 500 degrees, at 0.2 kJ per degree and unit. */
    public static final long JOULES_PER_MILLI = 97;

    /** The temperature of connected heat pipes. */
    public static int degrees(Segment s) {
        return COLD + (int) (s.amount * (MOST - COLD) / s.capacity);
    }

    /** Kilojoules that can be taken out before the pipes are too cold to boil water. */
    static long above(Segment s) {
        return Math.max(0, s.amount - s.capacity * (BOILING - COLD) / (MOST - COLD));
    }
}
