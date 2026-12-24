package ferroworks.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns item and fluid names into small integers. Id 0 is always "nothing".
 * Ids are only valid while the game runs; saves store names.
 */
public final class Names {
    private final Map<String, Integer> ids = new HashMap<>();
    private final List<String> names = new ArrayList<>();

    public Names() {
        id("");
    }

    public int id(String name) {
        Integer id = ids.get(name);
        if (id == null) {
            id = names.size();
            ids.put(name, id);
            names.add(name);
        }
        return id;
    }

    public String name(int id) {
        return names.get(id);
    }
}
