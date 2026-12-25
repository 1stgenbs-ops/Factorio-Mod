package ferroworks.core;

import ferroworks.core.robot.LogisticChest;

import java.util.List;

/**
 * The fixed numbers of one machine type. A machine is one block, except for those that consist of many, see
 * {@link Shape}. Which fields matter depends on the kind.
 *
 * @param watts     power use, or power output for generators
 * @param drain     power use while idle
 * @param burner    true when the machine burns fuel instead of using electricity
 * @param speed     belts: units per tick. Crafters, drills and labs: thousandths. Inserters: cycle units per tick.
 *                  Ports: thousandths of an item per tick. Beacons: how much of its cards one passes on, in thousandths
 * @param reach     inserter arm length, wire reach (in quarter blocks), underground gap, drill border, or how many
 *                  blocks away the machines around a beacon can be
 * @param supply    pole supply area width, chest slots, how many machines a control block needs, how many items an
 *                  inserter carries, kilojoules in a battery, or 1 for output blocks
 * @param category  recipe category for crafters, or what a part of a big machine is, see {@link Shape.Cell}
 * @param pollution per minute, in thousandths
 * @param health    what enemies have to take away before it breaks
 * @param ports     openings for the fluids of recipes
 * @param slots     how many upgrade cards fit in
 * @param shape     for the control block of a big machine: its form. All other numbers are then for one of the small
 *                  machines that it replaces. Otherwise null
 */
