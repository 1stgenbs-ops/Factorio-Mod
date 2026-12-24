package ferroworks.core;

/** Directions. The first four are horizontal and in clockwise order. */
public enum Dir {
    NORTH(0, 0, -1), EAST(1, 0, 0), SOUTH(0, 0, 1), WEST(-1, 0, 0), UP(0, 1, 0), DOWN(0, -1, 0);

    public static final Dir[] ALL = values();
    public final int dx, dy, dz;

    Dir(int dx, int dy, int dz) {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    public boolean horizontal() {
        return ordinal() < 4;
    }

    public Dir opposite() {
        return horizontal() ? ALL[(ordinal() + 2) & 3] : this == UP ? DOWN : UP;
    }

    /** Clockwise seen from above. Vertical directions stay as they are. */
    public Dir right() {
        return horizontal() ? ALL[(ordinal() + 1) & 3] : this;
    }

    public Dir left() {
        return horizontal() ? ALL[(ordinal() + 3) & 3] : this;
    }

    /** Turns a direction given for a machine that faces north into the direction for one that faces {@code facing}. */
    public Dir rotatedBy(Dir facing) {
        return horizontal() ? ALL[(ordinal() + facing.ordinal()) & 3] : this;
    }
}
