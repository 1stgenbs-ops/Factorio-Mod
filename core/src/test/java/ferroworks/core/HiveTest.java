package ferroworks.core;

import ferroworks.core.node.Turret;
import ferroworks.core.swarm.Cell;
import ferroworks.core.swarm.Hive;
import ferroworks.core.swarm.Pollution;
import ferroworks.core.swarm.Species;
import ferroworks.core.swarm.Worm;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HiveTest {
    /** Land everywhere but in one column of cells, which has a gap far to the south. */
    static class Island implements Hive.World {
        int sea = 1000, gap = 1000;
        boolean watched = true;

        @Override
        public boolean land(long c) {
            return Cell.x(c) != sea || Cell.z(c) == gap;
        }

        @Override
        public boolean watched(long c) {
            return watched;
        }

        @Override
        public boolean free(long c) {
            return true;
        }
    }

    private static Factory burning() {
        Factory f = new Factory(TestCatalog.create());
        f.deposits.set(Pos.of(0, 63, 0), f.catalog.items.id("iron_ore"), 1_000_000);
        f.place("burner_drill", Pos.of(0, 64, 0), Dir.EAST).insert(f.catalog.items.id("coal"), 5);
        f.place("chest", Pos.of(1, 64, 0), Dir.EAST);
        return f;
    }

    @Test
    void workingMachinesPollute() {
        Factory f = burning();
        for (int i = 0; i < 20 * 20; i++) f.tick();
        long made = f.pollution.takeProduced();
        // 12 units per minute for 20 seconds, less what the first moment misses.
        assertEquals(4.0, made / (double) Pollution.UNIT, 0.25);
        assertTrue(f.pollution.at(Cell.at(0, 0)) > 3 * Pollution.UNIT);
        assertEquals(1, f.pollution.sources().size());
    }

    @Test
    void pollutionSpreadsEvenlyAndGoesAway() {
        Pollution p = new Pollution();
        p.ground = c -> 0;
        p.add(Cell.of(0, 0), 1000 * Pollution.UNIT);
        for (int t = 0; t < 20 * 60; t++) p.tick(List.of(), t);
        assertTrue(p.at(Cell.of(1, 0)) > 15 * Pollution.UNIT);
        assertEquals(p.at(Cell.of(1, 0)), p.at(Cell.of(0, -1)));
        long sum = 0;
        for (int x = -70; x <= 70; x++) for (int z = -70; z <= 70; z++) sum += p.at(Cell.of(x, z));
        assertEquals(1000 * Pollution.UNIT, sum);

        Pollution q = new Pollution();
        q.add(Cell.of(0, 0), 10 * Pollution.UNIT);
        for (int t = 0; t < 20 * 60 * 10; t++) q.tick(List.of(), t);
        assertEquals(0, q.size());
    }

    @Test
    void pollutedNestsSendGroupsToTheFactory() {
        Factory f = burning();
        for (int i = 0; i < 40; i++) f.tick();
        Hive h = new Hive(f.pollution, new Island());
        h.found(400, 10);
        for (int i = 0; i < 100; i++) h.second(true, true);
        assertTrue(h.groups().isEmpty(), "clean air wakes nobody");
        for (int i = 0; i < 900 && h.groups().isEmpty(); i++) {
            f.pollution.add(Cell.at(400, 10), Pollution.UNIT);
            h.second(true, true);
        }
        Hive.Group g = h.groups().iterator().next();
        assertEquals(5, g.waiting[Species.SMALL.ordinal()]);
        assertEquals(Cell.at(0, 0), g.target);
        for (int i = 0; i < 120; i++) h.walk(g);
        assertEquals(g.target, Cell.at(g.x, g.z));
    }

    @Test
    void nobodyIsSentWithoutWitnessesOrPeace() {
        Factory f = burning();
        for (int i = 0; i < 40; i++) f.tick();
        Island w = new Island();
        w.watched = false;
        Hive h = new Hive(f.pollution, w);
        Hive.Nest n = h.found(400, 10);
        for (int i = 0; i < 2000; i++) {
            f.pollution.add(n.cell(), Pollution.UNIT);
            h.second(false, true);
        }
        assertTrue(h.groups().isEmpty());
        assertEquals(5, n.waiting());
        w.watched = true;
        for (int i = 0; i < 100; i++) h.second(false, false);
        assertTrue(h.groups().isEmpty());
        h.second(false, true);
        assertEquals(1, h.groups().size());
    }

    @Test
    void groupsWalkAroundTheSea() {
        Factory f = burning();
        for (int i = 0; i < 40; i++) f.tick();
        Island w = new Island();
        w.sea = 5;
        w.gap = 9;
        Hive h = new Hive(f.pollution, w);
        Hive.Nest n = h.found(400, 10);
        for (int i = 0; i < 1200 && h.groups().isEmpty(); i++) {
            f.pollution.add(n.cell(), Pollution.UNIT);
            h.second(false, true);
        }
        Hive.Group g = h.groups().iterator().next();
        boolean crossed = false;
        for (int i = 0; i < 400; i++) {
            h.walk(g);
            if (Cell.at(g.x, g.z) == Cell.of(5, 9)) crossed = true;
            assertTrue(w.land(Cell.at(g.x, g.z)));
        }
        assertTrue(crossed);
        assertEquals(g.target, Cell.at(g.x, g.z));
    }

    @Test
    void evolutionBringsStrongerEnemies() {
        Random r = new Random(1);
        for (int i = 0; i < 1000; i++) assertEquals(Species.SMALL, Species.pick(0.1, r));
        int[] n = new int[Species.ALL.length];
        for (int i = 0; i < 80_000; i++) n[Species.pick(1, r).ordinal()]++;
        assertEquals(0, n[0]);
        // Two thirds bite and one third spits.
        assertEquals(0.125 * 2 / 3, n[1] / 80_000.0, 0.01);
        assertEquals(0.5 * 2 / 3, n[2] / 80_000.0, 0.01);
        assertEquals(0.375 * 2 / 3, n[3] / 80_000.0, 0.01);
        assertEquals(0, n[4]);
        assertEquals(0.125 / 3, n[5] / 80_000.0, 0.01);
        assertEquals(0.5 / 3, n[6] / 80_000.0, 0.01);
        assertEquals(0.375 / 3, n[7] / 80_000.0, 0.01);
        for (int i = 0; i < 1000; i++) {
            assertEquals(Worm.SMALL, Worm.pick(0.2, r));
            assertTrue(Worm.pick(0.6, r).ordinal() >= 1 && Worm.pick(0.6, r).ordinal() <= 2);
        }

        Hive h = new Hive(new Pollution(), new Island());
        h.remove(h.found(0, 0), true);
        assertEquals(0.002, h.evolution(), 1e-9);
        for (int i = 0; i < 3600; i++) h.second(true, false);
        assertEquals(0.0163, h.evolution(), 0.0005);
    }

    @Test
    void armourTakesTheEdgeOffHits() {
        assertEquals(5, Species.SMALL.afterArmour(5));
        assertEquals(0.9, Species.MEDIUM.afterArmour(5), 1e-9);
        assertEquals(3.6, Species.MEDIUM.afterArmour(8), 1e-9);
        assertTrue(Species.GIANT.afterArmour(5) > 0 && Species.GIANT.afterArmour(5) < 0.2);
    }

    @Test
    void recordsSurviveSaving() throws Exception {
        Factory f = burning();
        for (int i = 0; i < 40; i++) f.tick();
        Hive h = new Hive(f.pollution, new Island());
        Hive.Nest n = h.found(400, 10);
        h.found(500, 10).y = 70;
        n.worms = true;
        h.seen.add(7L);
        for (int i = 0; i < 1200 && h.groups().isEmpty(); i++) {
            f.pollution.add(n.cell(), Pollution.UNIT);
            h.second(true, true);
        }
        Hive.Group g = h.groups().iterator().next();
        assertNotNull(g.release());
        ByteArrayOutputStream a = new ByteArrayOutputStream(), b = new ByteArrayOutputStream();
        h.save(new DataOutputStream(a));
        Hive l = new Hive(new Pollution(), new Island());
        l.load(new DataInputStream(new ByteArrayInputStream(a.toByteArray())));
        l.save(new DataOutputStream(b));
        assertEquals(a.size(), b.size());
        assertEquals(h.evolution(), l.evolution());
        assertEquals(2, l.nests().size());
        assertEquals(g.size(), l.group(g.id).size());
        assertEquals(0, l.group(g.id).out[0]);
        assertTrue(l.seen.contains(7L));
        assertTrue(l.nest(n.id).worms);
    }

    /** Worlds from before there were spitters know four species. */
    @Test
    void recordsOfTheFirstFormatStillLoad() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(1);
        new Pollution().save(out);
        out.writeDouble(0.4);
        out.writeLong(9);
        out.writeInt(100);
        out.writeInt(0);
        out.writeInt(1);
        out.writeLong(3);
        for (int v : new int[]{400, 10, 70, 350}) out.writeInt(v);
        out.writeLong(0);
        for (int v : new int[]{1, -1, 4, 3, 2, 1}) out.writeInt(v);
        out.writeInt(1);
        out.writeLong(5);
        for (int v : new int[]{300, 10}) out.writeInt(v);
        out.writeLong(Cell.at(0, 0));
        for (int v : new int[]{0, 6, 0, 0, 1}) out.writeInt(v);
        Hive h = new Hive(new Pollution(), new Island());
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        h.load(in);
        assertEquals(0, in.available());
        assertEquals(10, h.nest(3).waiting());
        assertFalse(h.nest(3).worms);
        assertEquals(7, h.group(5).size());
    }

    /** One enemy that stands still. */
    static class Dummy implements Factory.Foes {
        int health = 15, shots;

        @Override
        public int find(long pos, int range) {
            return health > 0 ? 1 : 0;
        }

        @Override
        public boolean valid(int foe, long pos, int range) {
            return health > 0;
        }

        @Override
        public void hit(int foe, int damage, Turret by) {
            shots++;
            health -= damage;
            if (health <= 0) by.lost();
        }
    }

    @Test
    void turretsShootWhileTheyHaveMagazines() {
        Factory f = new Factory(TestCatalog.create());
        int magazine = f.catalog.items.id("magazine");
        Turret t = (Turret) f.place("turret", 0, Dir.NORTH);
        Dummy d = new Dummy();
        f.foes = d;
        for (int i = 0; i < 20; i++) f.tick();
        assertEquals(0, d.shots);
        assertEquals(0, t.accepts(f.catalog.items.id("coal")));
        assertEquals(10, t.accepts(magazine));
        t.insert(magazine, 2);
        for (int i = 0; i < 20; i++) f.tick();
        assertEquals(3, d.shots);
        assertEquals(7, t.rounds());
        d.health = 100_000;
        for (int i = 0; i < 100; i++) f.tick();
        assertEquals(20, d.shots);
        assertEquals(0, t.count);
        assertEquals(0, t.foe());
        assertFalse(f.hurt(t, 199));
        assertTrue(f.hurt(t, 1));
    }

    @Test
    void routeIsNullWithoutLand() {
        Factory f = burning();
        for (int i = 0; i < 40; i++) f.tick();
        Island w = new Island();
        w.sea = 5;
        Hive h = new Hive(f.pollution, w);
        Hive.Nest n = h.found(400, 10);
        for (int i = 0; i < 1200; i++) {
            f.pollution.add(n.cell(), Pollution.UNIT);
            h.second(false, true);
        }
        assertTrue(h.groups().isEmpty());
        assertNull(h.group(1));
    }
}
