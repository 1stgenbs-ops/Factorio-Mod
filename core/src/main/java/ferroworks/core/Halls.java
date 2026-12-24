package ferroworks.core;

import ferroworks.core.node.Crafter;
import ferroworks.core.node.Frame;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Larger machines that players build out of single blocks: a cube three blocks wide with frames or ports on its eight
 * corners, the control block in the middle of its front, and ordinary machines everywhere else.
 */
public final class Halls {
    private Halls() {}

    public static final int MACHINES = 18;

    /** What belongs in a cell of the cube, counted from its centre. */
    public enum Part { FRAME, CONTROL, MACHINE }

    public static Part part(int x, int y, int z, Dir front) {
        if (x != 0 && y != 0 && z != 0) return Part.FRAME;
        return x == front.dx && y == 0 && z == front.dz ? Part.CONTROL : Part.MACHINE;
    }

    /** The machines that work for this control block, or an empty list while the cube is not complete. */
    static List<Crafter> machines(Factory f, Crafter control, Set<Crafter> taken) {
        long centre = Pos.step(control.pos, control.dir, -1);
        List<Crafter> found = new ArrayList<>(MACHINES);
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    Node n = f.at(Pos.add(centre, x, y, z));
                    boolean fits = switch (part(x, y, z, control.dir)) {
                        case FRAME -> n instanceof Frame || n instanceof Port;
                        case CONTROL -> n == control;
                        case MACHINE -> n instanceof Crafter c && c.canJoin(control) && !taken.contains(c) && found.add(c);
                    };
                    if (!fits) return List.of();
                }
            }
        }
        return found;
    }

    /** Finds out which cubes are complete. Returns the machines that joined or left one. */
    static List<Crafter> update(Factory f, List<Crafter> controls) {
        Set<Crafter> taken = new HashSet<>();
        List<Crafter> changed = new ArrayList<>();
        List<List<Crafter>> now = new ArrayList<>();
        // In id order, so that the older of two overlapping cubes wins.
        for (Crafter c : controls) {
            List<Crafter> m = machines(f, c, taken);
            taken.addAll(m);
            now.add(m);
            if (!m.equals(c.machines())) changed.addAll(c.dissolve());
        }
        for (int i = 0; i < controls.size(); i++) {
            Crafter c = controls.get(i);
            if (now.get(i).equals(c.machines())) continue;
            c.form(now.get(i));
            changed.addAll(now.get(i));
        }
        for (Crafter c : controls) c.open(List.of());
        // A port on the shared corner of two cubes belongs to the older one.
        for (Crafter c : controls) if (!c.machines().isEmpty()) c.open(ports(f, c));
        return changed;
    }

    private static List<Port> ports(Factory f, Crafter control) {
        long centre = Pos.step(control.pos, control.dir, -1);
        List<Port> found = new ArrayList<>();
        for (int y = -1; y <= 1; y += 2) {
            for (int z = -1; z <= 1; z += 2) {
                for (int x = -1; x <= 1; x += 2) if (f.at(Pos.add(centre, x, y, z)) instanceof Port p && p.control() == null) found.add(p);
            }
        }
        return found;
    }
}
