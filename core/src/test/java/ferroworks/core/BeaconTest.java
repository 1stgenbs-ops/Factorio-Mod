package ferroworks.core;

import ferroworks.core.Shape.Size;
import ferroworks.core.node.Beacon;
import ferroworks.core.node.Body;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Beacons, which share their cards with the machines around them. */
class BeaconTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);
    final int speed = c.items.id("speed_card"), fast = c.items.id("speed_card_3"), saving = c.items.id("efficiency_card"), extra = c.items.id("productivity_card");

    Crafter assembler(int x, int y, int z) {
        Crafter a = (Crafter) f.place("assembler_2", Pos.of(x, y, z), Dir.NORTH);
        a.setRecipe(c.recipes.get("gear"), (item, n) -> {});
        return a;
    }

    Beacon beacon(int x, int y, int z, int card, int n) {
        Beacon b = (Beacon) f.place("beacon", Pos.of(x, y, z), Dir.NORTH);
        assertEquals(n, b.addCards(f, card, n));
        return b;
    }

    /** Lets time pass, with a cable to every beacon. */
    static void run(Factory f, int ticks) {
        for (int i = 0; i < ticks; i++) {
            for (Beacon b : f.beacons()) f.feed(b, b.intakeLimit() - b.intake());
            f.tick();
        }
    }

    @Test
    void sharesItsCards() {
        Crafter a = assembler(3, 3, -3), far = assembler(4, 0, 0);
        Beacon b = beacon(0, 0, 0, speed, 2);
        assertEquals(1000, a.cardSpeed(), "nothing without power");
        run(f, 41);
        assertTrue(b.on());
        assertEquals(List.of(a), b.machines());
        assertEquals(1600, a.cardSpeed());
        assertEquals(2500, a.cardPower());
        assertEquals(1200, a.speed());
        assertEquals(1, a.beacons());
        assertEquals(1000, far.cardSpeed());
        assertEquals(480_000 / 20, b.demand);
        a.addCards(f, speed, 1);
        assertEquals(1800, a.cardSpeed(), "its own cards count as well");
        b.takeCards(speed, 1);
        run(f, 1);
        assertEquals(1500, a.cardSpeed());
        f.remove(b, (item, n) -> {});
        run(f, 1);
        assertEquals(1200, a.cardSpeed());
        assertEquals(0, a.beacons());
    }

    @Test
    void severalAddLessAndLess() {
        Crafter a = assembler(0, 0, 0);
        for (int i = 0; i < 4; i++) beacon(i - 1, 1, 0, speed, 2);
        run(f, 41);
        assertEquals(4, a.beacons());
        assertEquals(1000 + 4 * 600 / 2, a.cardSpeed());
        beacon(3, 0, 0, fast, 2);
        run(f, 41);
        assertEquals(1000 + (int) Math.round((4 * 600 + 1500) / Math.sqrt(5)), a.cardSpeed());
    }

    @Test
    void savesPowerDownToTheLimit() {
        Crafter a = assembler(0, 0, 0);
        beacon(1, 0, 0, saving, 2);
        run(f, 41);
        assertEquals(200, a.cardPower());
        assertEquals(3000 / 5, a.pollution());
    }

    @Test
    void takesNoProductivity() {
        Beacon b = (Beacon) f.place("beacon", Pos.of(0, 0, 0), Dir.NORTH);
        assertEquals(0, b.addCards(f, extra, 1));
        run(f, 3);
        assertSame(Node.Status.NO_CARDS, b.status);
        assertEquals(0, b.demand);
        b.addCards(f, speed, 1);
        run(f, 3);
        assertSame(Node.Status.IDLE, b.status, "nobody is there");
        assertEquals(0, b.demand);
        Map<Integer, Integer> got = new HashMap<>();
        f.remove(b, (item, n) -> got.merge(item, n, Integer::sum));
        assertEquals(Map.of(speed, 1), got);
    }

    @Test
    void stopsWithoutPower() {
        Crafter a = assembler(0, 0, 0);
        Beacon b = beacon(1, 0, 0, speed, 2);
        run(f, 41);
        assertEquals(1600, a.cardSpeed());
        for (int i = 0; i < 40; i++) f.tick();
        assertFalse(b.on());
        assertEquals(1000, a.cardSpeed());
        assertSame(Node.Status.NO_POWER, b.status);
        run(f, 41);
        assertEquals(1600, a.cardSpeed());
    }

    @Test
    void reachesBigMachinesByAnyBlock() {
        Body body = BigTest.build(f, "blast_furnace", Pos.of(20, 0, 0), Dir.NORTH, new Size(5, 5, 5));
        Crafter k = (Crafter) body.control;
        int alone = k.speed();
        long corner = body.at(4, 4, 4);
        Beacon b = beacon(Pos.x(corner) + 2, Pos.y(corner) + 3, Pos.z(corner) + 3, speed, 2);
        assertFalse(Beacon.reaches(b.proto, b.pos, k.pos));
        run(f, 41);
        assertEquals(List.of(k), b.machines());
        assertEquals(alone * 16 / 10, k.speed());
        f.remove(f.at(body.at(0, 0, 0)), (item, n) -> {});
        run(f, 21);
        assertEquals(List.of(), b.machines(), "it fell apart");
    }

    @Test
    void helpsMachinesThatComeLater() {
        Beacon b = beacon(-3, 0, 0, speed, 2);
        Crafter a = assembler(-3, 1, 0);
        run(f, 41);
        assertEquals(1600, a.cardSpeed());
        Crafter better = (Crafter) f.swap(a, c.protos.get("assembler_3"), Dir.NORTH, false, (item, n) -> {});
        run(f, 1);
        assertEquals(1250 * 16 / 10, better.speed());
        assertEquals("gear", better.recipe().name());
        assertEquals(List.of(better), b.machines());
    }

    @Test
    void helpsHalls() {
        Catalog c = TestCatalog.create();
        c.add(Proto.control("hall", "crafting").slots(2));
        Factory f = new Factory(c);
        Crafter hall = FactoryTest.hall(f);
        f.segments();
        int alone = hall.speed();
        Beacon b = (Beacon) f.place("beacon", Pos.add(hall.pos, 0, 3, 0), Dir.NORTH);
        b.addCards(f, speed, 2);
        run(f, 41);
        assertEquals(List.of(hall), b.machines(), "its machines do not count for themselves");
        assertEquals(alone * 16 / 10, hall.speed());
    }

    @Test
    void goesOnAfterLoading(@TempDir Path dir) throws IOException {
        Crafter a = assembler(0, 0, 0);
        beacon(1, 0, 0, speed, 2);
        beacon(0, 1, 0, fast, 1);
        run(f, 47);
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        assertEquals(2, g.beacons().size());
        Crafter b = (Crafter) g.at(a.pos);
        assertEquals(a.speed(), b.speed());
        assertEquals(a.watts(), b.watts());
        for (Factory h : new Factory[]{f, g}) for (int i = 0; i < 30; i++) h.tick();
        assertEquals(f.beacons().getFirst().on(), g.beacons().getFirst().on());
        assertEquals(a.speed(), b.speed());
    }
}
