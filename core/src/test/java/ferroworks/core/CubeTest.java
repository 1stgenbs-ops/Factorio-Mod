package ferroworks.core;

import ferroworks.core.fluid.Boiler;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Body.Fault;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Machines three blocks wide with one core, and the big steam engine. */
class CubeTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);
    final int ore = c.items.id("iron_ore"), plate = c.items.id("iron_plate"), coal = c.items.id("coal");

    Body cube(String control) {
        Body b = BigTest.build(f, control, Pos.of(0, 0, 0), Dir.NORTH, ((Big) new Factory(c).place(control, 0, Dir.NORTH)).body().size());
        assertTrue(b.complete());
        return b;
    }

    Node replace(long pos, String with) {
        f.remove(f.at(pos), (item, n) -> {});
        return with == null ? null : f.place(with, pos, Dir.NORTH);
    }

    /** A tank in front of a block in the walls, with this much in it. */
    Node tank(Body b, long port, String fluid, int units) {
        Node t = f.place("tank", Pos.step(port, b.outward(port)), Dir.NORTH);
        f.segments();
        if (units > 0) t.boxes()[0].segment.fill(c.fluids.id(fluid), units * FluidNode.UNIT);
        return t;
    }

    void run(Node m, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (m instanceof Machine p && p.needsElectricity()) f.feed(p, p.intakeLimit() - p.intake());
            f.tick();
        }
    }

    static long units(Node n) {
        return n.boxes()[0].segment.amount / FluidNode.UNIT;
    }

    @Test
    void theCoreHasToFitTheMachine() {
        Body b = cube("oven_control");
        long core = b.at(1, 1, 1);
        replace(core, null);
        f.segments();
        assertEquals(Fault.MISSING, b.fault());
        assertEquals(Shape.Cell.HEATER, b.faultCell());
        f.place("lens", core, Dir.NORTH);
        f.segments();
        assertEquals(Fault.WRONG, b.fault());
        replace(core, "heater");
        f.segments();
        assertTrue(b.complete());
    }

    @Test
    void anOvenIsWorthFourFurnacesForLessPower() {
        Body b = cube("oven_control");
        Crafter k = (Crafter) b.control;
        assertEquals(4, b.units());
        assertEquals(8000, k.speed());
        assertEquals(4 * 180_000 * 4 / 5, k.watts());
        assertEquals(8, k.cardSlots());
        k.insert(ore, 20);
        run(k, 81);
        assertEquals(10, k.outputCount(0));
        assertEquals(new Shape.Size(3, 3, 3), b.size());
        b.resize(f, new Shape.Size(5, 5, 5));
        assertEquals(new Shape.Size(3, 3, 3), b.size());
        assertTrue(b.joined());
    }

    @Test
    void aMixerHasRoomForAllFluids() {
        Body b = cube("mixer_control");
        Crafter k = (Crafter) b.control;
        k.setRecipe(c.recipes.get("cracking"), (item, n) -> {});
        long oil = b.at(0, 1, 1), water = b.at(2, 1, 1), gas = b.at(1, 2, 1);
        Node a = tank(b, oil, "light_oil", 1000), w = tank(b, water, "water", 1000);
        replace(oil, "input");
        replace(water, "input");
        replace(gas, "output");
        Node out = tank(b, gas, "", 0);
        run(k, 2 * 20 + 1);
        assertEquals(4 * 20, units(out));
        assertEquals(1000 - 5 * 30, units(a));
        assertEquals(1000 - 5 * 30, units(w));
    }

    @Test
    void aLabTakesPacksThroughItsWalls() {
        f.research.setTechs(List.of(new Research.Tech("steel", List.of(), new int[]{1, 0}, 100, 10, 0, List.of())));
        f.research.enqueue("steel");
        Body b = cube("lab_control");
        Lab lab = (Lab) b.control;
        run(lab, 1);
        assertEquals(Status.NO_INPUT_BLOCK, lab.status);
        long in = b.at(0, 1, 1);
        Node port = replace(in, "input");
        f.segments();
        assertEquals(8, port.accepts(c.packs[0]));
        port.insert(c.packs[0], 8);
        run(lab, 201);
        // Four labs use four packs in ten seconds.
        assertEquals(4000, lab.strength());
        assertEquals(4 * Research.UNIT, f.research.progress().get("steel"), Research.UNIT / 50.0);
        assertEquals(4, lab.count(0));
        assertEquals(4 * 48_000, lab.watts());
    }

    @Test
    void aDrillLooksBelowItsMiddle() {
        Body b = cube("drill_control");
        Drill d = (Drill) b.control;
        long middle = b.at(1, 0, 1);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) f.deposits.set(Pos.add(middle, x, -1, z), ore, 100);
        f.deposits.set(Pos.add(middle, 0, -1, -3), ore, 100);
        d.resurvey();
        assertEquals(2500, d.left(f), "what is only in reach of the control block does not count");
        run(d, 60);
        assertEquals(Status.NO_OUTPUT_BLOCK, d.status);
        long out = b.at(2, 1, 1);
        replace(out, "output");
        long front = Pos.step(out, b.outward(out));
        for (int i = 0; i < 9; i++) f.place("belt", Pos.step(front, Dir.NORTH, i), Dir.NORTH);
        run(d, 200);
        // Two a second, straight onto the belt.
        assertEquals(20, f.belts.itemCount(), 1);
        replace(front, "chest");
        run(d, 200);
        assertEquals(20, FactoryTest.count((Chest) f.at(front), ore), 1);
        assertEquals(120, d.rate(f) / 1000);
    }

    /** A player can break a deposit under a drill, and a second drill can use it up. */
    @Test
    void aDrillGoesOnWhenADepositIsGone() {
        long at = Pos.of(40, 0, 40);
        Drill d = (Drill) f.place("burner_drill", at, Dir.EAST);
        f.place("chest", Pos.step(at, Dir.EAST), Dir.NORTH);
        long gone = Pos.add(at, 1, -1, 0), stays = Pos.add(at, 0, -1, 0);
        f.deposits.set(gone, ore, 100);
        f.deposits.set(stays, ore, 100);
        d.insert(coal, 5);
        run(d, 100);
        f.deposits.forget(gone);
        int before = f.deposits.amount(stays);
        run(d, 400);
        assertEquals(1, d.cellCount());
        assertTrue(f.deposits.amount(stays) < before);
        f.deposits.forget(stays);
        run(d, 400);
        assertEquals(Status.NO_RESOURCES, d.status);
    }

    /** Two layers of nine: the corners go first, then the edges, the middle last, and always the lower one before the upper one. */
    @Test
    void aFieldShrinksTowardsItsDrill() {
        long at = Pos.of(40, 0, 40);
        Drill d = (Drill) f.place("burner_drill", at, Dir.EAST);
        f.place("chest", Pos.step(at, Dir.EAST), Dir.NORTH);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 1; y <= 2; y++) f.deposits.set(Pos.add(at, x, -y, z), ore, 2);
        List<Long> order = new ArrayList<>();
        f.deposits.listener = order::add;
        d.insert(coal, 10);
        run(d, 36 * 80 + 100);
        assertEquals(18, order.size());
        for (int i = 0; i < 18; i++) {
            int aside = Math.abs(Pos.x(order.get(i)) - 40) + Math.abs(Pos.z(order.get(i)) - 40);
            assertEquals(i < 8 ? 2 : i < 16 ? 1 : 0, aside, "cell " + i);
            assertEquals(i < 4 || i >= 8 && i < 12 || i == 16 ? -2 : -1, Pos.y(order.get(i)), "cell " + i);
        }
    }

    /** The last item of a cell that a second drill was after costs that one no time. */
    @Test
    void twoDrillsShareAField() {
        long a = Pos.of(40, 0, 40), b = Pos.step(a, Dir.SOUTH);
        for (long at : new long[]{a, b}) {
            ((Drill) f.place("burner_drill", at, Dir.EAST)).insert(coal, 5);
            f.place("chest", Pos.step(at, Dir.EAST), Dir.NORTH);
        }
        // Both start with the first one.
        for (int x = 0; x <= 1; x++) f.deposits.set(Pos.add(a, x, -1, 0), ore, 1);
        run(f.at(a), 80 + 10);
        assertEquals(2, FactoryTest.count((Chest) f.at(Pos.step(a, Dir.EAST)), ore) + FactoryTest.count((Chest) f.at(Pos.step(b, Dir.EAST)), ore));
    }

    @Test
    void aDrillReachesFifteenBlocksDown() {
        long at = Pos.of(40, 40, 40);
        Drill d = (Drill) f.place("electric_drill", at, Dir.EAST);
        // All three layers count with 15 free blocks above them. What lies deeper does not.
        for (int y = 1; y <= 4; y++) f.deposits.set(Pos.add(at, 2, -15 - y, 2), ore, 100);
        assertEquals(300, d.left(f));
    }

    @Test
    void oreFallsOntoABeltOnTheGround() {
        Body b = cube("drill_control");
        Drill d = (Drill) b.control;
        f.deposits.set(Pos.add(b.at(1, 0, 1), 0, -1, 0), ore, 100);
        d.resurvey();
        long out = b.at(2, 1, 1);
        replace(out, "output");
        long front = Pos.step(out, b.outward(out)), ground = Pos.add(front, 0, -1, 0);
        run(d, 60);
        assertEquals(Status.OUTPUT_FULL, d.status);
        for (int i = 0; i < 9; i++) f.place("belt", Pos.step(ground, Dir.NORTH, i), Dir.NORTH);
        run(d, 200);
        assertEquals(20, f.belts.itemCount(), 2);
        // Whatever stands right in front comes first.
        Node chest = f.place("chest", front, Dir.NORTH);
        run(d, 100);
        assertEquals(10, FactoryTest.count((Chest) chest, ore), 1);
    }

    @Test
    void insertersCanTakeOreOutOfABigDrill() {
        Body b = cube("drill_control");
        Drill d = (Drill) b.control;
        f.deposits.set(Pos.add(b.at(1, 0, 1), 0, -1, 0), ore, 100);
        d.resurvey();
        long out = b.at(1, 2, 1);
        Node port = replace(out, "output");
        run(d, 60);
        assertEquals(Status.OUTPUT_FULL, d.status);
        assertEquals(ore, port.offers(i -> true));
        assertEquals(1, port.extract(ore, 5));
        assertEquals(0, port.offers(i -> true));
        run(d, 30);
        assertEquals(ore, port.offers(i -> true));
    }

    @Test
    void aDrillGetsAcidThroughAnInputBlock() {
        Body b = cube("drill_control");
        Drill d = (Drill) b.control;
        f.deposits.set(Pos.add(b.at(1, 0, 1), 0, -2, 0), c.uranium, 100);
        d.resurvey();
        long out = b.at(2, 1, 1), in = b.at(0, 1, 1);
        replace(out, "output");
        Node chest = f.place("chest", Pos.step(out, b.outward(out)), Dir.NORTH);
        run(d, 5);
        assertEquals(Status.NO_INPUT_BLOCK, d.status);
        replace(in, "input");
        Node acid = tank(b, in, "sulfuric_acid", 50);
        run(d, 201);
        assertEquals(10, FactoryTest.count((Chest) chest, c.uranium), 1);
        assertEquals(40, units(acid), 2);
    }

    @Test
    void aPumpjackStandsWithItsMiddleOnTheSeep() {
        Body b = cube("pumpjack_control");
        Pumpjack p = (Pumpjack) b.control;
        f.deposits.set(Pos.add(p.pos, 0, -1, 0), c.oil, 100 * Pumpjack.PER_PERCENT);
        run(p, 2);
        assertEquals(Status.NO_RESOURCES, p.status);
        f.deposits.set(Pos.add(b.at(1, 0, 1), 0, -1, 0), c.oil, 100 * Pumpjack.PER_PERCENT);
        run(p, 2);
        assertEquals(Status.NO_OUTPUT_BLOCK, p.status);
        long out = b.at(1, 2, 1);
        replace(out, "output");
        Node tank = tank(b, out, "", 0);
        run(p, 201);
        assertEquals(400, units(tank), 12);
    }

    @Test
    void aBoilerMakesAsMuchSteamAsFour() {
        Body b = cube("boiler_control");
        Boiler k = (Boiler) b.control;
        long in = b.at(0, 1, 1), out = b.at(1, 2, 1);
        run(k, 1);
        assertEquals(Status.NO_INPUT_BLOCK, k.status);
        Node port = replace(in, "input");
        replace(out, "output");
        Node water = tank(b, in, "water", 1000), steam = tank(b, out, "", 0);
        run(k, 1);
        assertEquals(Status.NO_FUEL, k.status);
        assertEquals(20, port.accepts(coal));
        port.insert(coal, 20);
        run(k, 100);
        // Four times sixty a second.
        assertEquals(4 * 60 * 5, units(steam), 1);
        assertEquals(1000 - 4 * 6 * 5, units(water), 1);
        assertEquals(20 - 9, k.burner.count, 1);
        assertEquals(4 * 30_000, k.pollution());
    }

    @Test
    void anExchangerTakesHeatWhereHeatPipesMeetIt() {
        Body b = cube("exchanger_control");
        Exchanger k = (Exchanger) b.control;
        long cold = b.at(0, 1, 1), warm = b.at(2, 1, 1), out = b.at(1, 2, 1);
        replace(cold, "input");
        replace(warm, "input");
        replace(out, "output");
        Node water = tank(b, cold, "water", 5000), steam = tank(b, out, "", 0);
        run(k, 1);
        assertEquals(Status.TOO_COLD, k.status);
        assertFalse(k.needsElectricity(), "heat is all it takes");
        Node pipe = f.place("heat_pipe", Pos.step(warm, b.outward(warm)), Dir.NORTH);
        f.segments();
        pipe.boxes()[0].segment.amount = pipe.boxes()[0].segment.capacity;
        run(k, 20);
        assertEquals(Status.WORKING, k.status);
        // Four times 103 a second.
        assertEquals(412, units(steam), 1);
        assertEquals(5000 - 41, units(water), 1);
        assertTrue(k.degrees() < Heat.MOST);
        replace(pipe.pos, null);
        run(k, 1);
        assertEquals(Status.TOO_COLD, k.status);
    }

    @Test
    void anEngineTurnsSteamIntoPower() {
        Body b = cube("engine_control");
        Turbine t = (Turbine) b.control;
        assertEquals(new Shape.Size(3, 3, 5), b.size());
        assertTrue(t.isEngine());
        long in = b.at(1, 1, 4);
        replace(in, "input");
        Node steam = tank(b, in, "steam", 1000);
        f.place("pole", Pos.of(1, 1, -2), Dir.NORTH);
        f.place("coupler", Pos.of(2, 1, -2), Dir.NORTH, true);
        run(null, 1);
        assertEquals(8 * 900_000 / 20, t.output);
        assertEquals(1000 - 12, units(steam), 1);
        replace(b.at(1, 1, 2), null);
        run(null, 1);
        assertEquals(Status.INCOMPLETE, t.status);
        assertEquals(0, t.output);
    }

    @Test
    void everythingIsTheSameAfterLoading(@TempDir Path dir) throws IOException {
        String[] all = {"oven_control", "mixer_control", "lab_control", "drill_control", "pumpjack_control", "boiler_control", "exchanger_control", "engine_control"};
        for (int i = 0; i < all.length; i++) {
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) f.deposits.set(Pos.of(10 * i + x, -1, z), all[i].startsWith("pump") ? c.oil : ore, 5000);
            Body b = BigTest.build(f, all[i], Pos.of(10 * i, 0, 0), Dir.values()[i % 4], ((Big) new Factory(c).place(all[i], 0, Dir.NORTH)).body().size());
            assertTrue(b.complete());
            replace(b.at(0, 1, 1), "input");
            replace(b.at(2, 1, 1), "output");
        }
        f.segments();
        for (int i = 0; i < 77; i++) f.tick();
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        assertTrue(new RegionStore(dir).load(g).problems().isEmpty());
        for (int i = 0; i < 200; i++) {
            for (Factory h : new Factory[]{f, g}) {
                for (int k = 0; k < all.length; k++) {
                    Machine m = (Machine) h.at(Pos.of(10 * k, 0, 0));
                    if (m.needsElectricity()) h.feed(m, 5000);
                }
                h.tick();
            }
        }
        for (Node n : f.nodes()) {
            Node m = g.at(n.pos);
            assertNotNull(m);
            assertEquals(n.status, m.status, n.proto.name());
            if (n instanceof Big b) assertTrue(((Big) m).body().complete() && b.body().complete());
            for (int i = 0; i < n.boxes().length; i++) assertEquals(n.boxes()[i].segment.amount, m.boxes()[i].segment.amount);
        }
        for (var d : f.deposits.all()) assertEquals(d.getValue(), g.deposits.at(d.getKey()));
        assertFalse(f.bodies().isEmpty());
    }
}
