package ferroworks.core;

import ferroworks.core.Shape.Size;
import ferroworks.core.node.Body;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Upgrade cards, and inserters that carry several items. */
class CardTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);
    final int speed = c.items.id("speed_card"), saving = c.items.id("efficiency_card"), extra = c.items.id("productivity_card");
    final int plate = c.items.id("iron_plate");

    Crafter assembler(String recipe) {
        Crafter a = (Crafter) f.place("assembler_2", Pos.of(0, 0, 0), Dir.NORTH);
        a.setRecipe(c.recipes.get(recipe), (item, n) -> {});
        return a;
    }

    /** Runs the machine with endless power and ingredients and returns how many items it has made. */
    int run(Crafter a, int ticks) {
        int made = 0;
        for (int i = 0; i < ticks; i++) {
            if (a.accepts(plate) > 0) a.insert(plate, a.accepts(plate));
            f.feed(a, a.intakeLimit() - a.intake());
            f.tick();
            made += a.extract(a.recipe().out()[0].item(), 1000);
        }
        return made;
    }

    @Test
    void speedCostsPower() {
        Crafter a = assembler("gear");
        assertEquals(2, a.cardSlots());
        assertEquals(15, run(a, 201));
        long before = a.demand;
        assertEquals(2, a.addCards(f, speed, 5), "only two fit");
        assertEquals(0, a.addCards(f, saving, 1));
        assertEquals(1050, a.speed());
        run(a, 2);
        assertEquals((150_000 * 2 + 5_000) / 20, a.demand);
        assertTrue(a.demand > before);
        assertEquals(21, run(a, 200));
        assertEquals(3000 * 2, a.pollution(), "pollution follows the power");
    }

    @Test
    void efficiencyHasALimit() {
        Crafter a = assembler("gear");
        a.addCards(f, saving, 2);
        assertEquals(400, a.cardPower());
        a.takeCards(saving, 1);
        a.addCards(f, speed, 1);
        assertEquals(1200, a.cardPower());
        assertEquals(1200, a.cardSpeed());
        Body b = BigTest.build(f, "blast_furnace", Pos.of(20, 0, 0), Dir.NORTH, new Size(5, 5, 5));
        Crafter k = (Crafter) b.control;
        assertEquals(32, k.cardSlots());
        assertEquals(16, k.addCards(f, saving, 16));
        assertEquals(700, k.cardPower());
        assertEquals(16, k.addCards(f, saving, 100));
        assertEquals(400, k.cardPower());
        assertEquals(16 * 1000 * 2 / 5, k.pollution());
    }

    @Test
    void productivityOnlyHelpsWithParts() {
        Crafter a = assembler("circuit");
        a.addCards(f, extra, 2);
        a.setRecipe(c.recipes.get("circuit"), (item, n) -> {});
        assertEquals(80, a.cardExtra());
        int used = 0, made = 0;
        for (int i = 0; i < 3001; i++) {
            int n = a.accepts(plate);
            if (n > 0) a.insert(plate, n);
            used += Math.max(0, n);
            f.feed(a, a.intakeLimit() - a.intake());
            f.tick();
            made += a.extract(c.items.id("circuit"), 1000);
        }
        // 0.675 speed for 150 seconds and half a second each: 202 rounds, and 16 more for free.
        assertEquals(202 + 16, made);
        assertTrue(used <= 206);
        a.setRecipe(c.recipes.get("gear"), (item, n) -> {});
        assertEquals(202, run(a, 3001), "gears are no part in this test");
    }

    @Test
    void cardsComeBackWithTheMachine() {
        Crafter a = assembler("gear");
        a.addCards(f, extra, 1);
        a.addCards(f, speed, 1);
        Map<Integer, Integer> got = new HashMap<>();
        f.remove(a, (item, n) -> got.merge(item, n, Integer::sum));
        assertEquals(Map.of(extra, 1, speed, 1), got);
    }

    @Test
    void aSmallerMachineCannotUseAllCards() {
        Body b = BigTest.build(f, "blast_furnace", Pos.of(0, 0, 0), Dir.NORTH, new Size(5, 6, 5));
        Crafter k = (Crafter) b.control;
        assertEquals(48, k.addCards(f, speed, 99));
        assertEquals(24 * 2000 * 14 / 10, k.speed());
        f.remove(f.at(b.at(1, 2, 1)), (item, n) -> {});
        f.segments();
        assertEquals(16, b.units());
        assertEquals(48, k.cards.total(), "nothing is lost");
        assertEquals(16 * 2000 * 14 / 10, k.speed());
    }

    @Test
    void aHallSharesItsCards() {
        Catalog c = TestCatalog.create();
        c.add(Proto.control("hall", "crafting").slots(2));
        Factory f = new Factory(c);
        Crafter hall = FactoryTest.hall(f);
        f.segments();
        assertEquals(36, hall.cardSlots());
        int alone = hall.speed();
        hall.addCards(f, c.items.id("speed_card"), 36);
        assertEquals(alone * 14 / 10, hall.speed());
        assertEquals(4000 * 2, hall.machines().getFirst().pollution());
    }

    @Test
    void drillsGiveExtraOre() {
        c.add(Proto.drill("good_drill", 500, 2, 90_000, false, 10_000).slots(3));
        int ore = c.items.id("iron_ore");
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) f.deposits.set(Pos.of(x, -1, z), ore, 1000);
        Drill d = (Drill) f.place("good_drill", Pos.of(0, 0, 0), Dir.EAST);
        d.addCards(f, extra, 3);
        Chest to = (Chest) f.place("chest", Pos.of(1, 0, 0), Dir.NORTH);
        for (int i = 0; i < 20 * 236; i++) {
            f.feed(d, d.intakeLimit() - d.intake());
            f.tick();
        }
        long mined = 25_000 - d.left(f);
        // 0.425 per second.
        assertEquals(100, mined);
        assertEquals(mined * 112 / 100, FactoryTest.count(to, ore));
    }

    @Test
    void researchGivesExtraOre(@TempDir Path dir) throws IOException {
        c.add(Proto.drill("good_drill", 500, 2, 90_000, false, 10_000).slots(3));
        int ore = c.items.id("iron_ore");
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) f.deposits.set(Pos.of(x, -1, z), ore, 1000);
        f.research.setTechs(java.util.List.of(new Research.Tech("mining", java.util.List.of(), new int[]{1, 0}, 1, 1, 0, 0, 0, 0, 10, true, java.util.List.of())));
        Drill d = (Drill) f.place("good_drill", Pos.of(0, 0, 0), Dir.EAST);
        Chest to = (Chest) f.place("chest", Pos.of(1, 0, 0), Dir.NORTH);
        long before = d.rate(f);
        f.research.restore(java.util.List.of(), java.util.Map.of(), java.util.List.of(), java.util.Map.of("mining", 2));
        assertEquals(20, f.research.miningBonus());
        assertEquals(before * 120 / 100, d.rate(f));
        for (int i = 0; i < 20 * 201; i++) {
            f.feed(d, d.intakeLimit() - d.intake());
            f.tick();
        }
        long mined = 25_000 - d.left(f);
        assertEquals(100, mined);
        assertEquals(120, FactoryTest.count(to, ore));
    }

    @Test
    void aBulkInserterCarriesManyItems(@TempDir Path dir) throws IOException {
        f.place("bulk_inserter", Pos.of(0, 0, 0), Dir.EAST);
        Chest from = (Chest) f.place("chest", Pos.of(-1, 0, 0), Dir.NORTH), to = (Chest) f.place("chest", Pos.of(1, 0, 0), Dir.NORTH);
        from.insert(plate, 100);
        Inserter i = (Inserter) f.at(Pos.of(0, 0, 0));
        feed(f, 3);
        assertEquals(plate, i.held());
        assertEquals(8, i.count());
        assertEquals(92, FactoryTest.count(from, plate));
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        for (Factory h : new Factory[]{f, g}) {
            feed(h, 40);
            assertEquals(40, FactoryTest.count(h.at(to.pos), plate));
        }
        feed(f, 400);
        assertEquals(100, FactoryTest.count(to, plate), "the rest comes with a smaller hand");
        assertEquals(0, i.held());
    }

    @Test
    void aBulkInserterFillsBeltsAndMachines() {
        f.place("bulk_inserter", Pos.of(0, 0, 0), Dir.EAST);
        Chest from = (Chest) f.place("chest", Pos.of(-1, 0, 0), Dir.NORTH);
        from.insert(plate, 100);
        for (int z = 0; z < 6; z++) f.place("belt", Pos.of(1, 0, z), Dir.SOUTH);
        f.place("bulk_inserter", Pos.of(2, 0, 5), Dir.EAST);
        Crafter a = (Crafter) f.place("assembler_2", Pos.of(3, 0, 5), Dir.NORTH);
        a.setRecipe(c.recipes.get("gear"), (item, n) -> {});
        for (int t = 0; t < 1500; t++) {
            feed(f, 1);
            f.feed(a, a.intakeLimit() - a.intake());
            a.extract(c.items.id("gear"), 100);
        }
        assertEquals(0, FactoryTest.count(from, plate));
        int[] left = {0};
        for (Node n : f.nodes()) {
            if (n instanceof Inserter i) left[0] += i.count();
            if (n == a) a.drops(f, (item, n2) -> left[0] += item == plate ? n2 : 0);
        }
        assertEquals(0, left[0], "everything has been used");
    }

    private static void feed(Factory f, int ticks) {
        for (int t = 0; t < ticks; t++) {
            for (Node n : f.nodes()) if (n instanceof Inserter i) f.feed((Machine) i, i.intakeLimit() - i.intake());
            f.tick();
        }
    }
}
