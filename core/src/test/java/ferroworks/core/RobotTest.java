package ferroworks.core;

import ferroworks.core.node.Chest;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.robot.Fleet;
import ferroworks.core.robot.Flight;
import ferroworks.core.robot.LogisticChest;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Robot;
import ferroworks.core.robot.Roboport;
import ferroworks.core.robot.Site;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Roboports, logistic chests and both kinds of robots. */
class RobotTest {
    @TempDir
    Path dir;
    Factory f = new Factory(TestCatalog.create());
    final Catalog c = f.catalog;
    final int plate = c.items.id("iron_plate"), gear = c.items.id("gear"), flyer = c.logisticRobot, builder = c.constructionRobot, kit = c.repairKit;
    final Map<Integer, Integer> ground = new HashMap<>();

    /** A world in which every item is the block of the same name, and everything takes its place at once. */
    final class World implements Site {
        final Factory f;
        boolean blocked;
        int fills;

        World(Factory f) {
            this.f = f;
        }

        @Override
        public Result look(Order o) {
            if (blocked) return Result.LATER;
            Node n = f.at(o.pos);
            return switch (o.kind) {
                case BUILD -> n == null ? Result.DONE : Result.POINTLESS;
                default -> n != null ? Result.DONE : Result.POINTLESS;
            };
        }

        @Override
        public Result work(Order o, Node.ItemSink back) {
            Result r = look(o);
            if (r != Result.DONE) return r;
            Node n = f.at(o.pos);
            switch (o.kind) {
                case BUILD -> f.place(c.items.name(o.item), o.pos, Dir.NORTH);
                case REMOVE -> {
                    f.remove(n, back);
                    back.accept(c.items.id(n.proto.name()), 1);
                }
                case UPGRADE -> {
                    f.swap(n, c.protos.get(c.items.name(o.item)), n.dir, false, back);
                    back.accept(c.items.id(n.proto.name()), 1);
                }
                case FILL -> fills += o.count;
            }
            return r;
        }

        @Override
        public void drop(long pos, int item, int count) {
            ground.merge(item, count, Integer::sum);
        }
    }

    {
        f.fleet.site = new World(f);
    }

    static long p(int x, int z) {
        return Pos.of(x, 64, z);
    }

    Roboport port(int x, int z, int flyers, int builders) {
        Roboport r = (Roboport) f.place("roboport", p(x, z), Dir.NORTH);
        if (flyers > 0) r.insert(flyer, flyers);
        if (builders > 0) r.insert(builder, builders);
        return r;
    }

    LogisticChest chest(LogisticChest.Role role, int x, int z) {
        return (LogisticChest) f.place(role.category() + "_chest", p(x, z), Dir.NORTH);
    }

    static void run(Factory f, int ticks) {
        for (int i = 0; i < ticks; i++) {
            for (Roboport r : f.fleet.ports()) f.feed(r, Math.max(0, r.demand - r.intake()));
            f.tick();
        }
    }

    void run(int ticks) {
        run(f, ticks);
    }

    /** Ticks until something is true. */
    int until(int most, java.util.function.BooleanSupplier done) {
        for (int i = 0; i < most; i++) {
            if (done.getAsBoolean()) return i;
            run(1);
        }
        throw new AssertionError("not after " + most + " ticks");
    }

    /** Every item, wherever it is. */
    static int total(Factory f, int item) {
        int[] n = new int[1];
        for (Node node : f.nodes()) node.drops(f, (i, k) -> n[0] += i == item ? k : 0);
        for (Robot r : f.fleet.robots()) {
            if (r.kind == item) n[0]++;
            if (r.load() != null && r.load().item() == item) n[0] += r.load().count();
        }
        return n[0];
    }

