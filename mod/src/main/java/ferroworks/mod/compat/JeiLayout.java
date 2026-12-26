package ferroworks.mod.compat;

/**
 * Where the slots of a machine recipe go in JEI. Up to four inputs fit in one row in front of the arrow. Recipes with
 * more inputs, such as the eight parts of the rocket silo, wrap into two rows of up to four, so nothing spills out of
 * the recipe box. This class knows nothing of JEI, so tests can check it on a server.
 */
public final class JeiLayout {
    public static final int CELL = 18, COLUMNS = 4;
    /** Room in front of the arrow, and the whole recipe. */
    public static final int INPUTS_W = COLUMNS * CELL, ARROW = INPUTS_W + 6, OUT = ARROW + 32, WIDTH = OUT + COLUMNS * CELL;
    /** Height of one row of slots with the time and research text under it. */
    public static final int HEIGHT = CELL + 26, TALL = 2 * CELL + 26;

    private JeiLayout() {}

    /** A slot position inside the recipe. */
    public record Slot(int x, int y) {}

    public static boolean wraps(int count) {
        return count > COLUMNS;
    }

    /** Whether a recipe with this many inputs and outputs needs the taller, two-row layout. */
    public static boolean tall(int inputs, int outputs) {
        return wraps(inputs) || wraps(outputs);
    }

    /** The top of a single row of slots: in the middle of the two-row area when the category is tall. */
    private static int singleRow(boolean tall) {
        return tall ? CELL / 2 : 0;
    }

    public static Slot input(int index, int count, boolean tall) {
        if (!wraps(count)) return new Slot(CELL * (COLUMNS - count) + index * CELL, singleRow(tall));
        return new Slot(index % COLUMNS * CELL, index / COLUMNS * CELL);
    }

    public static Slot output(int index, int count, boolean tall) {
        if (!wraps(count)) return new Slot(OUT + index * CELL, singleRow(tall));
        return new Slot(OUT + index % COLUMNS * CELL, index / COLUMNS * CELL);
    }

    /** The top of the recipe arrow. */
    public static int arrowY(boolean tall) {
        return tall ? CELL / 2 + 1 : 1;
    }

    /** The top of the line that tells how long the recipe takes. */
    public static int textY(boolean tall) {
        return (tall ? 2 * CELL : CELL) + 4;
    }
}
