package ferroworks.core.robot;

import ferroworks.core.Stack;

import java.util.ArrayList;
import java.util.List;

/** One robot in the air. Those that rest in a roboport are only items. */
public final class Robot {
    /** Joules in a full battery, for each block of way, and for each tick in the air. */
    public static final int BATTERY = 1_500_000, MOVE = 5_000, HOLD = 150;

    /** What it does at the end of its way. */
    enum Step {
        /** Nothing. It can get something to do at any time. */
        HOME,
        /** Fetch items. */
        SOURCE,
        /** Put items down. */
        TARGET,
        /** Carry out an order. */
        SITE,
        /** Mend a machine. */
        REPAIR
    }

    /** How far it is with that. */
    enum Stage {
        /** On its way there. */
        FLYING,
        /** On its way to a roboport, to get there later with a full battery. */
        TO_PORT, WAITING, CHARGING,
        /** Going down into a roboport. */
        DOCKING,
        /** Nothing is possible at the moment. */
        HOVERING
    }

    public final long id;
    /** The item that it is. */
    public final int kind;
    /** True for construction robots. */
    public final boolean builder;
    Step step = Step.HOME;
    Stage stage = Stage.HOVERING;
    Flight flight;
    /** Tick at which something has to be done with it. */
    long due;
    int energy = BATTERY;
    /** Joules that the current flight has cost. */
    private int spent;
    /** The roboport it belongs to: the last one it came from or goes to. */
    long port;
    /** Which charging pad it has. */
    int pad;
    /** Machines to fetch from, to bring to and to mend, or 0. */
    long from, to, mend;
    /** What it fetches or brings. */
    int item, count;
    /** Points of repair that it carries. */
    int kit;
    final List<Stack> cargo = new ArrayList<>(1);
    final List<Order> sites = new ArrayList<>(1);

    Robot(long id, int kind, boolean builder) {
        this.id = id;
        this.kind = kind;
        this.builder = builder;
    }

    public Flight flight() {
        return flight;
    }

    /** What it carries, or null. */
    public Stack load() {
        return cargo.isEmpty() ? null : cargo.get(0);
    }

    /** True while it hangs over a charging pad. */
    public boolean charging() {
        return stage == Stage.CHARGING;
    }

    public int energy() {
        return energy;
    }

    boolean free() {
        return step == Step.HOME && stage != Stage.DOCKING && cargo.isEmpty();
    }

    /** Begins a flight and pays for it. */
    void fly(Flight way, Stage stage, int cost) {
        flight = way;
        due = (long) way.start() + way.ticks();
        this.stage = stage;
        energy -= cost;
        spent = cost;
    }

    /** Ends a flight early. What it would have cost from here on comes back. */
    void halt(long now) {
        if (now < due && stage != Stage.HOVERING) energy += (int) (spent * (1 - flight.part(now)));
        spent = 0;
    }

    int spent() {
        return spent;
    }

    void restoreSpent(int joules) {
        spent = joules;
    }

    // ---- Cargo ----

    void put(int item, int n) {
        if (n <= 0) return;
        for (int i = 0; i < cargo.size(); i++) {
            if (cargo.get(i).item() != item) continue;
            cargo.set(i, new Stack(item, cargo.get(i).count() + n));
            return;
        }
        cargo.add(new Stack(item, n));
    }

    int carries(int item) {
        for (Stack s : cargo) if (s.item() == item) return s.count();
        return 0;
    }

    void take(int item, int n) {
        for (int i = 0; i < cargo.size(); i++) {
            Stack s = cargo.get(i);
            if (s.item() != item) continue;
            if (s.count() > n) cargo.set(i, new Stack(item, s.count() - n));
            else cargo.remove(i);
            return;
        }
    }
}
