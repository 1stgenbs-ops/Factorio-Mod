package ferroworks.core;

import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OilTest {
    private final Catalog c = TestCatalog.create();
    private final Factory f = new Factory(c);

    private Node put(String proto, int x, int y, int z, Dir dir) {
        return f.place(proto, Pos.of(x, y, z), dir);
    }

    private Crafter crafter(String proto, int x, int y, int z, String recipe) {
        Crafter n = (Crafter) put(proto, x, y, z, Dir.NORTH);
        n.setRecipe(c.recipes.get(recipe), (item, count) -> {});
        return n;
    }

    /** Endless power for everything within two blocks of the pole, and out of the way of the pipes. */
    private void power(int x, int y, int z) {
        put("pole", x, y, z, Dir.NORTH);
        for (int i = 0; i < 2; i++) {
            Node e = put("engine", x, y + 1 + i, z, Dir.NORTH);
            f.segments();
            e.boxes()[0].segment.fill(c.fluids.id("steam"), 200 * FluidNode.UNIT);
        }
    }

    private void fill(Node n, String fluid, int units) {
        f.segments();
        assertEquals(units * FluidNode.UNIT, n.boxes()[0].segment.fill(c.fluids.id(fluid), units * FluidNode.UNIT));
    }

    private long in(Node n, String fluid) {
        f.segments();
        var s = n.boxes()[0].segment;
        return s.fluid == c.fluids.id(fluid) ? s.amount / FluidNode.UNIT : 0;
    }

    private void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    @Test
    void pumpjackWeakensItsSeepDownToTheFloor() {
        long seep = Pos.of(0, -1, 0);
        f.deposits.set(seep, c.oil, 100 * Pumpjack.PER_PERCENT);
        Pumpjack p = (Pumpjack) put("pumpjack", 0, 0, 0, Dir.NORTH);
        Node tank = put("tank", 1, 0, 0, Dir.NORTH);
        power(0, 0, 2);
        run(101);
        // Ten units in each of five seconds.
        assertEquals(49, in(tank, "crude_oil"));
        assertEquals(100 * Pumpjack.PER_PERCENT - 5, f.deposits.amount(seep));
        f.deposits.set(seep, c.oil, Pumpjack.FLOOR);
        run(20);
        assertEquals(Pumpjack.FLOOR, p.yield(f));
        assertEquals(51, in(tank, "crude_oil"), "a fifth of the full yield");
    }

    @Test
    void drillsLeaveOilAlone() {
        f.deposits.set(Pos.of(0, -1, 0), c.oil, 1000);
        Node d = put("electric_drill", 0, 0, 0, Dir.EAST);
        power(0, 0, 2);
        run(5);
        assertEquals(Status.NO_RESOURCES, d.status);
    }

    @Test
    void refinerySplitsOilAndStopsWhenOneOutputIsFull() {
        Crafter r = crafter("refinery", 0, 1, 0, "advanced_oil");
        Node crude = put("tank", 0, 1, 1, Dir.NORTH), water = put("tank", 0, 0, 0, Dir.NORTH);
        Node gas = put("tank", 1, 1, 0, Dir.NORTH), light = put("tank", 0, 1, -1, Dir.NORTH), heavy = put("pipe", -1, 1, 0, Dir.NORTH);
        power(2, 1, 2);
        fill(crude, "crude_oil", 2000);
        fill(water, "water", 2000);
        run(102);
        assertEquals(55, in(gas, "gas"));
        assertEquals(45, in(light, "light_oil"));
        assertEquals(25, in(heavy, "heavy_oil"));
        // Keep the engines going until the pipe with heavy oil and the box behind it are full.
        for (int i = 0; i < 20; i++) {
            f.at(Pos.of(2, 2, 2)).boxes()[0].segment.fill(c.fluids.id("steam"), 400 * FluidNode.UNIT);
            run(100);
        }
        assertEquals(Status.OUTPUT_FULL, r.status);
        assertEquals(400, in(heavy, "heavy_oil"));
        assertEquals(16 * 55, in(gas, "gas"));
        assertEquals(2000 - 16 * 100, in(crude, "crude_oil"));
        assertEquals(2000 - 16 * 50, in(water, "water"));
    }

    @Test
    void plasticNeedsGasAndCoal() {
        Crafter p = crafter("chemical_plant", 0, 0, 0, "plastic");
        Node gas = put("tank", 0, 0, 1, Dir.NORTH);
        power(2, 0, 0);
        p.insert(c.items.id("coal"), 2);
        run(30);
        assertEquals(Status.NO_INPUT, p.status);
        fill(gas, "gas", 100);
        run(50);
        assertEquals(4, p.outputCount(0));
        assertEquals(60, in(gas, "gas"));
    }

    @Test
    void anotherRecipeOpensOtherPorts() {
        Crafter p = crafter("chemical_plant", 0, 1, 0, "cracking");
        Node light = put("pipe", 0, 1, 1, Dir.NORTH), below = put("pipe", 0, 0, 0, Dir.NORTH);
        fill(light, "light_oil", 200);
        fill(below, "water", 200);
        assertSame(light.boxes()[0].segment, p.boxes()[0].segment);
        assertSame(below.boxes()[0].segment, p.boxes()[1].segment);
        p.setRecipe(c.recipes.get("plastic"), (item, n) -> {});
        f.segments();
        assertNotSame(light.boxes()[0].segment, p.boxes()[0].segment, "light oil must not get into the gas");
        assertEquals(Box.CLOSED, p.boxes()[1].only());
        assertNotSame(below.boxes()[0].segment, p.boxes()[1].segment);
        assertEquals(50, in(light, "light_oil"), "what was in the machine is lost");
    }

    @Test
    void undergroundPipesMeetUnderOtherPipes() {
        Node a = put("pipe", 0, 0, 1, Dir.NORTH);
        put("tunnel", 0, 0, 0, Dir.NORTH);
        Node other = put("pipe", 0, 0, -3, Dir.NORTH);
        put("tunnel", 0, 0, -10, Dir.SOUTH);
        Node b = put("pipe", 0, 0, -11, Dir.NORTH);
        f.segments();
        assertSame(a.boxes()[0].segment, b.boxes()[0].segment);
        assertNotSame(a.boxes()[0].segment, other.boxes()[0].segment);
        f.remove(f.at(Pos.of(0, 0, -10)), (item, n) -> {});
        put("tunnel", 0, 0, -11 - 1, Dir.SOUTH);
        f.segments();
        assertNotSame(a.boxes()[0].segment, b.boxes()[0].segment, "too far");
    }

    @Test
    void fluidsInMachinesAreSaved(@TempDir Path dir) throws Exception {
        crafter("refinery", 0, 1, 0, "advanced_oil");
        put("tank", 0, 1, 1, Dir.NORTH);
        fill(f.at(Pos.of(0, 1, 1)), "crude_oil", 1234);
        f.deposits.set(Pos.of(5, 0, 5), c.oil, 777);
        put("pumpjack", 5, 1, 5, Dir.NORTH);
        power(2, 1, 2);
        run(40);
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        assertTrue(new RegionStore(dir).load(g).problems().isEmpty());
        g.segments();
        Crafter r = (Crafter) g.at(Pos.of(0, 1, 0));
        assertEquals("advanced_oil", r.recipe().name());
        assertEquals(1234 * FluidNode.UNIT, r.boxes()[0].segment.amount);
        for (int i = 0; i < 200; i++) {
            f.tick();
            g.tick();
        }
        for (Node n : f.nodes()) {
            Node m = g.at(n.pos);
            assertEquals(n.status, m.status);
            for (int i = 0; i < n.boxes().length; i++) assertEquals(n.boxes()[i].segment.amount, m.boxes()[i].segment.amount);
        }
        assertFalse(g.nodes().isEmpty());
    }

    @Test
    void aLockedRecipeStaysLockedAlthoughItsMachineIsKnown() {
        f.research.setTechs(java.util.List.of(new Research.Tech("t", java.util.List.of(), new int[]{1, 0}, 1, 1, 0, java.util.List.of("advanced_oil"))));
        assertTrue(f.unlocked(c.recipes.get("basic_oil")));
        assertFalse(f.unlocked(c.recipes.get("advanced_oil")));
        f.research.finish("t");
        assertTrue(f.unlocked(c.recipes.get("advanced_oil")));
    }
}
