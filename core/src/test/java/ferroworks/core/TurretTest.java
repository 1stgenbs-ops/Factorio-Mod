package ferroworks.core;

import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.Node.Status;
import ferroworks.core.node.Turret;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Laser turrets that shoot with electricity and flamethrower turrets that burn oil. */
class TurretTest {
    @TempDir
    Path dir;

    /** An enemy that never dies and notes every hit. */
    static class Target implements Factory.Foes {
        final List<Integer> hits = new ArrayList<>();

        @Override
        public int find(long pos, int range) {
            return 1;
        }

        @Override
        public boolean valid(int foe, long pos, int range) {
            return true;
        }

        @Override
        public void hit(int foe, int damage, Turret by) {
            hits.add(damage);
        }
    }

    static void run(Factory f, int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    @Test
    void laserTurretsNeedPowerAndSpendItOnShots() {
        Factory f = new Factory(TestCatalog.create());
        LaserTurret t = (LaserTurret) f.place("laser_turret", FactoryTest.p(0, 0), Dir.NORTH);
        Target target = new Target();
        f.foes = target;
        run(f, 40);
        assertEquals(0, target.hits.size(), "without power it does not shoot");
        assertEquals(Status.NO_POWER, t.status);
        assertEquals(0, t.accepts(f.catalog.items.id("magazine")), "it takes no magazines");

        for (int i = 0; i < 200; i++) {
            f.feed(t, Math.max(0, t.demand - t.intake()));
            f.tick();
        }
        assertTrue(target.hits.size() >= 100, "the beam burns on every tick with power: " + target.hits.size());
        assertEquals(LaserTurret.DAMAGE, target.hits.stream().mapToInt(Integer::intValue).limit(LaserTurret.SHOT_TICKS).sum(),
                "twelve ticks of the beam do the damage of one old shot");
        assertTrue(t.charge() <= LaserTurret.CAPACITY);
    }

    @Test
    void laserTurretsJoinTheNetworkOfAPole() {
        Factory f = new Factory(TestCatalog.create());
        f.place("pole", FactoryTest.p(0, 0), Dir.NORTH);
        LaserTurret t = (LaserTurret) f.place("laser_turret", FactoryTest.p(1, 0), Dir.NORTH);
        run(f, 2);
        assertEquals(1, f.nets().size());
        assertTrue(f.nets().iterator().next().consumers.contains(t), "the laser turret is a consumer");
    }

    @Test
    void flamethrowerTurretsBurnOilAndRefinedOilHitsHarder() {
        int[] damage = new int[3];
        String[] oils = {"crude_oil", "heavy_oil", "light_oil"};
        for (int i = 0; i < oils.length; i++) {
            Factory f = new Factory(TestCatalog.create());
            FlameTurret t = (FlameTurret) f.place("flamethrower_turret", FactoryTest.p(0, 0), Dir.NORTH);
            Target target = new Target();
            f.foes = target;
            run(f, 2);
            assertEquals(Status.NO_FUEL, t.status);
            t.boxes()[0].segment.fill(f.catalog.fluids.id(oils[i]), 50_000);
            long before = t.amount();
            run(f, 60);
            assertTrue(target.hits.size() >= 30, oils[i] + " stream ticks: " + target.hits.size());
            assertTrue(t.amount() < before, "oil is used up");
            damage[i] = target.hits.stream().mapToInt(Integer::intValue).limit(FlameTurret.BURST_TICKS).sum();
        }
        assertEquals(FlameTurret.DAMAGE, damage[0]);
        assertTrue(damage[1] > damage[0], "heavy oil hits harder than crude oil");
        assertTrue(damage[2] > damage[1], "light oil hits hardest");
    }

    @Test
    void flamethrowerTurretsTakeOnlyOil() {
        Factory f = new Factory(TestCatalog.create());
        FlameTurret t = (FlameTurret) f.place("flamethrower_turret", FactoryTest.p(0, 0), Dir.NORTH);
        f.place("pipe", FactoryTest.p(1, 0), Dir.NORTH);
        run(f, 1);
        var segment = t.boxes()[0].segment;
        assertEquals(0, segment.room(f.catalog.fluids.id("water")), "no water");
        assertEquals(0, segment.room(f.catalog.fluids.id("steam")), "no steam");
        for (String oil : List.of("crude_oil", "heavy_oil", "light_oil")) assertTrue(t.boxes()[0].allows(f.catalog.fluids.id(oil)), oil);
        assertEquals(4, t.boxes()[0].ports.length, "pipes connect on every side");
    }

    @Test
    void newTurretsAndOldGunTurretsSurviveSaving() throws IOException {
        Factory a = new Factory(TestCatalog.create());
        LaserTurret laser = (LaserTurret) a.place("laser_turret", FactoryTest.p(0, 0), Dir.NORTH);
        laser.charge(1_000_000);
        FlameTurret flame = (FlameTurret) a.place("flamethrower_turret", FactoryTest.p(3, 0), Dir.NORTH);
        Turret gun = (Turret) a.place("turret", FactoryTest.p(6, 0), Dir.NORTH);
        gun.insert(a.catalog.items.id("magazine"), 4);
        run(a, 1);
        flame.boxes()[0].segment.fill(a.catalog.fluids.id("heavy_oil"), 40_000);
        assertEquals(40_000, flame.amount(), "filled before save");
        new RegionStore(dir).save(a);
        assertEquals(40_000, flame.amount(), "still filled after save");

        Factory b = new Factory(TestCatalog.create());
        RegionStore.Report r = new RegionStore(dir).load(b);
        assertTrue(r.problems().isEmpty(), r.problems().toString());
        LaserTurret l2 = (LaserTurret) b.at(FactoryTest.p(0, 0));
        FlameTurret f2 = (FlameTurret) b.at(FactoryTest.p(3, 0));
        Turret g2 = (Turret) b.at(FactoryTest.p(6, 0));
        assertEquals(laser.charge(), l2.charge());
        b.segments();
        assertEquals(40_000, f2.amount());
        assertEquals("heavy_oil", b.catalog.fluids.name(f2.fuel()));
        assertEquals(4, g2.count);
        assertFalse(g2.needsElectricity());
    }

    /** Counts the ticks on which an enemy is still there, and lets tests take it away. */
    static final class Removable extends Target {
        boolean there = true;

        @Override
        public int find(long pos, int range) {
            return there ? 1 : 0;
        }

        @Override
        public boolean valid(int foe, long pos, int range) {
            return there;
        }
    }

    @Test
    void laserBeamBurnsOnEveryTickAndDrawsItsPowerEveryTick() {
        Factory f = new Factory(TestCatalog.create());
        LaserTurret t = (LaserTurret) f.place("laser_turret", FactoryTest.p(0, 0), Dir.NORTH);
        Target target = new Target();
        f.foes = target;
        t.charge(LaserTurret.CAPACITY);
        for (int i = 0; i < 10 && !t.firing(); i++) {
            f.feed(t, Math.max(0, t.demand - t.intake()));
            f.tick();
        }
        assertTrue(t.firing(), "it finds the enemy and starts the beam");
        target.hits.clear();
        int shots0 = t.shots();
        int ticks = 120;
        long fed = 0;
        int beaming = 0;
        for (int i = 0; i < ticks; i++) {
            long give = Math.max(0, t.demand - t.intake());
            f.feed(t, give);
            fed += give;
            f.tick();
            if (t.firing()) beaming++;
            assertTrue(t.firing(), "the beam stays on without gaps at tick " + i);
        }
        assertEquals(ticks, beaming);
        assertEquals(ticks, target.hits.size(), "damage on every tick");
        assertEquals(shots0 + ticks, t.shots(), "the beam counts every tick");
        assertEquals(Status.WORKING, t.status);
        // About 66,667 J per tick of the beam, besides the standby drain and the refilling of the capacitor.
        long beam = (long) ticks * LaserTurret.BEAM_TICK_JOULES;
        assertTrue(fed >= beam && fed <= beam + ticks * 3_000L + LaserTurret.CAPACITY, "fed " + fed + " for a beam of " + beam);
        int damage = target.hits.stream().mapToInt(Integer::intValue).sum();
        int expected = ticks * LaserTurret.DAMAGE / LaserTurret.SHOT_TICKS;
        assertTrue(Math.abs(damage - expected) <= 1, "damage " + damage + ", expected " + expected);
        for (int d : target.hits) assertTrue(d >= 4 && d <= 5, "smooth damage per tick: " + d);
    }

    @Test
    void laserBeamStopsWithoutPowerOrTargetAndKeepsItsStateWhenSaved() throws IOException {
        Factory f = new Factory(TestCatalog.create());
        LaserTurret t = (LaserTurret) f.place("laser_turret", FactoryTest.p(0, 0), Dir.NORTH);
        Removable target = new Removable();
        f.foes = target;
        t.charge(LaserTurret.CAPACITY);
        run(f, 5);
        assertTrue(t.firing(), "beaming from its capacitor");
        // The target is gone: the beam stops.
        target.there = false;
        run(f, 12);
        assertEquals(0, t.foe(), "no enemy");
        assertFalse(t.firing(), "beam off without a target");
        assertEquals(Status.IDLE, t.status);
        target.there = true;
        run(f, 6);
        assertTrue(t.firing(), "beaming again");
        int hits = target.hits.size(), shots = t.shots();
        // Saved while beaming, and loaded again.
        new RegionStore(dir).save(f);
        Factory b = new Factory(TestCatalog.create());
        RegionStore.Report r = new RegionStore(dir).load(b);
        assertTrue(r.problems().isEmpty(), r.problems().toString());
        LaserTurret l2 = (LaserTurret) b.at(FactoryTest.p(0, 0));
        assertEquals(t.charge(), l2.charge());
        assertEquals(shots, l2.shots());
        assertFalse(l2.firing(), "a loaded turret beams again only after it finds its enemy");
        // Without power the capacitor runs dry and the beam stops.
        long before = t.charge();
        run(f, 40);
        assertTrue(t.charge() < before, "the capacitor runs down without power");
        run(f, 40);
        assertFalse(t.firing(), "beam off without power");
        assertTrue(t.status == Status.NO_POWER || t.status == Status.LOW_POWER, "status " + t.status);
        assertTrue(target.hits.size() > hits, "it beamed while the capacitor lasted");
        int stopped = target.hits.size();
        run(f, 20);
        assertEquals(stopped, target.hits.size(), "no damage without power");
    }

    @Test
    void flamethrowerStreamBurnsOnEveryTickAndUsesOilSteadily() {
        Factory f = new Factory(TestCatalog.create());
        FlameTurret t = (FlameTurret) f.place("flamethrower_turret", FactoryTest.p(0, 0), Dir.NORTH);
        Removable target = new Removable();
        f.foes = target;
        run(f, 1);
        t.boxes()[0].segment.fill(f.catalog.fluids.id("crude_oil"), 90_000);
        for (int i = 0; i < 10 && !t.spraying(); i++) f.tick();
        assertTrue(t.spraying(), "it finds the enemy and starts the stream");
        target.hits.clear();
        long before = t.amount();
        int ticks = 60;
        for (int i = 0; i < ticks; i++) {
            f.tick();
            assertTrue(t.spraying(), "the stream stays on without gaps at tick " + i);
        }
        assertEquals(ticks, target.hits.size(), "damage on every tick");
        assertEquals(before - ticks * FlameTurret.STREAM_TICK, t.amount(), "oil per tick");
        int damage = target.hits.stream().mapToInt(Integer::intValue).sum();
        assertEquals(ticks * FlameTurret.DAMAGE / FlameTurret.BURST_TICKS, damage, "same damage over time as the old bursts");
        target.there = false;
        run(f, 12);
        assertFalse(t.spraying(), "stream off without a target");
        long left = t.amount();
        target.there = true;
        run(f, 6);
        assertTrue(t.spraying(), "spraying again");
        // Drain the oil.
        t.boxes()[0].segment.drain(t.amount());
        run(f, 2);
        assertFalse(t.spraying(), "stream off without oil");
        assertEquals(Status.NO_FUEL, t.status);
        assertTrue(left > 0);
    }
}
