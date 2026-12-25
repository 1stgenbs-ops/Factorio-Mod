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
    /** The items that are science packs. Set before any lab exists. */
    public int[] packs = {};
    /** The item that stands for oil in {@link Deposits}. Only pumpjacks take it out. */
    public int oil;
    /** The ore that comes out of the ground only with sulfuric acid, and half as fast. */
    public int uranium;
    /** Fuel for reactors, and what is left of it. */
    public int fuelCell, usedCell;
    /** The two kinds of robots, and what construction robots repair with. */
    public int logisticRobot, constructionRobot, repairKit;
    /** Points of health that one repair kit gives back. */
    public int kitPoints = 3000;
    /** Upgrade cards by their item. */
    public final Map<Integer, Card> cards = new LinkedHashMap<>();
    private final Map<Integer, Integer> stackSizes = new HashMap<>();
    private final Map<Integer, Integer> stands = new HashMap<>();
    /** Damage of one shot, by the item. */
    private final Map<Integer, Integer> ammo = new HashMap<>();
    private final Map<Integer, Long> fuels = new HashMap<>();
    private final Map<String, List<Recipe>> byCategory = new HashMap<>();
    /** For furnaces: recipes by their category and first ingredient. */
    private final Map<String, Map<Integer, List<Recipe>>> byFirst = new HashMap<>();

    public Proto add(Proto p) {
        protos.put(p.name(), p);
        return p;
    }

    public void add(Recipe r) {
        recipes.put(r.name(), r);
        byCategory.computeIfAbsent(r.category(), k -> new ArrayList<>()).add(r);
        if (r.in().length > 0) byFirst.computeIfAbsent(r.category(), k -> new HashMap<>()).computeIfAbsent(r.in()[0].item(), k -> new ArrayList<>()).add(r);
    }

    /** Drops recipes and fuels so that a datapack reload can add them again. Item ids stay valid. */
    public void clearData() {
        recipes.clear();
        byCategory.clear();
        byFirst.clear();
        fuels.clear();
        stands.clear();
    }

    public List<Recipe> inCategory(String category) {
        return byCategory.getOrDefault(category, List.of());
    }

    /** Recipes whose first ingredient is this item. */
    public List<Recipe> startingWith(String category, int item) {
        return byFirst.getOrDefault(category, Map.of()).getOrDefault(item, List.of());
    }

    /** Lets machines treat an item as another one, such as the tin plate of another mod as ours. */
    public void standsFor(int item, int main) {
        stands.put(item, main);
    }

    /** The item that recipes know this one as. */
    public int main(int item) {
        return stands.getOrDefault(item, item);
    }

    public void fuel(int item, long joules) {
        fuels.put(item, joules);
    }

    /** Joules in one item, or 0 when it does not burn. */
    public long fuel(int item) {
        return fuels.getOrDefault(item, 0L);
    }

    public void ammo(int item, int damage) {
        ammo.put(item, damage);
    }

    /** Damage of one shot with this item, or 0 when it is no ammunition. */
    public int ammo(int item) {
        return ammo.getOrDefault(item, 0);
    }

    public boolean isRobot(int item) {
        return item != 0 && (item == logisticRobot || item == constructionRobot);
    }

    public void stackSize(int item, int size) {
        stackSizes.put(item, size);
    }

    public int stackSize(int item) {
        return stackSizes.getOrDefault(item, 64);
    }
}
