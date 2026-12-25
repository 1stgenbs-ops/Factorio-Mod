package ferroworks.core;

import ferroworks.core.node.Chest;
import ferroworks.core.node.Inserter;
import ferroworks.core.robot.LogisticChest;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Roboport;
import ferroworks.core.save.RegionStore;
import ferroworks.core.swarm.FlowField;
import ferroworks.core.swarm.Swarm;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Timings for the loads in the design document. Run with {@code gradlew :core:bench}. */
@Tag("bench")
class Bench {
    /** Runs a load and returns the middle and the 99th percentile in milliseconds. */
    static double[] time(String name, double target, int ticks, Runnable tick) {
        for (int i = 0; i < ticks; i++) tick.run();
        double[] ms = new double[ticks];
        for (int i = 0; i < ticks; i++) {
            long t = System.nanoTime();
            tick.run();
            ms[i] = (System.nanoTime() - t) / 1e6;
        }
        Arrays.sort(ms);
        double[] r = {ms[ticks / 2], ms[ticks * 99 / 100]};
        System.out.printf("%-46s median %.3f ms, p99 %.3f ms, target %.1f ms%n", name, r[0], r[1], target);
        return r;
    }

    @Test
    void belts() {
        for (boolean jammed : new boolean[]{false, true}) {
            Factory f = new Factory(TestCatalog.create());
            // 250 rows of 200 belts. Flowing rows are closed into loops so that they keep their items.
            for (int row = 0; row < 125; row++) {
                int z = row * 3;
                for (int x = 0; x < 199; x++) {
                    f.place("belt", Pos.of(x, 64, z), Dir.EAST);
                    f.place("belt", Pos.of(x + 1, 64, z + 1), Dir.WEST);
                }
                f.place("belt", Pos.of(199, 64, z), jammed ? Dir.EAST : Dir.SOUTH);
                f.place("belt", Pos.of(0, 64, z + 1), jammed ? Dir.WEST : Dir.NORTH);
            }
            for (int i = 0; i < 40; i++) {
                for (int row = 0; row < 125; row++) {
                    for (int x = 0; x < 200; x++) {
                        for (int l = 0; l < 2; l++) {
                            f.belts.put(f.belts.at(Pos.of(x, 64, row * 3)), l, 1);
                            f.belts.put(f.belts.at(Pos.of(x, 64, row * 3 + 1)), l, 1);
                        }
                    }
                }
                f.tick();
            }
            String name = (jammed ? "jammed belts, " : "moving belts, ") + f.belts.itemCount() + " items";
            assertTrue(time(name, 2, 1000, f::tick)[0] < 2);
            long t = System.nanoTime();
            f.remove(f.at(Pos.of(100, 64, 0)), (i, n) -> {});
            f.tick();
            System.out.printf("  one belt removed: %.3f ms%n", (System.nanoTime() - t) / 1e6);
        }
    }

    @Test
    void inserters() {
        for (boolean onBelts : new boolean[]{false, true}) {
            Factory f = new Factory(TestCatalog.create());
            for (int row = 0; row < 40; row++) {
                for (int i = 0; i < 200; i++) {
                    int z = row * 4;
                    if (onBelts) {
                        f.place("belt", Pos.of(i, 64, z), Dir.EAST);
                        f.place("belt", Pos.of(i, 64, z + 2), Dir.EAST);
                    } else {
                        ((Chest) f.place("chest", Pos.of(i, 64, z), Dir.NORTH)).insert(1, 2000);
                        f.place("chest", Pos.of(i, 64, z + 2), Dir.NORTH);
                    }
                    Inserter in = (Inserter) f.place("burner_inserter", Pos.of(i, 64, z + 1), Dir.SOUTH);
                    in.burner.item = f.catalog.items.id("coal");
                    in.burner.count = 1000;
                }
            }
            Runnable tick = () -> {
                if (onBelts) {
                    for (int row = 0; row < 40; row++) {
                        for (int l = 0; l < 2; l++) f.belts.put(f.belts.at(Pos.of(0, 64, row * 4)), l, 1);
                    }
                }
                f.tick();
            };
            assertTrue(time("8,000 inserters between " + (onBelts ? "belts" : "chests"), 2, 1000, tick)[0] < 4);
        }
    }

