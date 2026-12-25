package ferroworks.core;

import ferroworks.core.Shape.Cell;
import ferroworks.core.Shape.Size;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.fluid.Vat;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Body.Fault;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.node.Port;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Big machines of any size: blast furnace, distillation tower, steam turbine and storage tank. */
class BigTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);
    final int ore = c.items.id("iron_ore"), plate = c.items.id("iron_plate");

    /** Builds a whole machine around a control block at this place. */
    static Body build(Factory f, String control, long pos, Dir front, Size size) {
        Body b = ((Big) f.place(control, pos, front)).body();
        b.resize(f, size);
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    String block = switch (b.shape.cell(size, x, y, z)) {
                        case EDGE -> b.shape == Shape.REACTOR ? "shield" : "casing";
                        case WALL -> (x + y + z) % 2 != 0 ? "glass" : b.shape == Shape.REACTOR ? "shield" : "casing";
                        case CONTROL, OPEN, OUTSIDE -> null;
                        case COIL -> "coil";
                        case TRAY -> "tray";
                        case SHAFT -> "shaft";
                        case BLADE -> "blade";
                        case FUEL -> "fuel";
                        case ROD -> "rod";
                        case FIN -> "fin";
                        case STIRRER -> "stirrer";
                        case TRACK -> "track";
                        case ARM -> "arm";
                        case CELL -> "cell";
                    };
                    if (block != null) f.place(block, b.at(x, y, z), Dir.NORTH);
                }
            }
        }
        f.segments();
        return b;
    }

    Node replace(long pos, String with) {
        f.remove(f.at(pos), (item, n) -> {});
        return with == null ? null : f.place(with, pos, Dir.NORTH);
    }

    /** A tank outside of a port, with this much in it. */
    Node tank(Body b, long port, String fluid, int units) {
        Node t = f.place("tank", Pos.step(port, b.outward(port)), Dir.NORTH);
        f.segments();
        if (units > 0) assertEquals(units * FluidNode.UNIT, t.boxes()[0].segment.fill(c.fluids.id(fluid), units * FluidNode.UNIT));
        return t;
    }

    /** Runs with as much power as this machine can use. */
    void run(Node powered, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (powered instanceof Machine m && m.needsElectricity()) f.feed(m, m.intakeLimit() - m.intake());
            f.tick();
        }
    }

    static long units(Node n) {
        return n.boxes()[0].segment.amount / FluidNode.UNIT;
    }

    @Test
    void everyCellKnowsItsPlace() {
        for (Dir front : new Dir[]{Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST}) {
            Factory f = new Factory(TestCatalog.create());
            Body b = ((Big) f.place("vat", Pos.of(-3, 10, 4), front)).body();
            b.resize(f, new Size(7, 4, 5));
            assertEquals(new Size(7, 4, 5), b.size());
            int[] found = new int[Cell.values().length];
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 5; z++) {
                    for (int x = 0; x < 7; x++) {
                        assertTrue(b.covers(b.at(x, y, z)));
                        assertEquals(b.shape.cell(b.size(), x, y, z), b.cell(b.at(x, y, z)));
                        found[b.cell(b.at(x, y, z)).ordinal()]++;
                    }
                }
            }
            assertEquals(5 * 2 * 3, found[Cell.OPEN.ordinal()]);
            assertEquals(1, found[Cell.CONTROL.ordinal()]);
            assertEquals(4 * (7 + 4 + 5) - 16 - 1, found[Cell.EDGE.ordinal()]);
            assertFalse(b.covers(Pos.step(b.at(3, 0, 0), front)));
            assertFalse(b.covers(Pos.step(b.at(3, 0, 4), front, -1)));
            assertEquals(front, b.outward(b.at(2, 1, 0)));
            assertEquals(front.opposite(), b.outward(b.at(2, 1, 4)));
            assertEquals(Dir.UP, b.outward(b.at(2, 3, 2)));
        }
    }

    @Test
    void sizesStayInTheirLimits() {
        assertEquals(new Size(5, 9, 5), Shape.FURNACE.fit(new Size(9, 20, 3)));
        assertEquals(new Size(9, 9, 32), Shape.TURBINE.fit(new Size(8, 3, 99)));
        assertEquals(new Size(15, 15, 15), Shape.TANK.fit(new Size(16, 16, 16)));
        assertEquals(new Size(3, 3, 3), Shape.TANK.fit(new Size(0, 0, 0)));
    }

    @Test
    void aFullFurnaceMakesThirtyPlatesPerSecond() {
        Body b = build(f, "blast_furnace", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 9, 5));
        Crafter k = (Crafter) b.control;
        assertTrue(b.complete());
        assertEquals(48, b.units());
        int made = 0;
        for (int i = 0; i < 201; i++) {
            int room = k.accepts(ore);
            if (room > 0) k.insert(ore, room);
            run(k, 1);
            made += k.extract(plate, 1000);
        }
        // The first tick of work starts one tick late.
        assertEquals(300, made);
        assertEquals(48 * 1000, k.pollution());
        assertEquals(48 * 144_000 * 31L / 30 / 20, k.demand);
    }

    @Test
    void theWallsMustBeWhole() {
        Body b = build(f, "blast_furnace", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 6, 5));
        assertEquals(24, b.units());
        long corner = b.at(0, 3, 0), wall = b.at(0, 3, 2);
        replace(corner, null);
        replace(wall, null);
        f.segments();
        assertFalse(b.complete());
        assertEquals(0, b.units());
        assertEquals(Fault.MISSING, b.fault());
        assertEquals(2, b.missing());
        assertEquals(corner, b.faultAt());
        assertNull(((ferroworks.core.node.Part) f.at(b.at(1, 3, 0))).control());
        f.tick();
        assertEquals(Status.INCOMPLETE, b.control.status);
        f.place("glass", corner, Dir.NORTH);
        f.place("glass", wall, Dir.NORTH);
        f.segments();
        assertEquals(Fault.WRONG, b.fault(), "glass does not carry the edges");
        replace(corner, "casing");
        f.segments();
        assertTrue(b.complete());
        assertSame(b.control, f.masterAt(wall));
        // Anything else in the middle is in the way.
        f.place("chest", b.at(2, 1, 2), Dir.NORTH);
        f.segments();
        assertEquals(Fault.WRONG, b.fault());
        assertEquals(b.at(2, 1, 2), b.faultAt());
    }

    @Test
    void onlyFullRingsCount() {
        Body b = build(f, "blast_furnace", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 7, 5));
        assertEquals(32, b.units());
        replace(b.at(1, 3, 1), null);
        f.segments();
        assertTrue(b.complete());
        assertEquals(24, b.units());
        for (int y = 2; y < 6; y++) if (y != 3) replace(b.at(1, y, 1), null);
        f.segments();
        assertFalse(b.complete());
        assertEquals(Fault.EMPTY, b.fault());
    }

    @Test
    void blocksOutsideOfTheFactoryAreInTheWay() {
        long[] stone = {Long.MIN_VALUE};
        f.outside = new Factory.Outside() {
            @Override
            public Node at(long pos, Dir side) {
                return null;
            }

            @Override
            public boolean free(long pos) {
                return pos != stone[0];
            }
        };
        Body b = build(f, "vat", Pos.of(0, 0, 0), Dir.NORTH, new Size(3, 3, 3));
        assertTrue(b.complete());
        stone[0] = b.at(1, 1, 1);
        f.recheck(b);
        f.segments();
        assertEquals(Fault.WRONG, b.fault());
        stone[0] = 0;
        f.recheck(b);
        f.segments();
        assertTrue(b.complete());
    }

    @Test
    void insertersFeedTheFurnaceThroughItsWalls() {
        Body b = build(f, "blast_furnace", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 5, 5));
        long in = b.at(0, 1, 2), out = b.at(4, 1, 2), wall = b.at(0, 1, 1);
        replace(in, "input");
        replace(out, "output");
        Chest from = null, to = null, shut = null;
        for (long p : new long[]{in, out, wall}) {
            Dir side = b.outward(p);
            boolean takes = p == out;
            f.place("burner_inserter", Pos.step(p, side), takes ? side : side.opposite()).insert(c.items.id("coal"), 5);
            Chest chest = (Chest) f.place("chest", Pos.step(p, side, 2), Dir.NORTH);
            if (p == in) from = chest;
            else if (takes) to = chest;
            else shut = chest;
        }
        from.insert(ore, 20);
        shut.insert(ore, 20);
        run(b.control, 700);
        assertEquals(20, FactoryTest.count(to, plate));
        assertEquals(20, FactoryTest.count(shut, ore));
    }

    @Test
    void theTowerSortsFluidsByHeight() {
        Body b = build(f, "tower", Pos.of(0, 0, 0), Dir.WEST, new Size(5, 8, 5));
        Crafter k = (Crafter) b.control;
        assertEquals(4, b.units());
        k.setRecipe(c.recipes.get("advanced_oil"), (item, n) -> {});
        run(k, 1);
        assertEquals(Status.NO_INPUT_BLOCK, k.status);
        long crude = b.at(0, 1, 1), water = b.at(0, 1, 3), low = b.at(4, 1, 2), middle = b.at(4, 3, 2), top = b.at(2, 7, 2);
        // The blocks take the fluid that waits in front of them, whatever the order.
        Node crudeTank = tank(b, crude, "crude_oil", 3000), waterTank = tank(b, water, "water", 3000);
        replace(crude, "input");
        replace(water, "input");
        replace(low, "output");
        replace(top, "output");
        run(k, 1);
        assertEquals(Status.NO_OUTPUT_BLOCK, k.status);
        assertEquals(c.fluids.id("light_oil"), k.fluidWithoutPort(true));
        replace(middle, "output");
        Node heavy = tank(b, low, "", 0), light = tank(b, middle, "", 0), gas = tank(b, top, "", 0);
        run(k, 5 * 20 + 1);
        assertEquals(4 * 25, units(heavy));
        assertEquals(4 * 45, units(light));
        assertEquals(4 * 55, units(gas));
        // The machine has already taken what the next round needs.
        assertEquals(3000 - 5 * 100, units(crudeTank));
        assertEquals(3000 - 5 * 50, units(waterTank));
    }

    @Test
    void inputBlocksCanBeTurnedToAnotherFluid() {
        Body b = build(f, "tower", Pos.of(0, 0, 0), Dir.WEST, new Size(5, 8, 5));
        Crafter k = (Crafter) b.control;
        k.setRecipe(c.recipes.get("advanced_oil"), (item, n) -> {});
        int crude = c.fluids.id("crude_oil"), water = c.fluids.id("water");
        Port first = (Port) replace(b.at(0, 1, 2), "input"), second = (Port) replace(b.at(0, 1, 3), "input");
        f.segments();
        assertEquals(water, first.box().only());
        assertEquals(crude, second.box().only());
        first.setFluid(f, crude);
        f.segments();
        assertEquals(crude, first.box().only());
        assertEquals(water, second.box().only(), "the other one takes what is left");
        first.setFluid(f, 0);
        Port third = (Port) replace(b.at(0, 1, 1), "input");
        k.setRecipe(c.recipes.get("basic_oil"), (item, n) -> {});
        f.segments();
        for (Port p : new Port[]{first, second, third}) assertEquals(crude, p.box().only());
    }

    @Test
    void aTurbineMakesPowerForEveryRing() {
        Body b = build(f, "turbine", Pos.of(0, 0, 0), Dir.NORTH, new Size(7, 7, 7));
        Turbine t = (Turbine) b.control;
        assertEquals(3 * 6, b.units());
        assertEquals(3 * 10_800_000 / 20, t.most());
        f.tick();
        assertEquals(Status.NO_POWER, t.status);
        f.place("pole", Pos.of(1, 1, -2), Dir.NORTH);
        f.tick();
        assertEquals(Status.NO_INPUT_BLOCK, t.status);
        long side = b.at(0, 3, 3), other = b.at(3, 3, 6);
        replace(side, "input");
        replace(other, "input");
        Node steam = tank(b, side, "steam", 20_000), more = tank(b, other, "steam", 20_000);
        ferroworks.core.power.Coupler out = (ferroworks.core.power.Coupler) f.place("coupler", Pos.of(2, 1, -2), Dir.NORTH, true);
        f.tick();
        assertEquals(10_000_000 / 20, t.output, "as much as the network takes");
        assertEquals(Status.WORKING, t.status);
        long used = 40_000 * FluidNode.UNIT - steam.boxes()[0].segment.amount - more.boxes()[0].segment.amount;
        assertEquals(10_000_000 / 20 / 30 + 1, used);
        out.take(out.stored());
        for (Node n : new Node[]{steam, more}) n.boxes()[0].segment.drain(Long.MAX_VALUE);
        f.tick();
        assertEquals(0, t.output);
        assertEquals(Status.NO_INPUT, t.status);
    }

    @Test
    void aTankKeepsItsFluidAndLetsItOut() {
        Body b = build(f, "vat", Pos.of(0, 0, 0), Dir.NORTH, new Size(5, 5, 5));
        Vat v = (Vat) b.control;
        assertEquals(27 * 25_000 * FluidNode.UNIT, v.capacity());
        long in = b.at(0, 1, 2), out = b.at(4, 1, 2);
        replace(in, "input");
        Node from = tank(b, in, "water", 25_000);
        run(null, 200);
        assertEquals(25_000 - units(from), v.amount() / FluidNode.UNIT, 1);
        assertTrue(units(from) < 2000, "both are equally full now");
        long kept = v.amount();
        replace(b.at(0, 0, 0), null);
        run(null, 5);
        assertEquals(Status.INCOMPLETE, v.status);
        assertEquals(kept, v.amount(), "a hole loses nothing");
        f.place("casing", b.at(0, 0, 0), Dir.NORTH);
        f.remove(from, (item, n) -> {});
        replace(out, "output");
        Node to = tank(b, out, "", 0);
        run(null, 2);
        assertEquals(kept / FluidNode.UNIT, units(to), 1, "it fills the pipe up and ignores the level");
        assertEquals(0, v.amount());
        assertEquals(0, v.fluid());
    }

    @Test
    void twoMachinesCannotShareAWall() {
        Body a = build(f, "vat", Pos.of(0, 0, 0), Dir.NORTH, new Size(3, 3, 3));
        // The next tank uses the wall at x = 1 as well.
        Body b = ((Big) f.place("vat", Pos.of(2, 0, 0), Dir.NORTH)).body();
        b.resize(f, new Size(3, 3, 3));
        for (int y = 0; y < 3; y++) {
            for (int z = 0; z < 3; z++) {
                for (int x = 0; x < 3; x++) {
                    long pos = b.at(x, y, z);
                    if (f.at(pos) == null && b.cell(pos) != Cell.OPEN) f.place("casing", pos, Dir.NORTH);
                }
            }
        }
        f.segments();
        assertTrue(a.complete());
        assertFalse(b.complete());
        assertEquals(Fault.SHARED, b.fault());
        f.remove(a.control, (item, n) -> {});
        f.segments();
        assertTrue(b.complete(), "now the wall is free");
        assertFalse(a.complete());
    }

    @Test
    void everythingIsTheSameAfterLoading(@TempDir Path dir) throws IOException {
        Body furnace = build(f, "blast_furnace", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 6, 5));
        ((Crafter) furnace.control).insert(ore, 60);
        ((Crafter) furnace.control).addCards(f, c.items.id("speed_card"), 7);
        Body tower = build(f, "tower", Pos.of(20, 0, 0), Dir.WEST, new Size(5, 8, 5));
        ((Crafter) tower.control).setRecipe(c.recipes.get("advanced_oil"), (item, n) -> {});
        for (long p : new long[]{tower.at(0, 1, 1), tower.at(0, 1, 3)}) replace(p, "input");
        for (long p : new long[]{tower.at(4, 1, 2), tower.at(4, 3, 2), tower.at(4, 6, 2)}) replace(p, "output");
        f.segments();
        for (long p : new long[]{tower.at(0, 1, 1), tower.at(0, 1, 3)}) {
            ((Port) f.at(p)).box().segment.fill(((Port) f.at(p)).box().only(), 3000 * FluidNode.UNIT);
        }
        Body tank = build(f, "vat", Pos.of(40, 0, 0), Dir.NORTH, new Size(7, 4, 5));
        replace(tank.at(0, 1, 1), "input");
        Node water = tank(tank, tank.at(0, 1, 1), "water", 9000);
        for (int i = 0; i < 55; i++) {
            run(furnace.control, 1);
            f.feed((Machine) tower.control, 100_000);
        }
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        assertTrue(new RegionStore(dir).load(g).problems().isEmpty());
        for (int i = 0; i < 300; i++) {
            for (Factory h : new Factory[]{f, g}) {
                h.feed((Machine) h.at(furnace.control.pos), 200_000);
                h.feed((Machine) h.at(tower.control.pos), 100_000);
                h.tick();
            }
        }
        for (Node n : f.nodes()) {
            Node m = g.at(n.pos);
            assertEquals(n.status, m.status);
            if (n instanceof Big x && x.body() != null) {
                Body y = ((Big) m).body();
                assertEquals(x.body().size(), y.size());
                assertTrue(y.complete());
                assertEquals(x.body().units(), y.units());
            }
            for (int i = 0; i < n.boxes().length; i++) {
                assertEquals(n.boxes()[i].only(), m.boxes()[i].only());
                assertEquals(n.boxes()[i].segment.amount, m.boxes()[i].segment.amount);
            }
        }
        Crafter k = (Crafter) furnace.control, l = (Crafter) g.at(k.pos);
        assertEquals(60, k.outputCount(0));
        assertEquals(60, l.outputCount(0));
        assertEquals(7, l.cards.total());
        assertEquals(((Vat) tank.control).amount(), ((Vat) g.at(tank.control.pos)).amount());
        assertTrue(((Vat) tank.control).amount() > 0);
        assertTrue(units(water) < 9000);
    }
}
