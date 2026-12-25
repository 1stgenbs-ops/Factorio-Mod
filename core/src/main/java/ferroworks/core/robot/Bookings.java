package ferroworks.core.robot;

import java.util.HashMap;
import java.util.Map;

/** What robots are about to bring to a place and to fetch from it, so that no two of them go for the same item. */
final class Bookings {
    private final Map<Integer, Integer> coming = new HashMap<>(), leaving = new HashMap<>();

    int coming(int item) {
        return coming.getOrDefault(item, 0);
    }

    int leaving(int item) {
        return leaving.getOrDefault(item, 0);
    }

    Map<Integer, Integer> coming() {
        return coming;
    }

    void comes(int item, int n) {
        add(coming, item, n);
    }

    void leaves(int item, int n) {
        add(leaving, item, n);
    }

    private static void add(Map<Integer, Integer> to, int item, int n) {
        to.merge(item, n, (a, b) -> a + b == 0 ? null : a + b);
    }
}