    @Test
    void biters() {
        SwarmTest.Field t = new SwarmTest.Field();
        t.ring(50, 78, 350);
        FlowField field = SwarmTest.field(t);
        Swarm s = new Swarm(field, t, t::hit);
        for (int i = 0; i < 200; i++) s.add(30 + i % 68, 10 + i / 68 * 2, 15, 69, 7);
        int[] tick = {0};
        double[] r = time("200 biters against a wall, path map every 1 s", 6, 1000, () -> {
            if (!field.running() && tick[0]++ % 20 == 0) field.start(new int[]{64, 64});
            field.work(2000);
            s.tick();
        });
        System.out.println("  walls broken: " + t.broken);
        assertTrue(r[1] < 6);
    }

    @Test
    void saving(@TempDir Path dir) throws Exception {
        Factory f = new Factory(TestCatalog.create());
        for (int z = 0; z < 250; z++) for (int x = 0; x < 200; x++) f.place("belt", Pos.of(x * 5, 64, z * 4), Dir.EAST);
        for (int k = 0; k < 5; k++) {
            for (var n : f.nodes()) for (int l = 0; l < 2; l++) f.belts.put(f.belts.at(n.pos), l, 1);
            for (int i = 0; i < 6; i++) f.tick();
        }
        RegionStore store = new RegionStore(dir);
        for (int i = 0; i < 5; i++) {
            f.tick();
            long t = System.nanoTime();
            store.save(f);
            System.out.printf("save of 50,000 belts and %d items: %.0f ms%n", f.belts.itemCount(), (System.nanoTime() - t) / 1e6);
        }
        long t = System.nanoTime();
        new RegionStore(dir).load(new Factory(TestCatalog.create()));
        System.out.printf("load: %.0f ms%n", (System.nanoTime() - t) / 1e6);
    }

    @Test
    void robots() {
        Factory f = new Factory(TestCatalog.create());
        // Sixteen roboports in a square, a thousand chests and two thousand robots that never run out of work.
        int plate = f.catalog.items.id("thing 0"), flyer = f.catalog.logisticRobot;
        for (int i = 1; i < 30; i++) f.catalog.items.id("thing " + i);
        for (int i = 0; i < 16; i++) ((Roboport) f.place("roboport", Pos.of(i % 4 * 50, 64, i / 4 * 50), Dir.NORTH)).insert(flyer, 125);
        LogisticChest.Role[] roles = {LogisticChest.Role.PASSIVE, LogisticChest.Role.REQUESTER, LogisticChest.Role.STORAGE, LogisticChest.Role.ACTIVE};
        for (int i = 0; i < 1000; i++) {
            LogisticChest c = (LogisticChest) f.place(roles[i % 4].category() + "_chest", Pos.of(i % 50 * 3 + 1, 65, i / 50 * 7 + 1), Dir.NORTH);
            for (int k = 0; k < 10; k++) {
                if (c.role == LogisticChest.Role.REQUESTER) c.request(k, plate + k * 3 + i % 3, 200);
                else c.insert(plate + k * 3 + i % 3, 200);
            }
        }
        java.util.List<LogisticChest> asking = f.nodes().stream().filter(n -> n instanceof LogisticChest c && c.role == LogisticChest.Role.REQUESTER).map(n -> (LogisticChest) n).toList();
        java.util.List<LogisticChest> giving = f.nodes().stream().filter(n -> n instanceof LogisticChest c && c.role == LogisticChest.Role.PASSIVE).map(n -> (LogisticChest) n).toList();
        Runnable tick = () -> {
            for (Roboport p : f.fleet.ports()) f.feed(p, p.demand - p.intake());
            for (int k = 0; k < 10; k++) {
                LogisticChest from = asking.get((int) ((f.time() * 7 + k) % asking.size())), to = giving.get((int) ((f.time() * 3 + k) % giving.size()));
                int item = plate + k * 3, n = Math.min(from.count(item), to.accepts(item));
                if (n > 0) to.insert(item, from.extract(item, n));
            }
            f.tick();
        };
        for (int i = 0; i < 1200; i++) tick.run();
        assertTrue(time("robots, " + f.fleet.robots().size() + " in the air", 1, 1000, tick)[0] < 1);
    }

    @Test
    void orders() {
        Factory f = new Factory(TestCatalog.create());
        ((Roboport) f.place("roboport", Pos.of(0, 64, 0), Dir.NORTH)).insert(f.catalog.constructionRobot, 100);
        // Nothing is there to build them with.
        for (int i = 0; i < 8000; i++) f.fleet.add(new Order(Order.Kind.BUILD, Pos.of(i % 100 - 50, 65 + i / 5000, i / 100 % 50), 1 + i % 30, 1, new byte[0]));
        assertTrue(time("8000 orders without material", 1, 1000, () -> {
            for (Roboport p : f.fleet.ports()) f.feed(p, p.demand - p.intake());
            f.tick();
        })[1] < 2);
    }
}
