package ferroworks.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything that comes from data: items, recipes, fuels and machine types. Shared by all dimensions. */
public final class Catalog {
    public final Names items = new Names();
    public final Names fluids = new Names();
    public final Map<String, Proto> protos = new LinkedHashMap<>();
    public final Map<String, Recipe> recipes = new LinkedHashMap<>();
    private final Map<Integer, Integer> stackSizes = new HashMap<>();
    private final Map<Integer, Long> fuels = new HashMap<>();
    private final Map<String, List<Recipe>> byCategory = new HashMap<>();

    public Proto add(Proto p) {
        protos.put(p.name(), p);
        return p;
    }

    public void add(Recipe r) {
        recipes.put(r.name(), r);
        byCategory.computeIfAbsent(r.category(), k -> new ArrayList<>()).add(r);
    }

    /** Drops recipes and fuels so that a datapack reload can add them again. Item ids stay valid. */
    public void clearData() {
        recipes.clear();
        byCategory.clear();
        fuels.clear();
    }

    public List<Recipe> inCategory(String category) {
        return byCategory.getOrDefault(category, List.of());
    }

    public void fuel(int item, long joules) {
        fuels.put(item, joules);
    }

    /** Joules in one item, or 0 when it does not burn. */
    public long fuel(int item) {
        return fuels.getOrDefault(item, 0L);
    }

    public void stackSize(int item, int size) {
        stackSizes.put(item, size);
    }

    public int stackSize(int item) {
        return stackSizes.getOrDefault(item, 64);
    }
}