public record Proto(String name, Kind kind, int watts, int drain, boolean burner,
                    int speed, int reach, int supply, String category, int pollution, int health, Ports ports,
                    int slots, Shape shape) {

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
        PIPE, PUMP, BOILER, ENGINE, TURRET, WALL, TUNNEL, TANK, PUMPJACK, COUPLER, PORT,
        /** Walls and inner parts of big machines, and the two of them that are no {@link #CRAFTER} or {@link #FURNACE}. */
        CASING, GLASS, INNER, TURBINE, VAT,
        REACTOR, COOLER, HEAT_PIPE, EXCHANGER,
        SOLAR, BATTERY, MOVER, BEACON, ROBOPORT,
        /** Constant, arithmetic and decider combinators of the circuit network. */
        COMBINATOR,
        /** Rails, train stops and rail signals. */
        RAIL, TRAIN_STOP, RAIL_SIGNAL,
        /** Rolling stock, which is no block but stands on rails. */
        LOCOMOTIVE, CARGO_WAGON, FLUID_WAGON,
        /** The control block of a rocket silo. */
        ROCKET_SILO
    }

    private Proto(String name, Kind kind, int watts, int drain, boolean burner, int speed, int reach, int supply, String category, int pollution) {
        this(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, 200, Ports.NONE, 0, null);
    }

    public Proto health(int health) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, ports, slots, shape);
    }

    public Proto ports(List<Dir> in, List<Dir> out) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, new Ports(in, out), slots, shape);
    }

    public Proto slots(int slots) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, ports, slots, shape);
    }

    /** Gives it another category, such as the kind of a turret. */
    public Proto category(String category) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, ports, slots, shape);
    }

    /** Sets how much power it uses while it works and while it waits. */
    public Proto power(int watts, int drain) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, ports, slots, shape);
    }

    /** Makes it the control block of a big machine. */
    public Proto shape(Shape shape) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, supply, category, pollution, health, ports, slots, shape);
    }

    /** Makes an inserter carry this many items at once. */
    public Proto hand(int items) {
        return new Proto(name, kind, watts, drain, burner, speed, reach, items, category, pollution, health, ports, slots, shape);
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

    /** The control block of an assembly hall: a 3 x 3 x 3 casing multiblock worth 18 assemblers. */
    public static Proto control(String name, String category) {
        return new Proto(name, Kind.CRAFTER, 75_000, 75_000 / 30, false, 500, 0, Halls.MACHINES, category, 4_000).shape(Shape.HALL);
    }

    public static Proto frame(String name) {
        return new Proto(name, Kind.FRAME, 0, 0, false, 0, 0, 0, "", 0);
    }

    /** An input or output block of a larger machine. */
    public static Proto port(String name, boolean gives) {
        return new Proto(name, Kind.PORT, 0, 0, false, 0, 0, gives ? 1 : 0, "", 0);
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

    /** True when it can take the place of the other one and go on with its work: another machine of the same kind, such as a faster belt. */
    public boolean replaces(Proto o) {
        if (kind != o.kind || name.equals(o.name) || isControl() || o.isControl()) return false;
        return switch (kind) {
            case BELT, UNDERGROUND, SPLITTER, INSERTER, DRILL, POLE -> true;
            case CRAFTER, FURNACE -> category.equals(o.category);
            case CHEST -> supply >= o.supply;
            default -> false;
        };
    }

    /** True for what enemies walk over. */
    public boolean isFlat() {
        return kind == Kind.BELT || kind == Kind.UNDERGROUND || kind == Kind.SPLITTER;
    }

    /** True for the control block of an assembly hall. */
    public boolean isHall() {
        return shape == Shape.HALL;
    }

    /** True for the control block of any larger machine. */
    public boolean isControl() {
        return isHall() || shape != null;
    }

    /** A wall block of big machines. */
    public static Proto casing(String name, boolean glass) {
        return new Proto(name, glass ? Kind.GLASS : Kind.CASING, 0, 0, false, 0, 0, 0, "", 0);
    }

    private static final String SHIELD = "shield";

    /** Casing for reactors, which holds radiation back. */
    public static Proto shield(String name) {
        return new Proto(name, Kind.CASING, 0, 0, false, 0, 0, 0, SHIELD, 0);
    }

    public boolean isShield() {
        return category.equals(SHIELD);
    }

    /** Something that belongs inside of a big machine. */
    public static Proto inner(String name, Shape.Cell cell) {
        return new Proto(name, Kind.INNER, 0, 0, false, 0, 0, 0, cell.name(), 0);
    }

    private static final String BROUGHT = "brought";

    /** An output block that comes together with its machine, see {@link Shape#isWhole}. */
    public static Proto outlet(String name) {
        return new Proto(name, Kind.PORT, 0, 0, false, 0, 0, 1, BROUGHT, 0);
    }

    /** True for a block that comes together with a control block. There is no item for it. */
    public boolean isBrought() {
        return category.equals(BROUGHT) || kind == Kind.INNER && (category.equals(Shape.Cell.SKID.name()) || category.equals(Shape.Cell.MAST.name()));
    }

    /** @param watts that one of the turbines it replaces can make */
    public static Proto turbine(String name, int watts) {
        return new Proto(name, Kind.TURBINE, watts, 0, false, 0, 0, 0, "", 0).shape(Shape.TURBINE);
    }

    /** @param watts of heat from each block of fuel, without neighbours */
    public static Proto reactor(String name, int watts) {
        return new Proto(name, Kind.REACTOR, watts, 0, false, 0, 0, 0, "", 0).shape(Shape.REACTOR);
    }

    /** @param units of steam that each fin cools in a second */
    public static Proto cooler(String name, int units) {
        return new Proto(name, Kind.COOLER, 0, 0, false, units, 0, 0, "", 0).shape(Shape.COOLER);
    }

    /** @param units how much fluid fits in each block of space */
    public static Proto vat(String name, int units) {
        return new Proto(name, Kind.VAT, 0, 0, false, 0, 0, units, "", 0).shape(Shape.TANK);
    }

    /** @param watts in full sunlight */
    public static Proto solar(String name, int watts) {
        return new Proto(name, Kind.SOLAR, watts, 0, false, 0, 0, 0, "", 0);
    }

    /**
     * @param watts      most power that goes in or out
     * @param kilojoules how much fits in
     */
    public static Proto battery(String name, int watts, int kilojoules) {
        return new Proto(name, Kind.BATTERY, watts, 0, false, 0, 0, kilojoules, "", 0);
    }

    /** A pump between two pipes. @param units of fluid that it moves in a second */
    public static Proto mover(String name, int units, int watts) {
        return new Proto(name, Kind.MOVER, watts, watts / 30, false, units, 0, 0, "", 0);
    }

    /**
     * @param strength how much of its cards it passes on when it is alone, in thousandths
     * @param reach    how many blocks away machines can be, on every side
     */
    public static Proto beacon(String name, int strength, int reach, int watts) {
        return new Proto(name, Kind.BEACON, watts, 0, false, strength, reach, 0, "", 0);
    }

    /** A chest for robots. */
    public static Proto chest(String name, int slots, LogisticChest.Role role) {
        return new Proto(name, Kind.CHEST, 0, 0, false, 0, 0, slots, role.category(), 0);
    }

    /**
     * @param logistic how many blocks away chests can be, on every side
     * @param building the same for what construction robots work on
     * @param watts    most power that it takes in
     */
    public static Proto roboport(String name, int logistic, int building, int watts) {
        return new Proto(name, Kind.ROBOPORT, watts, 0, false, 0, logistic, building, "", 0);
    }

    /** False for cards that do not work in this machine. Extra items would be too good to share. */
    public boolean takes(Card card) {
        return slots > 0 && (kind != Kind.BEACON || card.extra() == 0);
    }

    /** A combinator of the circuit network. The kind is in the category: empty for a constant combinator. */
    public static Proto combinator(String name, String kind) {
        return new Proto(name, Kind.COMBINATOR, 0, 0, false, 0, 0, 0, kind, 0);
    }

    /** A rail, a train stop or a rail signal. */
    public static Proto railway(String name, Kind kind) {
        return new Proto(name, kind, 0, 0, false, 0, 0, 0, "", 0);
    }

    /**
     * A locomotive, cargo wagon or fluid wagon.
     *
     * @param slots cargo wagon: how many stacks fit in. Fluid wagon: how much fluid fits in, in units
     */
    public static Proto rolling(String name, Kind kind, int slots) {
        return new Proto(name, kind, 0, 0, kind == Kind.LOCOMOTIVE, 0, 0, slots, "", 0);
    }

    /**
     * The control block of a rocket silo.
     *
     * @param watts power use while it builds rocket parts or prepares a launch
     */
    public static Proto rocketSilo(String name, int watts) {
        return new Proto(name, Kind.ROCKET_SILO, watts, watts / 40, false, 0, 0, 0, "", 0).shape(Shape.SILO);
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
