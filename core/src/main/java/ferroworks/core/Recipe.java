package ferroworks.core;

/**
 * @param timeMs   craft time at speed 1, in real milliseconds
 * @param fluidIn  fluids that are used up, counted in whole units
 * @param fluidOut fluids that are made
 */
public record Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out, Stack[] fluidIn, Stack[] fluidOut) {
    private static final Stack[] NONE = {};

    public Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out) {
        this(name, category, timeMs, in, out, NONE, NONE);
    }
}
