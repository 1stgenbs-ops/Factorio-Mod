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

    /** Pump, boiler and one engine on top of it, covering x and x+1. */
    static Engine powerPlant(Factory f, int x, int z) {
        f.place("pump", p(x + 1, z), Dir.EAST);
        f.place("boiler", p(x, z), Dir.SOUTH);
        ((Boiler) f.at(p(x, z))).insert(f.catalog.items.id("coal"), 5);
        return (Engine) f.place("engine", Pos.add(p(x, z), 0, 1, 0), Dir.NORTH);
    }

    @Test
    void steamPowerRunsAnAssembler() {
        Engine e = powerPlant(f, 0, 0);
        f.place("pole", p(1, 1), Dir.NORTH);
        Crafter a = (Crafter) f.place("assembler", p(2, 2), Dir.NORTH);
        a.setRecipe(f.catalog.recipes.get("gear"), (i, n) -> {});
        a.insert(plate, 4);
        run(100);
        assertEquals(Machine.FULL, a.net.satisfaction);
        assertEquals(2, a.outputCount(0));
        assertEquals(1, f.nets().size());
        assertTrue(e.output > 0);
    }

    /** A cube of eighteen assemblers around the control block at (3, 65, 1), next to a pole with two engines. */
    static Crafter hall(Factory f) {
        powerPlant(f, 0, 0);
        powerPlant(f, 0, 3);
        f.place("pole", p(1, 1), Dir.NORTH);
        Crafter control = null;
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    long pos = Pos.of(4 + x, 65 + y, 1 + z);
                    switch (Halls.part(x, y, z, Dir.WEST)) {
                        case FRAME -> f.place("frame", pos, Dir.NORTH);
                        case CONTROL -> control = (Crafter) f.place("hall", pos, Dir.WEST);
                        case MACHINE -> f.place("assembler", pos, Dir.NORTH);
                    }
                }
            }
        }
        control.setRecipe(f.catalog.recipes.get("gear"), (i, n) -> {});
        return control;
    }

    int work(Crafter c, int ticks) {
        int made = 0;
        for (int t = 0; t < ticks; t++) {
            if (c.accepts(plate) > 0) c.insert(plate, c.accepts(plate));
            f.tick();
            made += c.extract(gear, 100);
        }
        return made;
    }

    @Test
    void eighteenAssemblersInAHallWorkAsOne() {
        Crafter hall = hall(f);
        run(1);
        assertEquals(Halls.MACHINES, hall.machines().size());
        // 18 x 0.5 x 1.2 = 10.8 crafting speed is 21.6 gears a second, for 18 x 75 kW x 0.8 and the idle share.
        assertEquals(216, work(hall, 200), 3);
        assertEquals((1_080_000 + 36_000) / 20, hall.net.demand);
        // Any block of the hall gives the same storage to an inserter.
        Node chest = f.place("chest", Pos.of(7, 64, 1), Dir.NORTH);
        f.place("pole", Pos.of(6, 64, 3), Dir.NORTH);
        f.place("inserter", Pos.of(6, 64, 1), Dir.EAST);
        for (int t = 0; t < 100; t++) {
            if (hall.accepts(plate) > 0) hall.insert(plate, hall.accepts(plate));
            f.tick();
        }
        assertTrue(count(chest, gear) >= 3);
    }

    @Test
    void hallWithoutOneBlockFallsBackToSingleMachines() {
        Crafter hall = hall(f);
        work(hall, 50);
        long part = Pos.of(4, 66, 1);
        f.remove(f.at(part), (i, n) -> {});
        run(5);
        assertEquals(Node.Status.INCOMPLETE, hall.status);
        Crafter single = (Crafter) f.at(Pos.of(3, 64, 1));
        assertTrue(single.master() == single && single.recipe() == hall.recipe(), "goes on with the same recipe");
        assertTrue(work(single, 60) > 0);
        f.place("assembler", part, Dir.NORTH);
        run(1);
        assertEquals(hall, single.master());
        assertTrue(work(hall, 60) > 30);
        // Without its control block, and without a frame, nothing keeps pointing at the old hall.
        f.remove(hall, (i, n) -> {});
        run(1);
        assertEquals(single, single.master());
    }

    @Test
    void overloadedNetworkSlowsEveryoneDown() {
        powerPlant(f, 0, 0);
        // Twenty-four assemblers want 1.8 MW, twice what one engine makes.
        for (int z = 1; z < 28; z += 3) f.place("pole", p(1, z), Dir.NORTH);
        for (int i = 0; i < 24; i++) {
            Crafter a = (Crafter) f.place("assembler", p(2, 1 + i), Dir.NORTH);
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
        Crafter furnace = (Crafter) f.place("stone_furnace", p(1, 0), Dir.NORTH);
        furnace.insert(coal, 5);
        Inserter i = (Inserter) f.place("burner_inserter", p(2, 0), Dir.EAST);
        i.insert(coal, 2);
        Node chest = f.place("chest", p(3, 0), Dir.NORTH);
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
    void kilnMakesBronzeAlsoFromTheTinOfAnotherMod() {
        int copper = id("copper_plate"), tin = id("tin_plate"), foreign = id("other:tin_plate");
        f.catalog.standsFor(foreign, tin);
        Crafter k = (Crafter) f.place("kiln", p(0, 0), Dir.NORTH);
        k.setRecipe(f.catalog.recipes.get("bronze"), (i, n) -> {});
        assertEquals(5, k.accepts(coal));
        k.insert(coal, 1);
        k.insert(copper, 3);
        assertTrue(k.accepts(foreign) > 0);
        k.insert(foreign, 1);
        run(130);
        assertEquals(4, k.outputCount(0));
    }

    @Test
    void waterAndSteamStayApartAroundABoiler() {
        powerPlant(f, 0, 0);
        run(200);
        Boiler b = (Boiler) f.at(p(0, 0));
        assertEquals(f.catalog.fluids.id("water"), b.boxes()[0].segment.fluid);
        assertEquals(f.catalog.fluids.id("steam"), b.boxes()[1].segment.fluid);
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
