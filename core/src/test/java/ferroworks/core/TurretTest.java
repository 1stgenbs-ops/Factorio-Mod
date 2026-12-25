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
        assertTrue(target.hits.size() >= 10, "shots with power: " + target.hits.size());
        assertEquals(LaserTurret.DAMAGE, target.hits.get(0));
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
            assertTrue(target.hits.size() >= 5, oils[i] + " bursts: " + target.hits.size());
            assertTrue(t.amount() < before, "oil is used up");
            damage[i] = target.hits.get(0);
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
}
