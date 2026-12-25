package ferroworks.core;

/**
 * The forms of big machines. Players build them out of single blocks and choose the size. Most of them are boxes: casing
 * on the edges, casing, glass or ports on the faces, the control block at the bottom in the middle of the front, and
 * inside what makes them work. The smallest ones are cubes of three blocks with one core, for machines that are that
 * wide in the game this one follows. Furnace banks are two blocks wide, like the stone and steel furnaces they follow, see {@link #JOINED}.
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
    TANK(new Size(3, 3, 3), new Size(15, 15, 15), new Size(5, 5, 5)),
    /** Columns of fuel that stand apart from each other in the lower half. Their control rods hang from the roof. */
    REACTOR(new Size(7, 10, 7), new Size(15, 18, 15), new Size(7, 10, 7)),
    /** A round chimney with a waist, open at the top. Low inside are layers of fins, over a basin. */
    COOLER(new Size(7, 10, 7), new Size(15, 24, 15), new Size(11, 16, 11)),
    /** A vessel with stirrers on top of each other in the middle. The rest is full of what it makes. */
    VESSEL(new Size(5, 5, 5), new Size(5, 11, 5), new Size(5, 7, 5)),
    /** A long belt from the front to the back, with a pair of arms at every second block. */
    LINE(new Size(5, 5, 9), new Size(5, 5, 25), new Size(5, 5, 13)),
    /** Full of battery cells. */
    BANK(new Size(3, 3, 3), new Size(9, 9, 9), new Size(5, 5, 5)),
    /**
     * A furnace or kiln bank of 2 x 2 x 2, the footprint of a stone or steel furnace. There is no inside: the control
     * block is the bottom right of the front, and every other block is casing, glass or a port.
     */
    JOINED(new Size(2, 2, 2)),
    /** An assembly hall of 3 x 3 x 3, the footprint of an assembling machine. Casing around an empty middle. */
    HALL(new Size(3, 3, 3)),
    /**
     * A rocket silo of 5 x 4 x 5, the grand centerpiece of the endgame. Casing, glass or ports on the walls, the control
     * block at the bottom in the middle of the front, and an open launch bay in the middle of the roof, where the rocket
     * stands and from where it rises.
     */
    SILO(new Size(5, 4, 5)),
    /** Cubes with one core. */
    CENTRIFUGE(Cell.ROTOR), OVEN(Cell.HEATER), MIXER(Cell.STIRRER), STUDY(Cell.LENS), MINE(Cell.BIT), WELL(Cell.PLUNGER), BOILER(Cell.FIREBOX), EXCHANGER(Cell.TUBES),
    /** A crankshaft from the front to the back. */
    ENGINE(new Size(3, 3, 5)),
    /**
     * A pumpjack with a walking beam, and the only form that is no box. It comes as one item, see {@link #isWhole}. The
     * control block is the well, with an outlet on both sides. Behind it a post carries the beam, and at the back is the
     * gearbox with the cranks. What the beam and the cranks pass through has to stay free.
     */
    GIANT(new Size(3, 4, 5));

    /** How many small machines a cube is worth, how many machines are joined, and how many engines one with a crankshaft
     *  and pumpjacks a giant one replaces. */
    public static final int CUBE = 4, MEMBERS = 5, ENGINES = 8, GIANTS = 8;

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
        /** Unused leftover of the old joined cubes. Kept so saved fault cells keep their numbers. */
        MEMBER,
        /** Beside a round machine. Anything may stand here. */
        OUTSIDE,
        /** Inner parts. Most of them may be left out, but only full groups count. */
        COIL, TRAY, SHAFT, BLADE, FUEL, ROD, FIN, STIRRER, TRACK, ARM, CELL,
        /** The cores of cubes. A stirrer is one, too. */
        ROTOR, HEATER, LENS, BIT, PLUNGER, FIREBOX, TUBES,
        CRANK,
        /** What stands on the ground, and what is higher. Both come together with the control block. */
        SKID, MAST;

        public boolean inner() {
            return ordinal() > OUTSIDE.ordinal();
        }

        /** Inner parts without which the machine is not complete. */
        public boolean needed() {
            return this == SHAFT || this == TRACK || this == CRANK || this == SKID || this == MAST;
        }
    }

    public final Size least, most;
    /** The size of a control block that was just placed. */
    public final Size first;
    /** What is in the middle of a cube, or null for other forms. */
    public final Cell core;

    /** A form that has only one size. */
    Shape(Size only) {
        this(only, only, only);
    }

    Shape(Cell core) {
        least = most = first = new Size(3, 3, 3);
        this.core = core;
    }

    Shape(Size least, Size most, Size first) {
        this.least = least;
        this.most = most;
        this.first = first;
        core = null;
    }

    /** True for a form that has only one size. */
    public boolean isFixed() {
        return least.equals(most);
    }

    /** True for a machine that is a single item. All its blocks come and go together, and nobody has to join them. */
    public boolean isWhole() {
        return this == GIANT;
    }

    /** Whether a block for this cell comes together with the control block. */
    public boolean brings(Cell cell) {
        return isWhole() && (cell == Cell.WALL || cell == Cell.SKID || cell == Cell.MAST);
    }

    /** Whether the machine is not complete without this inner part. */
    public boolean needs(Cell cell) {
        return cell == core || cell.needed();
    }

    /** True when the front is as wide as the machine is deep. */
    public boolean square() {
        return this == REACTOR || this == COOLER;
    }

    /** The allowed size that is nearest to this one. The width is always odd, because the front has a middle. */
    public Size fit(Size s) {
        if (isFixed()) return least;
        int width = clamp(s.width, least.width, most.width) | 1;
        int height = this == TURBINE ? width : clamp(s.height, least.height, most.height);
        // Fuel fills half of the inside.
        if (this == REACTOR) height &= ~1;
        int depth = square() ? width : clamp(s.depth, least.depth, most.depth);
        // Stations are two blocks long.
        return new Size(width, height, this == LINE ? depth | 1 : depth);
    }

    private static int clamp(int n, int min, int max) {
        return Math.max(min, Math.min(max, n));
    }

    public Cell cell(Size s, int x, int y, int z) {
        if (z == 0 && y == 0 && x == s.width / 2) return Cell.CONTROL;
        if (this == JOINED) return Cell.WALL;
        if (this == SILO && y == s.height - 1 && x > 0 && x < s.width - 1 && z > 0 && z < s.depth - 1) return Cell.OPEN;
        if (this == COOLER) return round(s, x, y, z);
        if (this == GIANT) return giant(x == s.width / 2, y, z);
        int sides = (x == 0 || x == s.width - 1 ? 1 : 0) + (y == 0 || y == s.height - 1 ? 1 : 0) + (z == 0 || z == s.depth - 1 ? 1 : 0);
        if (sides > 1) return Cell.EDGE;
        if (sides == 1) return Cell.WALL;
        if (core != null) return core;
        boolean middle = x == s.width / 2 && (this == TURBINE ? y == s.height / 2 : z == s.depth / 2);
        return switch (this) {
            case FURNACE -> y == 1 || middle ? Cell.OPEN : Cell.COIL;
            case TOWER -> y == 1 || y == s.height - 2 ? Cell.OPEN : Cell.TRAY;
            case TURBINE -> middle ? Cell.SHAFT : z == 1 || z == s.depth - 2 ? Cell.OPEN : Cell.BLADE;
            case REACTOR -> x % 2 != 0 || z % 2 != 0 ? Cell.OPEN : y <= fuel(s) ? Cell.FUEL : y == s.height - 2 ? Cell.ROD : Cell.OPEN;
            case VESSEL -> middle && y > 1 && y < s.height - 2 ? Cell.STIRRER : Cell.OPEN;
            case LINE -> y > 1 ? Cell.OPEN : x == s.width / 2 ? Cell.TRACK : z % 2 == 0 ? Cell.ARM : Cell.OPEN;
            case BANK -> Cell.CELL;
            case ENGINE -> Cell.CRANK;
            default -> Cell.OPEN;
        };
    }

    /** @param middle whether it is in the plane in which the beam swings */
    private static Cell giant(boolean middle, int y, int z) {
        if (y == 0) return z == 0 ? Cell.WALL : middle && (z == 2 || z == 3) ? Cell.MAST : Cell.SKID;
        if (middle) {
            // The post under the bearing, and the gearbox.
            if (z == 2 ? y < 3 : z > 2 && y == 1) return Cell.MAST;
            return z == 1 && y == 1 ? Cell.OUTSIDE : Cell.OPEN;
        }
        // The cranks, and the rods that go up from them.
        return z > 2 ? Cell.OPEN : Cell.OUTSIDE;
    }

    /** How many blocks of fuel stand on each other in a reactor. */
    public static int fuel(Size s) {
        return (s.height - 2) / 2;
    }

    private Cell round(Size s, int x, int y, int z) {
        if (!within(s, x, y, z)) return Cell.OUTSIDE;
        boolean shell = y == 0 || !within(s, x - 1, y, z) || !within(s, x + 1, y, z) || !within(s, x, y, z - 1) || !within(s, x, y, z + 1)
                || !within(s, x, y - 1, z) || y < s.height - 1 && !within(s, x, y + 1, z);
        if (shell) return y > 0 && (x == 0 || z == 0 || x == s.width - 1 || z == s.depth - 1) ? Cell.WALL : Cell.EDGE;
        return y > 1 && y < 2 + s.height / 4 ? Cell.FIN : Cell.OPEN;
    }

    /** Whether a cell is inside of the round form, walls included. */
    private static boolean within(Size s, int x, int y, int z) {
        // Straight at the foot, narrowest at three quarters, and a little wider again at the top.
        double up = Math.max(0, y - 2) / (s.height - 3.0), waist = 0.75;
        double bend = up < waist ? (waist - up) / waist : (up - waist) / (1 - waist) * 0.6;
        double r = s.width / 2.0 * (0.7 + 0.3 * bend * bend), dx = x - s.width / 2, dz = z - s.depth / 2;
        return dx * dx + dz * dz <= r * r;
    }

    /** How many groups of inner parts, such as coils or blades, fit in. Each one only counts when it is full. */
    public int groups(Size s) {
        int across = (s.width - 3) / 2;
        return switch (this) {
            case FURNACE -> s.height - 3;
            case TOWER, VESSEL -> s.height - 4;
            case TURBINE -> s.depth - 4;
            case REACTOR -> across * across;
            case COOLER -> s.height / 4;
            case LINE -> (s.depth - 3) / 2;
            case BANK -> s.height - 2;
            default -> 0;
        };
    }

    /**
     * The group of a cell that holds an inner part that may be left out. Groups are layers, but columns in a reactor and
     * stations in an assembly line.
     */
    public int group(Size s, int x, int y, int z) {
        return switch (this) {
            case REACTOR -> x / 2 - 1 + (z / 2 - 1) * ((s.width - 3) / 2);
            case TURBINE -> z - 2;
            case LINE -> z / 2 - 1;
            case BANK -> y - 1;
            default -> y - 2;
        };
    }

    /**
     * How many small machines the big one is worth. Tanks count blocks of space instead, reactors count blocks of fuel,
     * each as often as it has neighbours and once more, cooling towers count fins, and battery banks count cells.
     *
     * @param full  which groups are full
     * @param parts how many parts these groups have together
     */
    public int units(Size s, boolean[] full, int parts) {
        int n = 0;
        for (boolean b : full) if (b) n++;
        return switch (this) {
            case FURNACE, COOLER, BANK -> parts;
            case VESSEL -> 4 * n;
            case LINE -> 12 * n;
            case TOWER -> n;
            case TURBINE -> (s.width == 9 ? 12 : 6) * n;
            case TANK -> (s.width - 2) * (s.height - 2) * (s.depth - 2);
            case REACTOR -> (n + neighbours(full, (s.width - 3) / 2)) * fuel(s);
            case JOINED -> MEMBERS;
            case HALL -> 18;
            case SILO -> 1;
            case ENGINE -> ENGINES;
            case GIANT -> GIANTS;
            default -> CUBE;
        };
    }

    /** How often a full column stands beside another one, counted from both sides. */
    private static int neighbours(boolean[] full, int across) {
        int n = 0;
        for (int i = 0; i < full.length; i++) {
            if (!full[i]) continue;
            if (i % across > 0 && full[i - 1]) n += 2;
            if (i >= across && full[i - across]) n += 2;
        }
        return n;
    }
}
