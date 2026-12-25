package ferroworks.core;

/**
 * @param timeMs   craft time at speed 1, in real milliseconds
 * @param fluidIn  fluids that are used up, counted in whole units
 * @param fluidOut fluids that are made
 * @param part     true for parts of other things. Only these can be made with extra items
 * @param chance   how often each of the items in {@code out} is made, in thousandths, or nothing when all are certain
 *                 When they add up to 1000, they are one weighted choice instead: each craft makes exactly one of the items
 */
public record Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out, Stack[] fluidIn, Stack[] fluidOut, boolean part, int[] chance) {
    private static final Stack[] NONE = {};

    public Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out) {
        this(name, category, timeMs, in, out, NONE, NONE);
    }

    public Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out, Stack[] fluidIn, Stack[] fluidOut) {
        this(name, category, timeMs, in, out, fluidIn, fluidOut, false);
    }

    public Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out, Stack[] fluidIn, Stack[] fluidOut, boolean part) {
        this(name, category, timeMs, in, out, fluidIn, fluidOut, part, new int[0]);
    }
}
