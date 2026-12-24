package ferroworks.core;

import ferroworks.core.fluid.Boiler;
import ferroworks.core.fluid.Engine;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FactoryTest {
    final Factory f = new Factory(TestCatalog.create());
    final int ore = id("iron_ore"), plate = id("iron_plate"), gear = id("gear"), coal = id("coal");

    int id(String item) {
        return f.catalog.items.id(item);
    }

    static long p(int x, int z) {
        return Pos.of(x, 64, z);
    }

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    static int count(Node n, int item) {
        Chest c = (Chest) n;
        int sum = 0;
        for (int i = 0; i < c.item.length; i++) if (c.item[i] == item) sum += c.count[i];
        return sum;
    }

    /** Pump, boiler and one engine, covering x to x+5 and z to z+6. */
    static Engine powerPlant(Factory f, int x, int z) {
        f.place("pipe", p(x + 3, z), Dir.NORTH);
        f.place("pump", p(x + 4, z), Dir.EAST);
        f.place("boiler", p(x, z), Dir.SOUTH);
        ((Boiler) f.at(p(x, z))).insert(f.catalog.items.id("coal"), 5);
        return (Engine) f.place("engine", p(x, z + 2), Dir.NORTH);
    }

    @Test
    void rotatedCellsStayInsideTheFootprint() {
        for (int d = 0; d < 4; d++) {
            Factory f = new Factory(TestCatalog.create());
            Node n = f.place("engine", p(10, 10), Dir.ALL[d]);
            for (int x = 0; x < 3; x++) {
                for (int z = 0; z < 5; z++) assertEquals(n, f.at(n.cell(x, 0, z)));
            }
            // The front row lies on the side the machine faces.
            assertNotEquals(n, f.at(Pos.step(n.cell(1, 0, 0), n.dir)));
        }
    }

    @Test
    void steamPowerRunsAnAssembler() {
        Engine e = powerPlant(f, 0, 0);
        f.place("pole", p(3, 4), Dir.NORTH);
        Crafter a = (Crafter) f.place("assembler", p(4, 5), Dir.NORTH);
        a.setRecipe(f.catalog.recipes.get("gear"), (i, n) -> {});
        a.insert(plate, 4);
        run(100);
        assertEquals(Machine.FULL, a.net.satisfaction);
        assertEquals(2, a.outputCount(0));
        assertEquals(1, f.nets().size());
        assertTrue(e.output > 0);
    }

    @Test
    void overloadedNetworkSlowsEveryoneDown() {
        powerPlant(f, 0, 0);
        // Twenty-four assemblers want 1.8 MW, twice what one engine makes.
        for (int z = 4; z < 80; z += 3) f.place("pole", p(3, z), Dir.NORTH);
        for (int i = 0; i < 24; i++) {
            Crafter a = (Crafter) f.place("assembler", p(4, 4 + i * 3), Dir.NORTH);
            a.setRecipe(f.catalog.recipes.get("gear"), (x, n) -> {});
        }
        int made = 0;
        for (int t = 0; t < 400; t++) {
            for (Node n : f.nodes()) {
                if (!(n instanceof Crafter a)) continue;
                if (a.accepts(plate) > 0) a.insert(plate, a.accepts(plate));
                if (t >= 200) made += a.extract(gear, 100);
                else a.extract(gear, 100);
            }
            f.tick();
        }
        assertEquals(1, f.nets().size());
        // Work plus the standby drain of one thirtieth.
        assertEquals(Machine.FULL * 900 / (1800 * 31 / 30), f.nets().iterator().next().satisfaction, 200);
        assertEquals(24 * 10 / 2, made, 24);
    }

    @Test
    void burnerDrillFeedsAFurnaceAndABurnerInserterEmptiesIt() {
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) f.deposits.set(Pos.of(x, 63, z), ore, 10);
        Drill d = (Drill) f.place("burner_drill", p(0, 0), Dir.EAST);
        d.insert(coal, 7);
        Crafter furnace = (Crafter) f.place("stone_furnace", p(2, 0), Dir.NORTH);
        furnace.insert(coal, 5);
        Inserter i = (Inserter) f.place("burner_inserter", p(4, 0), Dir.EAST);
        i.insert(coal, 2);
        Node chest = f.place("chest", p(5, 0), Dir.NORTH);
        int[] emptied = {0};
        f.deposits.listener = pos -> emptied[0]++;
        run(20 * 200);
        assertEquals(40, count(chest, plate));
        assertEquals(4, emptied[0]);
        assertEquals(Node.Status.NO_RESOURCES, d.status);
    }

    @Test
    void inserterSwingRateMatchesFactorio() {
        Chest a = (Chest) f.place("chest", p(0, 0), Dir.NORTH);
        a.insert(ore, 1000);
        Inserter i = (Inserter) f.place("burner_inserter", p(1, 0), Dir.EAST);
        i.burner.item = coal;
        i.burner.count = 50;
        Node b = f.place("chest", p(2, 0), Dir.NORTH);
        run(20 * 60);
        assertEquals(0.78 * 60, count(b, ore), 1.5);
    }

    @Test
    void sleepingInserterWakesUp() {
        Chest a = (Chest) f.place("chest", p(0, 0), Dir.NORTH);
        Inserter i = (Inserter) f.place("burner_inserter", p(1, 0), Dir.EAST);
        i.burner.item = coal;
        i.burner.count = 50;
        Node b = f.place("chest", p(2, 0), Dir.NORTH);
        run(50);
        a.insert(ore, 1);
        run(50);
        assertEquals(1, count(b, ore));
    }

    @Test
    void burnerInserterStartsItselfFromTheFuelItMoves() {
        Chest a = (Chest) f.place("chest", p(0, 0), Dir.NORTH);
        a.insert(coal, 20);
        f.place("burner_inserter", p(1, 0), Dir.EAST);
        Crafter furnace = (Crafter) f.place("stone_furnace", p(2, 0), Dir.NORTH);
        run(400);
        assertEquals(5, furnace.burner.count);
    }

    @Test
    void assemblerOnlyTakesWhatItNeeds() {
        Crafter a = (Crafter) f.place("assembler", p(0, 0), Dir.NORTH);
        assertEquals(0, a.accepts(plate));
        a.setRecipe(f.catalog.recipes.get("gear"), (i, n) -> {});
        assertTrue(a.accepts(plate) >= 4);
        assertEquals(0, a.accepts(ore));
    }

    @Test
    void removedMachinesReturnTheirContents() {
        Crafter a = (Crafter) f.place("assembler", p(0, 0), Dir.NORTH);
        a.setRecipe(f.catalog.recipes.get("gear"), (i, n) -> {});
        a.insert(plate, 4);
        int[] got = {0};
        f.remove(a, (i, n) -> got[0] += n);
        assertEquals(4, got[0]);
    }

    @Test
    void breakingAPipeKeepsTheRestOfTheFluid() {
        for (int x = 0; x < 11; x++) f.place("pipe", p(x, 0), Dir.NORTH);
        int water = f.catalog.fluids.id("water");
        f.segments().get(0).fill(water, 550_000);
        f.remove(f.at(p(5, 0)), (i, n) -> {});
        assertEquals(2, f.segments().size());
        assertEquals(250_000, f.segments().get(0).amount);
        assertEquals(250_000, f.segments().get(1).amount);
    }
}
