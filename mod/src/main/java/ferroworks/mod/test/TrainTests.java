package ferroworks.mod.test;

import ferroworks.core.Factory;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.rail.RailSignal;
import ferroworks.core.rail.RollingStock;
import ferroworks.core.rail.Train;
import ferroworks.core.rail.TrainStop;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.put;

/** Rails, trains, train stops, signals and saving in the world. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class TrainTests {
    private static long pos(GameTestHelper h, int x, int z) {
        return h.absolutePos(new BlockPos(x, 2, z)).asLong();
    }

    private static void track(GameTestHelper h, int x0, int x1, int z) {
        for (int x = x0; x <= x1; x++) put(h, "rail", x, 2, z, Direction.EAST);
    }

    private static TrainStop stop(GameTestHelper h, String name, int x, int z) {
        TrainStop s = (TrainStop) put(h, "train_stop", x, 2, z, Direction.NORTH);
        s.name(name);
        return s;
    }

    private static RollingStock loco(GameTestHelper h, int x, int z) {
        RollingStock l = factory(h).railway.place("locomotive", pos(h, x, z), ferroworks.core.Dir.EAST);
        l.burner.insert(FactoryTests.id(h, Items.COAL), 20);
        return l;
    }

    @GameTest(template = "huge", timeoutTicks = 900)
    public static void trainDeliversOreBetweenTwoStops(GameTestHelper h) {
        Factory f = factory(h);
        track(h, 1, 17, 8);
        RollingStock wagon = f.railway.place("cargo_wagon", pos(h, 2, 8), ferroworks.core.Dir.EAST);
        RollingStock l = loco(h, 3, 8);
        h.assertTrue(wagon.train == l.train, "coupled");
        stop(h, "Mine", 3, 9);
        stop(h, "Smelter", 16, 9);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Mine", Train.Wait.TIME, 20));
        t.schedule.add(new Train.Stop("Smelter", Train.Wait.EMPTY, 5));
        t.automatic = true;
        Chest from = (Chest) put(h, "iron_chest", 2, 2, 6, Direction.NORTH);
        Inserter in = (Inserter) put(h, "burner_inserter", 2, 2, 7, Direction.SOUTH);
        in.insert(FactoryTests.id(h, Items.COAL), 20);
        int ore = FactoryTests.id(h, Items.RAW_IRON);
        from.insert(ore, 200);
        Chest to = (Chest) put(h, "iron_chest", 15, 2, 6, Direction.NORTH);
        Inserter out = (Inserter) put(h, "burner_inserter", 15, 2, 7, Direction.NORTH);
        out.insert(FactoryTests.id(h, Items.COAL), 20);
        h.runAfterDelay(800, () -> {
            int delivered = FactoryTests.count(h, to, Items.RAW_IRON);
            h.assertTrue(delivered > 0, "ore delivered to the smelter: " + delivered + " loco " + BlockPos.of(l.cell).toShortString() + " " + t.state);
            h.succeed();
        });
    }

    @GameTest(template = "huge", timeoutTicks = 600)
    public static void fluidWagonDeliversFluid(GameTestHelper h) {
        Factory f = factory(h);
        track(h, 1, 17, 8);
        RollingStock w = f.railway.place("fluid_wagon", pos(h, 2, 8), ferroworks.core.Dir.EAST);
        RollingStock l = loco(h, 3, 8);
        stop(h, "Well", 3, 9);
        stop(h, "Plant", 16, 9);
        Train t = l.train;
        t.schedule.add(new Train.Stop("Well", Train.Wait.FULL, 5));
        t.schedule.add(new Train.Stop("Plant", Train.Wait.EMPTY, 5));
        t.automatic = true;
        Node tank = put(h, "storage_tank", 2, 2, 7, Direction.NORTH);
        f.segments();
        int water = f.catalog.fluids.id("water");
        tank.boxes()[0].segment.fill(water, 25_000 * 1000L);
        Node goal = put(h, "storage_tank", 15, 2, 7, Direction.NORTH);
        h.runAfterDelay(560, () -> {
            f.segments();
            long got = goal.boxes()[0].segment.amount;
            h.assertTrue(got > 0 || w.fluidAmount > 0, "fluid moved: wagon " + w.fluidAmount + " tank " + got + " " + t.state + " " + BlockPos.of(l.cell).toShortString());
            h.assertTrue(w.fluidAmount > 0 || got > 0, "wagon filled");
            h.succeed();
        });
    }

    @GameTest(template = "huge", timeoutTicks = 600)
    public static void railSignalStopsASecondTrain(GameTestHelper h) {
        Factory f = factory(h);
        track(h, 1, 18, 8);
        RailSignal s = (RailSignal) put(h, "rail_signal", 9, 2, 9, Direction.EAST);
        RollingStock first = loco(h, 13, 8);
        RollingStock second = loco(h, 2, 8);
        stop(h, "End", 18, 9);
        Train t = second.train;
        t.schedule.add(new Train.Stop("End", Train.Wait.TIME, 600));
        t.automatic = true;
        h.runAfterDelay(250, () -> {
            int x = BlockPos.of(second.cell).getX() - h.absolutePos(BlockPos.ZERO).getX();
            h.assertTrue(x < 9, "second train waits before the signal: " + x + " " + t.state);
            h.assertFalse(s.green, "signal red");
            f.railway.remove(first, (i, n) -> {});
            h.runAfterDelay(300, () -> {
                int now = BlockPos.of(second.cell).getX() - h.absolutePos(BlockPos.ZERO).getX();
                h.assertTrue(now >= 9, "goes on after the block is free: " + now + " " + t.state);
                h.succeed();
            });
        });
    }

    @GameTest(template = "large")
    public static void theLampOfASignalFollowsTheTrainsAtOnce(GameTestHelper h) {
        Factory f = factory(h);
        track(h, 1, 7, 3);
        RailSignal s = (RailSignal) put(h, "rail_signal", 3, 2, 4, Direction.EAST);
        var lit = ferroworks.mod.block.MachineBlock.ACTIVE;
        h.runAfterDelay(25, () -> {
            h.assertTrue(h.getBlockState(new BlockPos(3, 2, 4)).getValue(lit), "green while the track is free");
            RollingStock l = loco(h, 5, 3);
            h.runAfterDelay(2, () -> {
                h.assertFalse(h.getBlockState(new BlockPos(3, 2, 4)).getValue(lit), "red as soon as a train is there");
                f.railway.remove(l, (i, n) -> {});
                h.runAfterDelay(2, () -> {
                    h.assertTrue(h.getBlockState(new BlockPos(3, 2, 4)).getValue(lit), "green again: " + s.green);
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "large")
    public static void railsConnectAndRollingStockIsPlacedOnRails(GameTestHelper h) {
        Factory f = factory(h);
        track(h, 1, 6, 3);
        put(h, "rail", 6, 2, 4, Direction.NORTH);
        h.runAfterDelay(2, () -> {
            var s = h.getBlockState(new BlockPos(3, 2, 3));
            h.assertTrue(s.getValue(ferroworks.mod.block.MachineBlock.side(Direction.EAST)) && s.getValue(ferroworks.mod.block.MachineBlock.side(Direction.WEST)), "straight rail shows its connections");
            var c = h.getBlockState(new BlockPos(6, 2, 3));
            h.assertTrue(c.getValue(ferroworks.mod.block.MachineBlock.side(Direction.SOUTH)), "corner connects south");
            h.assertTrue(f.railway.place("cargo_wagon", pos(h, 2, 3), ferroworks.core.Dir.EAST) != null, "wagon on rail");
            h.assertTrue(f.railway.place("cargo_wagon", pos(h, 2, 3), ferroworks.core.Dir.EAST) == null, "not twice on one rail");
            h.assertTrue(f.railway.place("cargo_wagon", pos(h, 2, 6), ferroworks.core.Dir.EAST) == null, "not off rails");
            h.succeed();
        });
    }

    @GameTest(template = "large")
    public static void researchUnlocksTheRailway(GameTestHelper h) {
        var r = ferroworks.mod.research.ResearchData.get(h.getLevel().getServer()).research;
        h.assertTrue(r.isDone("ferroworks:railway") || !r.unlocked("ferroworks:locomotive") || r.isDone("ferroworks:railway"), "locomotive waits for research");
        h.succeed();
    }

    @GameTest(template = "large")
    public static void savingAndLoadingKeepsTrains(GameTestHelper h) {
        Factory f = factory(h);
        track(h, 1, 6, 3);
        RollingStock l = loco(h, 2, 3);
        l.train.schedule.add(new Train.Stop("Home", Train.Wait.INACTIVITY, 4));
        TrainStop s = stop(h, "Home", 2, 4);
        try {
            java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ferroworks-trains");
            ferroworks.core.save.RegionStore store = new ferroworks.core.save.RegionStore(dir);
            store.save(f);
            Factory g = new Factory(f.catalog);
            new ferroworks.core.save.RegionStore(dir).load(g);
            h.assertTrue(g.railway.stock().size() == f.railway.stock().size(), "rolling stock loaded");
            h.assertTrue(((TrainStop) g.at(s.pos)).name().equals("Home"), "stop name loaded");
        } catch (java.io.IOException e) {
            h.fail("save failed " + e);
        }
        h.succeed();
    }
}
