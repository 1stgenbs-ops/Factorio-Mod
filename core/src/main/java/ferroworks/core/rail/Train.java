package ferroworks.core.rail;

import ferroworks.core.Dir;
import ferroworks.core.Factory;

import java.util.ArrayList;
import java.util.List;

/** Coupled rolling stock that moves together, with the schedule of its locomotive. */
public final class Train {
    /** Why a train stands still or moves. */
    public enum State { MANUAL, NO_SCHEDULE, NO_LOCOMOTIVE, NO_FUEL, NO_PATH, NO_STOP, WAITING, RED_SIGNAL, MOVING, BLOCKED }

    /** When a train leaves a stop. */
    public enum Wait { TIME, FULL, EMPTY, INACTIVITY, CIRCUIT }

    /**
     * One stop of a schedule.
     *
     * @param seconds TIME: how long it waits. INACTIVITY: how long nothing may be loaded or unloaded
     */
    public record Stop(String name, Wait condition, int seconds) {
        public Stop {
            name = name == null ? "" : name.strip();
            if (name.length() > TrainStop.NAME) name = name.substring(0, TrainStop.NAME);
            seconds = Math.max(1, Math.min(seconds, 3600));
        }
    }

    public final long id;
    /** From one end to the other. */
    public final List<RollingStock> cars = new ArrayList<>();
    public final List<Stop> schedule = new ArrayList<>();
    public boolean automatic;
    /** Which stop of the schedule it goes to or waits at. */
    public int index;
    public State state = State.MANUAL;

    // Movement. The path holds some rails behind the train, those under it and ahead of it, in the direction of travel.
    public final List<Long> path = new ArrayList<>();
    /** Index in the path of the rail under the leading car. */
    public int lead;
    /** How far the train has moved from the rail under the leading car to the next one, in thousandths of a block. */
    public int progress;
    /** +1 when the leading car is the last of {@link #cars}, -1 when it is the first. */
    int heading = 1;
    /** Speed in thousandths of a block per tick. */
    public int speed;
    /** The rails that the leading car follows to its destination, starting with the rail under it. */
    public List<Long> route = List.of();
    public int routeAt;
    /** The stop that it goes to or waits at, or 0. */
    long target;
    public boolean waiting;
    long waitedSince, changedAt;
    /** In manual mode: it goes to the next stop once. */
    public boolean stepping;

    public void step(boolean on) {
        stepping = on;
    }
    /** When it may look for a way again after it found none. */
    long planAgain;
    /** The rail signal that holds it, or 0. */
    long redSignal;
    boolean parked;
    /** Set while the path has to be laid out anew, after coupling or loading. */
    boolean reset = true;

    private final Factory f;

    Train(Factory f, long id) {
        this.f = f;
        this.id = id;
    }

    Factory factory() {
        return f;
    }

    public boolean parked() {
        return parked;
    }

    /** Something was loaded or unloaded. */
    public void touched() {
        changedAt = f.time();
    }

    public RollingStock locomotive() {
        for (RollingStock c : cars) if (c.locomotive()) return c;
        return null;
    }

    /** The direction in which the leading car moves. */
    Dir travel() {
        if (lead + 1 < path.size()) return Railway.between(path.get(lead), path.get(lead + 1));
        if (lead > 0) return Railway.between(path.get(lead - 1), path.get(lead));
        return cars.get(heading > 0 ? cars.size() - 1 : 0).dir;
    }

    public Stop current() {
        return schedule.isEmpty() ? null : schedule.get(Math.floorMod(index, schedule.size()));
    }
}
