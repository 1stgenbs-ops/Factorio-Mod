package ferroworks.core;

/**
 * The fixed numbers of one machine type. Which fields matter depends on the kind.
 *
 * @param w         width in blocks, left to right when seen from behind
 * @param d         depth in blocks, front to back
 * @param h         height in blocks
 * @param watts     power use, or power output for generators
 * @param drain     power use while idle
 * @param burner    true when the machine burns fuel instead of using electricity
 * @param speed     belts: units per tick. Crafters and drills: thousandths. Inserters: cycle units per tick
 * @param reach     inserter arm length, wire reach (in quarter blocks), underground gap, or drill border
 * @param supply    pole supply area width, or chest slots
 * @param category  recipe category for crafters
 * @param pollution per minute, in thousandths
 */
public record Proto(String name, Kind kind, int w, int d, int h, int watts, int drain, boolean burner,
                    int speed, int reach, int supply, String category, int pollution) {

    public enum Kind {
        BELT, UNDERGROUND, SPLITTER, INSERTER, CHEST, CRAFTER, FURNACE, DRILL, POLE,
        PIPE, PUMP, BOILER, ENGINE
    }

    public static Proto belt(String name, int speed) {
        return new Proto(name, Kind.BELT, 1, 1, 1, 0, 0, false, speed, 0, 0, "", 0);
    }

    public static Proto underground(String name, int speed, int gap) {
        return new Proto(name, Kind.UNDERGROUND, 1, 1, 1, 0, 0, false, speed, gap, 0, "", 0);
    }

    public static Proto splitter(String name, int speed) {
        return new Proto(name, Kind.SPLITTER, 2, 1, 1, 0, 0, false, speed, 0, 0, "", 0);
    }

    /** @param speed cycle units per tick, see {@link ferroworks.core.node.Inserter#CYCLE} */
    public static Proto inserter(String name, int speed, int reach, int watts, int drain, boolean burner) {
        return new Proto(name, Kind.INSERTER, 1, 1, 1, watts, drain, burner, speed, reach, 0, "", 0);
    }

    public static Proto chest(String name, int slots) {
        return new Proto(name, Kind.CHEST, 1, 1, 1, 0, 0, false, 0, 0, slots, "", 0);
    }

    public static Proto crafter(String name, int size, int h, int speed, int watts, String category, int pollution) {
        return new Proto(name, Kind.CRAFTER, size, size, h, watts, watts / 30, false, speed, 0, 0, category, pollution);
    }

    public static Proto furnace(String name, int size, int h, int speed, int watts, boolean burner, int pollution) {
        return new Proto(name, Kind.FURNACE, size, size, h, watts, burner ? 0 : watts / 30, burner, speed, 0, 0,
                "smelting", pollution);
    }

    /** @param border blocks mined beyond the edge of the machine on every side */
    public static Proto drill(String name, int size, int h, int speed, int border, int watts, boolean burner, int pollution) {
        return new Proto(name, Kind.DRILL, size, size, h, watts, 0, burner, speed, border, 0, "", pollution);
    }

    public static Proto pole(String name, int size, int h, int reachQuarters, int supply) {
        return new Proto(name, Kind.POLE, size, size, h, 0, 0, false, 0, reachQuarters, supply, "", 0);
    }

    /** Fluid parts have one fixed layout per kind, see {@link ferroworks.core.fluid.FluidNode}. */
    public static Proto fluid(String name, Kind kind, int w, int d, int h, int watts, boolean burner, int pollution) {
        return new Proto(name, kind, w, d, h, watts, 0, burner, 0, 0, 0, "", pollution);
    }
}