    @Test
    void roboportStoresElectricity() {
        Roboport r = port(0, 0, 0, 0);
        f.tick();
        assertEquals(Status.NO_POWER, r.status);
        run(20);
        assertEquals(20 * (2_100_000 - 50_000) / 20, r.energy(), 110_000);
        run(1100);
        assertEquals(Roboport.BUFFER, r.energy(), 3000);
        assertEquals(Status.IDLE, r.status);
        // Only what it needs itself from now on.
        assertEquals(2500, r.demand);
        for (int i = 0; i < 100; i++) f.tick();
        assertEquals(Roboport.BUFFER - 100 * 2500, r.energy(), 3000);
    }

    @Test
    void requesterGetsWhatItAsksFor() {
        Roboport r = port(0, 0, 10, 0);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 10, 0), to = chest(LogisticChest.Role.REQUESTER, -10, 0);
        from.insert(plate, 100);
        to.request(0, plate, 30);
        run(100);
        assertTrue(f.fleet.robots().size() == 10, "all are on their way");
        until(4000, () -> to.count(plate) == 30);
        run(400);
        assertEquals(30, to.count(plate));
        assertEquals(70, from.count(plate));
        until(1000, () -> f.fleet.robots().isEmpty());
        assertEquals(10, total(f, flyer));
        // It asks again as soon as something is taken out.
        to.extract(plate, 5);
        until(1500, () -> to.count(plate) == 30);
        // And not at all when nothing is there.
        to.request(1, gear, 10);
        run(300);
        assertEquals(new Fleet.Crew(10, 10), f.fleet.crew(r.robotNet(), false));
    }

    @Test
    void robotFliesAsFastAsItShould() {
        port(0, 0, 1, 0);
        run(50);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 0, 5), to = chest(LogisticChest.Role.REQUESTER, 0, 20);
        from.insert(plate, 1);
        to.request(0, plate, 1);
        int slow = until(1000, () -> to.count(plate) == 1);
        // Twenty blocks at three blocks a second, and up to half a second to notice it.
        assertEquals(134, slow, 12);
        f.research.setTechs(List.of(new Research.Tech("speed", List.of(), new int[]{1, 0}, 1, 1, 0, 0, 100, 3, false, List.of())));
        f.research.finish("speed");
        until(1000, () -> f.fleet.robots().isEmpty());
        from.insert(plate, 4);
        to.request(0, plate, 5);
        int fast = until(1000, () -> to.count(plate) == 5);
        assertEquals(67, fast, 12);
    }

    @Test
    void chestsAreUsedInOrder() {
        port(0, 0, 20, 0);
        LogisticChest passive = chest(LogisticChest.Role.PASSIVE, 1, 0), storage = chest(LogisticChest.Role.STORAGE, 10, 0),
                active = chest(LogisticChest.Role.ACTIVE, 20, 0), buffer = chest(LogisticChest.Role.BUFFER, 5, 5);
        for (LogisticChest c : List.of(passive, storage, active, buffer)) c.insert(plate, 5);
        LogisticChest to = chest(LogisticChest.Role.REQUESTER, 0, 1);
        // Only the active one gives something, and the rest of it goes to the storage chest.
        to.request(0, plate, 3);
        run(1200);
        assertEquals(List.of(5, 7, 0, 5, 3), Stream.of(passive, storage, active, buffer, to).map(c -> c.count(plate)).toList());
        to.request(0, plate, 12);
        run(1200);
        assertEquals(List.of(3, 0, 0, 5, 12), Stream.of(passive, storage, active, buffer, to).map(c -> c.count(plate)).toList());
        // Buffers only on request, and before passive ones.
        to.setFromBuffers(true);
        to.request(0, plate, 18);
        run(1200);
        assertEquals(List.of(2, 0, 0, 0, 18), Stream.of(passive, storage, active, buffer, to).map(c -> c.count(plate)).toList());
        // What is not asked for any more leaves the chest only when the player wants that.
        to.request(0, plate, 4);
        run(400);
        assertEquals(18, to.count(plate));
        to.setClears(true);
        run(1500);
        assertEquals(4, to.count(plate));
        assertEquals(14, storage.count(plate));
    }

    @Test
    void storageChestsAreChosen() {
        port(0, 0, 10, 0);
        LogisticChest near = chest(LogisticChest.Role.STORAGE, 3, 0), some = chest(LogisticChest.Role.STORAGE, 8, 0), only = chest(LogisticChest.Role.STORAGE, 15, 0),
                active = chest(LogisticChest.Role.ACTIVE, 0, 3);
        some.insert(gear, 1);
        only.setFilter(plate);
        active.insert(plate, 6);
        active.insert(gear, 6);
        run(1200);
        assertEquals(6, only.count(plate));
        assertEquals(7, some.count(gear));
        active.insert(c.items.id("coal"), 6);
        run(1200);
        assertEquals(6, near.count(c.items.id("coal")));
        assertEquals(0, active.count(gear) + active.count(plate) + active.count(c.items.id("coal")));
    }

    @Test
    void chestNeverGetsMoreThanFits() {
        port(0, 0, 50, 0).insert(flyer, 50);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 6, 0), to = chest(LogisticChest.Role.REQUESTER, -6, 0);
        from.insert(plate, 500);
        from.insert(gear, 500);
        to.limit = 2;
        to.request(0, plate, 500);
        to.request(1, gear, 500);
        run(3000);
        assertEquals(2 * 64, to.count(plate) + to.count(gear));
        until(1000, () -> f.fleet.robots().isEmpty());
        assertEquals(1000, total(f, plate) + total(f, gear));
    }

    @Test
    void robotsChargeOnTheWay() {
        // A line of roboports whose areas just touch. The way is much longer than a battery lasts.
        for (int i = 0; i < 9; i++) port(i * 51, 0, i == 0 ? 6 : 0, 0);
        run(200);
        assertEquals(1, f.fleet.nets().size());
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 0, 5), to = chest(LogisticChest.Role.REQUESTER, 408, 5);
        from.insert(plate, 6);
        to.request(0, plate, 6);
        int longest = 0, least = Robot.BATTERY;
        boolean charged = false;
        for (int t = 0; to.count(plate) < 6; t++) {
            assertTrue(t < 5000, "takes too long");
            run(1);
            for (Robot r : f.fleet.robots()) {
                least = Math.min(least, r.energy());
                charged |= r.charging();
            }
        }
        assertTrue(charged, "nobody has charged");
        assertTrue(least > 0, "a battery was empty");
    }

    @Test
    void moreRobotsThanPadsWait() {
        Roboport r = port(0, 0, 30, 0);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 24, 0), to = chest(LogisticChest.Role.REQUESTER, -24, 0);
        from.insert(plate, 2000);
        to.request(0, plate, 2000);
        int most = 0, waiting = 0;
        for (int t = 0; t < 6000; t++) {
            run(1);
            most = Math.max(most, r.charging());
            waiting = Math.max(waiting, r.waiting());
        }
        assertEquals(4, most);
        assertTrue(waiting > 0);
        assertEquals(Status.WORKING, r.status);
        to.request(0, 0, 0);
        until(3000, () -> f.fleet.robots().isEmpty());
        assertEquals(30, r.count[0]);
        assertEquals(2000, total(f, plate));
    }

    @Test
    void robotsWithoutRoboportFindAnotherOne() {
        Roboport a = port(0, 0, 10, 0), b = port(40, 0, 0, 0);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 5, 0), to = chest(LogisticChest.Role.REQUESTER, 50, 0);
        from.insert(plate, 300);
        to.request(0, plate, 300);
        run(300);
        int[] left = new int[1];
        f.remove(a, (item, n) -> left[0] += item == flyer ? n : 0);
        run(3000);
        assertEquals(10 - left[0], b.count[0] + f.fleet.robots().size());
        assertEquals(300, total(f, plate));
        // The last one is gone. Everything falls down.
        run(100);
        f.remove(b, (item, n) -> ground.merge(item, n, Integer::sum));
        run(4000);
        assertTrue(f.fleet.robots().isEmpty());
        assertEquals(10 - left[0], ground.get(flyer));
        assertEquals(300, total(f, plate) + ground.getOrDefault(plate, 0));
    }

    @Test
    void builtFromOrders() {
        Roboport r = port(0, 0, 0, 5);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 5, 0);
        from.insert(c.items.id("belt"), 20);
        from.insert(c.items.id("wall"), 3);
        for (int x = 0; x < 12; x++) f.fleet.add(new Order(Order.Kind.BUILD, p(30 + x, 5), c.items.id("belt"), 1, new byte[0]));
        for (int x = 0; x < 5; x++) f.fleet.add(new Order(Order.Kind.BUILD, p(-30 - x, 5), c.items.id("wall"), 1, new byte[0]));
        // Outside of the area.
        f.fleet.add(new Order(Order.Kind.BUILD, p(60, 5), c.items.id("belt"), 1, new byte[0]));
        run(3000);
        for (int x = 0; x < 12; x++) assertNotNull(f.at(p(30 + x, 5)));
        assertEquals(3, f.nodes().stream().filter(n -> n.proto.name().equals("wall")).count());
        assertEquals(3, f.fleet.orders().size());
        assertEquals(c.items.id("wall"), r.robotNet().lacks(f.time()));
        assertEquals(8, from.count(c.items.id("belt")));
        from.insert(c.items.id("wall"), 5);
        run(1500);
        assertEquals(1, f.fleet.orders().size());
        assertEquals(3, from.count(c.items.id("wall")));
        until(500, () -> f.fleet.robots().isEmpty());
        assertEquals(5, r.count[0]);
    }

    @Test
    void oneRobotBuildsSeveralBlocks() {
        f.research.setTechs(List.of(new Research.Tech("cargo", List.of(), new int[]{1, 0}, 1, 1, 0, 0, 0, 3, false, List.of())));
        f.research.finish("cargo");
        port(0, 0, 0, 1);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 5, 0);
        from.insert(c.items.id("belt"), 4);
        for (int x = 0; x < 4; x++) f.fleet.add(new Order(Order.Kind.BUILD, p(20 + x, 5), c.items.id("belt"), 1, new byte[0]));
        // One trip of about 40 blocks.
        until(300, () -> f.fleet.orders().isEmpty());
        assertEquals(0, from.count(c.items.id("belt")));
    }

    @Test
    void calledOffOrdersBringTheItemsBack() {
        port(0, 0, 0, 5);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 5, 0);
        from.insert(c.items.id("belt"), 5);
        for (int x = 0; x < 5; x++) f.fleet.add(new Order(Order.Kind.BUILD, p(30 + x, 5), c.items.id("belt"), 1, new byte[0]));
        until(300, () -> from.count(c.items.id("belt")) == 0);
        run(20);
        for (int x = 0; x < 5; x++) assertTrue(f.fleet.cancel(p(30 + x, 5)));
        run(1500);
        assertEquals(5, from.count(c.items.id("belt")));
        assertTrue(f.fleet.robots().isEmpty());
        // The same when something is in the way when they get there.
        for (int x = 0; x < 5; x++) f.fleet.add(new Order(Order.Kind.BUILD, p(30 + x, 5), c.items.id("belt"), 1, new byte[0]));
        until(300, () -> from.count(c.items.id("belt")) == 0);
        ((World) f.fleet.site).blocked = true;
        run(1500);
        assertEquals(5, from.count(c.items.id("belt")));
        assertEquals(5, f.fleet.orders().size());
        ((World) f.fleet.site).blocked = false;
        until(1500, () -> f.fleet.orders().isEmpty());
    }

    @Test
    void takenAwayAndImproved() {
        port(0, 0, 0, 5);
        Chest old = (Chest) f.place("chest", p(20, 0), Dir.NORTH);
        old.insert(plate, 200);
        Chest better = (Chest) f.place("chest", p(22, 0), Dir.NORTH);
        better.insert(gear, 100);
        f.fleet.add(new Order(Order.Kind.REMOVE, old.pos, c.items.id("chest"), 1, new byte[0]));
        f.fleet.add(new Order(Order.Kind.UPGRADE, better.pos, c.items.id("steel_chest"), 1, new byte[0]));
        // Nobody starts without a place for what comes back.
        run(300);
        assertSame(old, f.at(old.pos));
        LogisticChest storage = chest(LogisticChest.Role.STORAGE, 5, 0);
        storage.insert(c.items.id("steel_chest"), 1);
        run(1500);
        assertNull(f.at(old.pos));
        assertEquals("steel_chest", f.at(better.pos).proto.name());
        assertEquals(100, ((Chest) f.at(better.pos)).count(gear));
        assertEquals(List.of(200, 2, 0), Stream.of(plate, c.items.id("chest"), c.items.id("steel_chest")).map(storage::count).toList());
        assertTrue(f.fleet.robots().isEmpty() && f.fleet.orders().isEmpty());
    }

    @Test
    void machinesAreMended() {
        Roboport r = port(0, 0, 0, 5);
        List<Node> walls = new ArrayList<>();
        for (int x = 0; x < 6; x++) walls.add(f.place("wall", p(30 + x, 0), Dir.NORTH));
        for (Node w : walls) f.hurt(w, 90);
        run(200);
        assertEquals(kit, r.robotNet().lacks(f.time()));
        r.insert(kit, 1);
        run(1000);
        for (Node w : walls) assertEquals(0, w.damage);
        // One kit was enough, and the rest of it is kept.
        assertEquals(0, r.count[Roboport.ROBOTS]);
        f.hurt(walls.get(0), 150);
        run(1000);
        assertEquals(0, walls.get(0).damage);
        // Kits from chests are fine, too.
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 5, 0);
        from.insert(kit, 1);
        for (int i = 0; i < 16; i++) {
            f.hurt(walls.get(1), 190);
            until(1000, () -> walls.get(1).damage == 0);
        }
        assertEquals(0, from.count(kit));
    }

    @Test
    void twoNetworksDoNotShare() {
        port(0, 0, 5, 0);
        port(52, 0, 5, 0);
        LogisticChest from = chest(LogisticChest.Role.PASSIVE, 5, 0), to = chest(LogisticChest.Role.REQUESTER, 50, 0);
        from.insert(plate, 10);
        to.request(0, plate, 10);
        run(600);
        assertEquals(2, f.fleet.nets().size());
        assertEquals(0, to.count(plate));
        port(26, 0, 0, 0);
        run(1500);
        assertEquals(1, f.fleet.nets().size());
        assertEquals(10, to.count(plate));
        LogisticChest out = chest(LogisticChest.Role.PASSIVE, 200, 0);
        run(1);
        assertFalse(out.served());
        assertTrue(to.served());
    }

    @Test
    void flightIsSmooth() {
        double[] a = new double[3], b = new double[3];
        for (Flight w : List.of(new Flight(0, 0, 0, 30, 5, 8, 7, 100, 220), new Flight(0, 9, 0, 3, 0, 0, 11, 100, 60), new Flight(1, 2, 3, 1, 4, 3, 4, 100, 20))) {
            w.at(100, a);
            assertArrayEquals(new double[]{w.x0(), w.y0(), w.z0()}, a, 1e-9);
            w.at(w.end(), b);
            assertArrayEquals(new double[]{w.x1(), w.y1(), w.z1()}, b, 1e-9);
            for (int t = 100; t < w.end(); t++) {
                w.at(t, a);
                w.at(t + 1, b);
                assertTrue(Flight.length(a[0], a[1], a[2], b[0], b[1], b[2]) < 0.5, "jump at " + t + " of " + w);
                assertTrue(b[1] <= w.top() + 1e-9);
            }
        }
    }

    // ---- Everything at once ----

    /** Many chests and orders, and a player who changes something all the time. */
    private Factory chaos(Random random) {
        for (int i = 0; i < 3; i++) port(i * 45, 0, 25, 15).insert(kit, 1);
        LogisticChest.Role[] roles = LogisticChest.Role.values();
        for (int i = 0; i < 40; i++) {
            LogisticChest c = chest(roles[i % 5], random.nextInt(130) - 20, 1 + i / 2);
            if (c.role != LogisticChest.Role.REQUESTER) {
                c.insert(plate, random.nextInt(300));
                c.insert(gear, random.nextInt(300));
                c.insert(c.item[0] == 0 ? plate : this.c.items.id("belt"), 40);
            }
            if (c.role.asks()) {
                c.request(0, plate, random.nextInt(200));
                c.request(1, gear, random.nextInt(200));
                c.setClears(random.nextBoolean());
                c.setFromBuffers(random.nextBoolean());
            }
        }
        return f;
    }

    private static void poke(Factory f, Random random, int belt) {
        List<Node> chests = f.nodes().stream().filter(n -> n instanceof LogisticChest).toList();
        LogisticChest c = (LogisticChest) chests.get(random.nextInt(chests.size()));
        switch (random.nextInt(5)) {
            case 0 -> {
                if (c.role.asks()) c.request(random.nextInt(2), c.wants(random.nextInt(2)), random.nextInt(300));
            }
            case 1 -> f.fleet.add(new Order(Order.Kind.BUILD, p(random.nextInt(130) - 20, 30 + random.nextInt(8)), belt, 1, new byte[0]));
            case 2 -> f.fleet.cancel(p(random.nextInt(130) - 20, 30 + random.nextInt(8)));
            case 3 -> {
                Node n = f.nodes().get(random.nextInt(f.nodes().size()));
                if (n.damage < 50) f.hurt(n, 50);
            }
            default -> {
                long at = p(random.nextInt(130) - 20, 30 + random.nextInt(8));
                if (f.at(at) != null) f.fleet.add(new Order(Order.Kind.REMOVE, at, belt, 1, new byte[0]));
            }
        }
    }

    @Test
    void nothingGetsLost() {
        Random random = new Random(7);
        chaos(random);
        int belt = c.items.id("belt");
        int plates = total(f, plate), gears = total(f, gear), belts = total(f, belt);
        for (int round = 0; round < 400; round++) {
            run(25);
            poke(f, random, belt);
            assertEquals(plates, total(f, plate), "round " + round);
            assertEquals(gears, total(f, gear), "round " + round);
            int placed = (int) f.nodes().stream().filter(n -> n.proto.name().equals("belt")).count();
            assertEquals(belts, total(f, belt) + placed, "round " + round);
            assertEquals(75, total(f, flyer));
            assertEquals(45, total(f, builder));
        }
    }

    private byte[] state(Factory f) throws IOException {
        Path d = dir.resolve("state" + System.nanoTime());
        new RegionStore(d).save(f);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        try (Stream<Path> files = Files.list(d)) {
            for (Path p : files.sorted().toList()) all.write(Files.readAllBytes(p));
        }
        return all.toByteArray();
    }

    @Test
    void loadedRobotsContinueExactlyLikeTheOriginals() throws IOException {
        Random random = new Random(11);
        Factory a = chaos(random);
        int belt = c.items.id("belt");
        for (int round = 0; round < 40; round++) {
            for (int i = 0; i < 4; i++) {
                run(a, 13);
                poke(a, random, belt);
            }
            Path d = dir.resolve("s" + round);
            new RegionStore(d).save(a);
            Factory b = new Factory(c);
            b.fleet.site = new World(b);
            assertTrue(new RegionStore(d).load(b).problems().isEmpty());
            assertArrayEquals(state(a), state(b), "round " + round);
            run(a, 97);
            run(b, 97);
            assertArrayEquals(state(a), state(b), "round " + round);
        }
    }
}
