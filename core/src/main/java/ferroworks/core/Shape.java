package ferroworks.core;

/**
 * The forms of big machines. Players build them out of single blocks and choose the size. All of them are boxes: casing
 * on the edges, casing, glass or ports on the faces, the control block at the bottom in the middle of the front, and
 * inside what makes them work.
 *
 * <p>Cells are counted from 0: x across the front, y upwards, z from the front to the back.
 */
public enum Shape {
    /** Rings of heating coils around an open middle, above an empty hearth. */
    FURNACE(new Size(5, 5, 5), new Size(5, 9, 5), new Size(5, 9, 5)),
    /** A stack of trays with free space below and above. */
    TOWER(new Size(5, 5, 5), new Size(5, 16, 5), new Size(5, 10, 5)),
    /** A shaft from the front to the back with rings of blades on it. */
    TURBINE(new Size(7, 7, 5), new Size(9, 9, 32), new Size(7, 7, 9)),
    /** Nothing but space. */
    TANK(new Size(3, 3, 3), new Size(15, 15, 15), new Size(5, 5, 5));

    public record Size(int width, int height, int depth) {
        public int volume() {
            return width * height * depth;
        }
    }

    /** What belongs in a cell. */
    public enum Cell {
        /** Casing only. */
        EDGE,
        /** Casing, glass or a port. */
        WALL,
        CONTROL, OPEN,
        /** Inner parts. All but shafts may be left out, but only full layers count. */
        COIL, TRAY, SHAFT, BLADE;

        public boolean inner() {
            return ordinal() > OPEN.ordinal();
        }
    }

    public final Size least, most;
    /** The size of a control block that was just placed. */
    public final Size first;

    Shape(Size least, Size most, Size first) {
        this.least = least;
        this.most = most;
        this.first = first;
    }

    /** The allowed size that is nearest to this one. The width is always odd, because the front has a middle. */
    public Size fit(Size s) {
        int width = clamp(s.width, least.width, most.width) | 1;
        int height = this == TURBINE ? width : clamp(s.height, least.height, most.height);
        return new Size(width, height, clamp(s.depth, least.depth, most.depth));
    }

    private static int clamp(int n, int min, int max) {
        return Math.max(min, Math.min(max, n));
    }

    public Cell cell(Size s, int x, int y, int z) {
        int sides = (x == 0 || x == s.width - 1 ? 1 : 0) + (y == 0 || y == s.height - 1 ? 1 : 0) + (z == 0 || z == s.depth - 1 ? 1 : 0);
        if (z == 0 && y == 0 && x == s.width / 2) return Cell.CONTROL;
        if (sides > 1) return Cell.EDGE;
        if (sides == 1) return Cell.WALL;
        boolean middle = x == s.width / 2 && (this == TURBINE ? y == s.height / 2 : z == s.depth / 2);
        return switch (this) {
            case FURNACE -> y == 1 || middle ? Cell.OPEN : Cell.COIL;
            case TOWER -> y == 1 || y == s.height - 2 ? Cell.OPEN : Cell.TRAY;
            case TURBINE -> middle ? Cell.SHAFT : z == 1 || z == s.depth - 2 ? Cell.OPEN : Cell.BLADE;
            case TANK -> Cell.OPEN;
        };
    }

    /** How many layers of coils, trays or blades fit in. */
    public int layers(Size s) {
        return switch (this) {
            case FURNACE -> s.height - 3;
            case TOWER -> s.height - 4;
            case TURBINE -> s.depth - 4;
            case TANK -> 0;
        };
    }

    /** The layer of a cell that holds a coil, a tray or a blade. */
    public int layer(int y, int z) {
        return (this == TURBINE ? z : y) - 2;
    }

    /** How many parts one layer needs. */
    public int layerParts(Size s) {
        return switch (this) {
            case FURNACE -> 8;
            case TOWER -> 9;
            case TURBINE -> (s.width - 2) * (s.height - 2) - 1;
            case TANK -> 0;
        };
    }

    /** How many small machines the big one is worth, or how many blocks of space a tank has. */
    public int units(Size s, int fullLayers) {
        return switch (this) {
            case FURNACE -> 8 * fullLayers;
            case TOWER -> fullLayers;
            case TURBINE -> (s.width == 9 ? 12 : 6) * fullLayers;
            case TANK -> (s.width - 2) * (s.height - 2) * (s.depth - 2);
        };
    }
}
