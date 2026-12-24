package ferroworks.core;

import java.util.List;

/**
 * The fixed numbers of one machine type. Every machine is exactly one block. Which fields matter depends on the kind.
 *
 * @param watts     power use, or power output for generators
 * @param drain     power use while idle
 * @param burner    true when the machine burns fuel instead of using electricity
 * @param speed     belts: units per tick. Crafters, drills and labs: thousandths. Inserters: cycle units per tick.
 *                  Ports: thousandths of an item per tick
 * @param reach     inserter arm length, wire reach (in quarter blocks), underground gap, or drill border
 * @param supply    pole supply area width, chest slots, how many machines a control block needs, or 1 for output blocks
 * @param category  recipe category for crafters
 * @param pollution per minute, in thousandths
 * @param health    what enemies have to take away before it breaks
 * @param ports     openings for the fluids of recipes
 */
public record Proto(String name, Kind kind, int watts, int drain, boolean burner,
                    int speed, int reach, int supply, String category, int pollution, int health, Ports ports) {

    /**
     * Where the fluids of a crafter go in and out, given for one that faces north. Water uses the last way in, the
     * other fluids of a recipe take theirs in order.
     */
    public record Ports(List<Dir> in, List<Dir> out) {
        public static final Ports NONE = new Ports(List.of(), List.of());

        public int size() {
            return in.size() + out.size();
        }
    }

    public enum Kind {
        BELT, UNDERGROUND, SPLITTER, INSERTER, CHEST, CRAFTER, FURNACE, DRILL, LAB, POLE, FRAME,
        PIPE, PUMP, BOILER, ENGINE, TURRET, WALL, TUNNEL, TANK, PUMPJACK, COUPLER, PORT
    }

    private Proto(String name, Kind kind, int watts, int drain, boolean burner, int speed, int reach, int supply, String category, int pollution) {
        this(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, 200, Ports.NONE);
    }

    public Proto health(int health) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, ports);
    }

    public Proto ports(List<Dir> in, List<Dir> out) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, new Ports(in, out));
    }

    public static Proto belt(String name, int speed) {
        return new Proto(name, Kind.BELT, 0, 0, false, speed, 0, 0, "", 0);
    }

    public static Proto underground(String name, int speed, int gap) {
        return new Proto(name, Kind.UNDERGROUND, 0, 0, false, speed, gap, 0, "", 0);
    }

    public static Proto splitter(String name, int speed) {
        return new Proto(name, Kind.SPLITTER, 0, 0, false, speed, 0, 0, "", 0);
    }

    /** @param speed cycle units per tick, see {@link ferroworks.core.node.Inserter#CYCLE} */
    public static Proto inserter(String name, int speed, int reach, int watts, int drain, boolean burner) {
        return new Proto(name, Kind.INSERTER, watts, drain, burner, speed, reach, 0, "", 0);
    }

    public static Proto chest(String name, int slots) {
        return new Proto(name, Kind.CHEST, 0, 0, false, 0, 0, slots, "", 0);
    }

    public static Proto crafter(String name, int speed, int watts, boolean burner, String category, int pollution) {
        return new Proto(name, Kind.CRAFTER, watts, burner ? 0 : watts / 30, burner, speed, 0, 0, category, pollution);
    }

    public static Proto furnace(String name, int speed, int watts, boolean burner, int pollution) {
        return new Proto(name, Kind.FURNACE, watts, burner ? 0 : watts / 30, burner, speed, 0, 0,
                "smelting", pollution);
    }

    /** @param border blocks mined around the one below, on every side */
    public static Proto drill(String name, int speed, int border, int watts, boolean burner, int pollution) {
        return new Proto(name, Kind.DRILL, watts, 0, burner, speed, border, 0, "", pollution);
    }

    public static Proto lab(String name, int speed, int watts) {
        return new Proto(name, Kind.LAB, watts, watts / 30, false, speed, 0, 0, "", 0);
    }

    public static Proto pole(String name, int reachQuarters, int supply) {
        return new Proto(name, Kind.POLE, 0, 0, false, 0, reachQuarters, supply, "", 0);
    }

    /** The control block of a larger machine, see {@link Halls}. Its speed and power come from the machines around it. */
    public static Proto control(String name, String category) {
        return new Proto(name, Kind.CRAFTER, 0, 0, false, 0, 0, Halls.MACHINES, category, 0);
    }

    public static Proto frame(String name) {
        return new Proto(name, Kind.FRAME, 0, 0, false, 0, 0, 0, "", 0);
    }

    /**
     * An input or output block of a larger machine.
     *
     * @param speed thousandths of an item per tick
     */
    public static Proto port(String name, boolean gives, int speed) {
        return new Proto(name, Kind.PORT, 0, 0, false, speed, 0, gives ? 1 : 0, "", 0);
    }

    /**
     * @param ticks between two shots
     * @param range in blocks
     */
    public static Proto turret(String name, int ticks, int range) {
        return new Proto(name, Kind.TURRET, 0, 0, false, ticks, range, 0, "", 0);
    }

    public static Proto wall(String name) {
        return new Proto(name, Kind.WALL, 0, 0, false, 0, 0, 0, "", 0);
    }

    /** True for what enemies walk over. */
    public boolean isFlat() {
        return kind == Kind.BELT || kind == Kind.UNDERGROUND || kind == Kind.SPLITTER;
    }

    public boolean isControl() {
        return kind == Kind.CRAFTER && supply > 0;
    }

    /** An underground pipe. @param reach blocks to the other end */
    public static Proto tunnel(String name, int reach) {
        return new Proto(name, Kind.TUNNEL, 0, 0, false, 0, reach, 0, "", 0);
    }

    /** @param units how much fluid fits in */
    public static Proto tank(String name, int units) {
        return new Proto(name, Kind.TANK, 0, 0, false, 0, 0, units, "", 0);
    }

    public static Proto pumpjack(String name, int speed, int watts, int pollution) {
        return new Proto(name, Kind.PUMPJACK, watts, 0, false, speed, 0, 0, "", pollution);
    }

    /** @param watts most power that passes through it */
    public static Proto coupler(String name, int watts) {
        return new Proto(name, Kind.COUPLER, watts, 0, false, 0, 0, 0, "", 0);
    }

    /** The openings of pipes, pumps, boilers and engines are in {@link ferroworks.core.fluid.FluidNode}. */
    public static Proto fluid(String name, Kind kind, int watts, boolean burner, int pollution) {
        return new Proto(name, kind, watts, 0, burner, 0, 0, 0, "", pollution);
    }
}
