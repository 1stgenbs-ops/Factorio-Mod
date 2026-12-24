package ferroworks.core;

import ferroworks.core.node.Inserter;

/** A small set of content for tests. */
final class TestCatalog {
    private TestCatalog() {}

    static Catalog create() {
        Catalog c = new Catalog();
        c.add(Proto.belt("belt", 24));
        c.add(Proto.belt("fast_belt", 48));
        c.add(Proto.belt("express_belt", 72));
        c.add(Proto.underground("underground", 24, 4));
        c.add(Proto.splitter("splitter", 24));
        c.add(Proto.inserter("inserter", (int) (0.042 * Inserter.CYCLE), 1, 13_200, 400, false));
        c.add(Proto.inserter("burner_inserter", (int) (0.039 * Inserter.CYCLE), 1, 94_200, 0, true));
        c.add(Proto.chest("chest", 32));
        c.add(Proto.furnace("stone_furnace", 2, 2, 1000, 90_000, true, 2000));
        c.add(Proto.crafter("assembler", 3, 3, 500, 75_000, "crafting", 4000));
        c.add(Proto.drill("burner_drill", 2, 2, 250, 0, 150_000, true, 12000));
        c.add(Proto.drill("electric_drill", 3, 3, 500, 1, 90_000, false, 10000));
        c.add(Proto.pole("pole", 1, 3, 30, 5));
        c.add(Proto.fluid("pipe", Proto.Kind.PIPE, 1, 1, 1, 0, false, 0));
        c.add(Proto.fluid("pump", Proto.Kind.PUMP, 1, 2, 1, 0, false, 0));
        c.add(Proto.fluid("boiler", Proto.Kind.BOILER, 3, 2, 2, 1_800_000, true, 30000));
        c.add(Proto.fluid("engine", Proto.Kind.ENGINE, 3, 5, 3, 900_000, false, 0));
        c.add(new Recipe("iron_plate", "smelting", 3200, s(c, "iron_ore", 1), s(c, "iron_plate", 1)));
        c.add(new Recipe("gear", "crafting", 500, s(c, "iron_plate", 2), s(c, "gear", 1)));
        c.fuel(c.items.id("coal"), 4_000_000);
        return c;
    }

    static Stack[] s(Catalog c, String item, int n) {
        return new Stack[]{new Stack(c.items.id(item), n)};
    }
}
