package ferroworks.core.gear;

import ferroworks.core.Pos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * Wheels and axles that can only turn together. Wheels whose teeth meet turn in opposite directions, the smaller one faster.
 * If a wheel would have to turn in two ways at once, the whole train is stuck.
 */
public final class Train {
    private static final double SAME = 1e-6;

    private final List<Gear> gears = new ArrayList<>();
    private boolean stuck;
    /** How far the train has turned, now and a tick ago, and by how much in each tick, all for its first wheel. */
    public double angle, lastAngle, speed;

    public List<Gear> gears() {
        return Collections.unmodifiableList(gears);
    }

    public boolean stuck() {
        return stuck;
    }

    /** Lets the train come up to this speed slowly, or run down. */
    public void tick(double wanted) {
        lastAngle = angle;
        if (stuck) speed = 0;
        else speed += (wanted - speed) * 0.08;
        if (Math.abs(speed) < 1e-4 && wanted == 0) speed = 0;
        angle += speed;
    }

    /** Sorts all wheels into trains. Those that already turn go on from where they are. */
    public static List<Train> of(Collection<Gear> all) {
        Map<Long, Gear> places = new HashMap<>();
        int widest = 0;
        for (Gear g : all) {
            places.put(g.pos, g);
            widest = Math.max(widest, g.teeth());
        }
        // Where each wheel is right now, before anything changes.
        Map<Gear, double[]> before = new HashMap<>();
        for (Gear g : all) if (g.train != null) before.put(g, new double[] {g.angle(g.train.angle), g.ratio * g.train.speed});
        for (Gear g : all) g.train = null;
        List<Train> trains = new ArrayList<>();
        for (Gear g : all) if (g.train == null) trains.add(new Train(g, places, widest, before));
        return trains;
    }

    private Train(Gear first, Map<Long, Gear> places, int widest, Map<Gear, double[]> before) {
        Deque<Gear> open = new ArrayDeque<>();
        first.ratio = 1;
        first.offset = 0;
        join(first, open);
        while (!open.isEmpty()) {
            Gear g = open.remove();
            for (int way = -1; way <= 1; way += 2) {
                Gear next = places.get(Pos.add(g.pos, way * g.axis().dx, way * g.axis().dy, way * g.axis().dz));
                if (next != null && next.axis() == g.axis()) link(next, g.ratio, g.offset, open);
            }
            if (g.teeth() == 0) continue;
            // Every place in the same plane that the largest wheel can reach from.
            int far = (g.teeth() + widest) / 16;
            for (int a = -far; a <= far; a++) {
                for (int b = -far; b <= far; b++) {
                    if (a == 0 && b == 0) continue;
                    Gear next = places.get(beside(g, a, b));
                    if (next != null && meets(g, next)) link(next, -g.ratio * g.teeth() / next.teeth(), phase(g, next, Math.atan2(b, a)), open);
                }
            }
        }
        for (Gear g : gears) {
            double[] was = before.get(g);
            if (was == null) continue;
            angle = lastAngle = (was[0] - g.offset) / g.ratio;
            speed = stuck ? 0 : was[1] / g.ratio;
            break;
        }
    }

    private void join(Gear g, Deque<Gear> open) {
        g.train = this;
        gears.add(g);
        open.add(g);
    }

    private void link(Gear g, double ratio, double offset, Deque<Gear> open) {
        if (g.train == null) {
            g.ratio = ratio;
            g.offset = offset % (2 * Math.PI);
            join(g, open);
        } else if (Math.abs(g.ratio - ratio) > SAME) {
            stuck = true;
        }
    }

    private static long beside(Gear g, int a, int b) {
        return switch (g.axis()) {
            case EAST -> Pos.add(g.pos, 0, a, b);
            case UP -> Pos.add(g.pos, b, 0, a);
            default -> Pos.add(g.pos, a, b, 0);
        };
    }

    /** Whether the teeth of two wheels meet. They have to lie in one plane, exactly as far apart as both of them reach. */
    public static boolean meets(Gear g, Gear o) {
        if (g.teeth() == 0 || o.teeth() == 0 || g.axis() != o.axis()) return false;
        int[] at = o.from(g);
        int reach = g.teeth() + o.teeth();
        return at[2] == 0 && 256 * (at[0] * at[0] + at[1] * at[1]) == reach * reach;
    }

    /** The angle of the second wheel at which its gap is where the first one has a tooth, in the direction {@code to} from the first. */
    private static double phase(Gear g, Gear o, double to) {
        return to + Math.PI - Math.PI / o.teeth() + (double) g.teeth() / o.teeth() * (to - g.offset);
    }
}
