package ferroworks.core;

/**
 * @param timeMs   craft time at speed 1, in real milliseconds
 * @param fluidIn  fluids that are used up, counted in whole units
 * @param fluidOut fluids that are made
 * @param part     true for parts of other things. Only these can be made with extra items
 */
public record Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out, Stack[] fluidIn, Stack[] fluidOut, boolean part) {
    private static final Stack[] NONE = {};

    public Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out) {
        this(name, category, timeMs, in, out, NONE, NONE);
    }

    public Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out, Stack[] fluidIn, Stack[] fluidOut) {
        this(name, category, timeMs, in, out, fluidIn, fluidOut, false);
    }
}
