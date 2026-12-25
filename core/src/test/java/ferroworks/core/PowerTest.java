package ferroworks.core;

import ferroworks.core.Shape.Size;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Body;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.power.Battery;
import ferroworks.core.power.Coupler;
import ferroworks.core.power.PowerNet;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Solar panels, batteries, the pump between pipes and the big machines that came with them. */
class PowerTest {
    final Catalog c = TestCatalog.create();
    final Factory f = new Factory(c);

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    PowerNet net() {
        assertEquals(1, f.nets().size());
        return f.nets().iterator().next();
    }

    /** An assembler with a pole. It uses 2.5 kW while it waits. */
    Machine idler() {
        f.place("pole", Pos.of(0, 0, 0), Dir.NORTH);
        return (Machine) f.place("assembler", Pos.of(0, 0, 1), Dir.NORTH);
    }

    @Test
    void sunlightRunsMachinesAndFillsBatteries() {
        Machine m = idler();
        for (int x = 1; x <= 2; x++) f.place("solar", Pos.of(x, 0, 0), Dir.NORTH);
        Battery b = (Battery) f.place("accumulator", Pos.of(-1, 0, 0), Dir.NORTH);
        run(20);
        assertEquals(0, net().satisfaction);
        assertEquals(Status.NO_SUN, f.solars().get(0).status);
        f.sun = 1000;
        run(20);
        assertEquals(Machine.FULL, net().satisfaction);
        assertEquals(2 * 60_000 - 20 * m.demand, b.charge());
        long full = b.charge();
        f.sun = 0;
        run(10);
        assertEquals(Machine.FULL, net().satisfaction);
        assertEquals(full - 10 * m.demand, b.charge());
        assertEquals(-m.demand, net().charging);
        run((int) (b.charge() / m.demand) + 2);
        assertEquals(0, b.charge());
        assertEquals(0, net().satisfaction);
    }

    @Test
    void panelsUnderARoofMakeNothing() {
        idler();
        f.place("solar", Pos.of(1, 0, 0), Dir.NORTH);
        f.place("solar", Pos.of(2, 0, 0), Dir.NORTH);
        f.sun = 500;
        f.solars().get(1).setOpen(false);
        run(1);
        assertEquals(1500, net().sunlight);
    }

    @Test
    void batteriesShareAndStopWhenFull() {
        Machine m = idler();
        f.sun = 1000;
        for (int z = -2; z <= 2; z++) for (int y = 1; y <= 2; y++) f.place("solar", Pos.of(2, y, z), Dir.NORTH);
        Battery a = (Battery) f.place("accumulator", Pos.of(-1, 0, 0), Dir.NORTH), b = (Battery) f.place("accumulator", Pos.of(-2, 0, 0), Dir.NORTH);
        run(1);
        assertEquals(30_000 - m.demand, a.charge() + b.charge());
        assertTrue(Math.abs(a.charge() - b.charge()) <= 1);
        run(400);
        assertEquals(5_000_000, a.charge());
        assertEquals(5_000_000, b.charge());
        assertEquals(Status.IDLE, a.status);
        assertEquals(0, net().charging);
    }

    /** What leaves the batteries, the cables and the engines is exactly what arrives. */
    @Test
    void cablesFillBatteriesButBatteriesNeverFillCables() {
        Machine m = idler();
        Coupler in = (Coupler) f.place("coupler", Pos.of(1, 0, 0), Dir.NORTH, false);
        Battery b = (Battery) f.place("accumulator", Pos.of(-1, 0, 0), Dir.NORTH);
        in.add(100_000);
        run(5);
        assertEquals(100_000 - in.stored(), b.charge() + 5 * m.demand);
        run(20);
        assertEquals(0, in.stored());
        Coupler out = (Coupler) f.place("coupler", Pos.of(2, 0, 0), Dir.NORTH, true);
        run(20);
        assertEquals(0, out.stored());
        f.sun = 1000;
        f.place("solar", Pos.of(2, 1, 0), Dir.NORTH);
        long before = b.charge();
        run(10);
        assertEquals(10 * (3000 - m.demand), out.stored());
        assertEquals(before, b.charge());
    }

    @Test
    void aBankHoldsAsMuchAsItsCells(@TempDir Path dir) throws IOException {
        Body b = BigTest.build(f, "bank", Pos.of(0, 0, 0), Dir.NORTH, new Size(5, 4, 6));
        Battery bank = (Battery) b.control;
        assertEquals(3 * 2 * 4, b.units());
        assertEquals(24 * 5_000_000L, bank.capacity());
        f.place("pole", Pos.of(0, 0, -2), Dir.NORTH);
        for (int x = 1; x <= 2; x++) f.place("solar", Pos.of(x, 0, -2), Dir.NORTH);
        f.sun = 1000;
        run(100);
        assertEquals(100 * 6000, bank.charge());
        new RegionStore(dir).save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        g.sun = 1000;
        for (int i = 0; i < 100; i++) g.tick();
        run(100);
        Battery again = (Battery) g.at(bank.pos);
        assertEquals(bank.charge(), again.charge());
        assertEquals(200 * 6000, bank.charge());
        // A hole in the wall loses nothing, but a cell that is gone loses its layer.
        f.remove(f.at(b.at(0, 0, 0)), (i, n) -> {});
        run(5);
        assertEquals(Status.INCOMPLETE, bank.status);
        assertEquals(200 * 6000, bank.charge());
        f.place("casing", b.at(0, 0, 0), Dir.NORTH);
        f.remove(f.at(b.at(1, 1, 1)), (i, n) -> {});
        run(5);
        assertEquals(12, b.units());
    }

    @Test
    void theLineCountsPairsOfArmsAndNeedsItsBelt() {
        assertEquals(new Size(5, 5, 25), Shape.LINE.fit(new Size(9, 9, 99)));
        assertEquals(new Size(5, 5, 11), Shape.LINE.fit(new Size(5, 5, 10)));
        Body b = BigTest.build(f, "line", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 5, 9));
        assertEquals(36, b.units());
        f.remove(f.at(b.at(1, 1, 4)), (i, n) -> {});
        f.segments();
        assertEquals(24, b.units());
        f.remove(f.at(b.at(2, 1, 3)), (i, n) -> {});
        f.segments();
        assertFalse(b.complete());
        assertEquals(Shape.Cell.TRACK, b.faultCell());
    }

    @Test
    void theLineTakesFluidsThroughItsWalls() {
        Body b = BigTest.build(f, "line", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 5, 9));
        Crafter k = (Crafter) b.control;
        long in = b.at(0, 1, 2), out = b.at(4, 1, 2);
        for (long p : new long[]{in, out}) f.remove(f.at(p), (i, n) -> {});
        f.place("input", in, Dir.NORTH);
        f.place("output", out, Dir.NORTH);
        k.setRecipe(c.recipes.get("electric_engine"), (i, n) -> {});
        f.segments();
        f.at(in).boxes()[0].segment.fill(c.fluids.id("lubricant"), 1000 * FluidNode.UNIT);
        int engine = c.items.id("engine");
        f.at(in).insert(engine, f.at(in).accepts(engine));
        for (int i = 0; i < 18; i++) {
            f.feed(k, k.intakeLimit() - k.intake());
            f.tick();
        }
        // 27 times as fast as one of speed 1, which takes ten seconds. The first tick only asks for power.
        assertEquals(2, k.outputCount(0));
    }

    @Test
    void theVesselIsWorthFourForEachStirrer() {
        assertEquals(12, BigTest.build(f, "vessel", Pos.of(0, 0, 0), Dir.SOUTH, new Size(5, 7, 5)).units());
    }

    @Test
    void anAssemblerTakesAFluidFromBehind() {
        Crafter k = (Crafter) f.place("assembler_2", Pos.of(0, 0, 0), Dir.NORTH);
        k.setRecipe(c.recipes.get("electric_engine"), (i, n) -> {});
        assertEquals(c.recipes.get("electric_engine"), k.recipe());
        Node tank = f.place("tank", Pos.of(0, 0, 1), Dir.NORTH);
        f.segments();
        tank.boxes()[0].segment.fill(c.fluids.id("lubricant"), 100 * FluidNode.UNIT);
        k.insert(c.items.id("engine"), 1);
        for (int i = 0; i < 300; i++) {
            f.feed(k, k.intakeLimit() - k.intake());
            f.tick();
        }
        assertEquals(1, k.outputCount(0));
        assertEquals(85, BigTest.units(tank));
        assertFalse(((Crafter) f.place("assembler", Pos.of(5, 0, 0), Dir.NORTH)).handles(c.recipes.get("electric_engine")));
    }

    @Test
    void aPumpMovesFluidOneWay() {
        Node from = f.place("tank", Pos.of(0, 0, 1), Dir.NORTH), to = f.place("tank", Pos.of(0, 0, -1), Dir.NORTH);
        Machine pump = (Machine) f.place("mover", Pos.of(0, 0, 0), Dir.NORTH);
        f.segments();
        assertNotEquals(from.boxes()[0].segment, to.boxes()[0].segment);
        from.boxes()[0].segment.fill(c.fluids.id("water"), 1000 * FluidNode.UNIT);
        to.boxes()[0].segment.fill(c.fluids.id("water"), 5000 * FluidNode.UNIT);
        run(10);
        assertEquals(5000, BigTest.units(to));
        assertEquals(Status.NO_POWER, pump.status);
        for (int i = 0; i < 11; i++) {
            f.feed(pump, pump.intakeLimit() - pump.intake());
            f.tick();
        }
        assertTrue(BigTest.units(to) >= 5600, "moved " + (BigTest.units(to) - 5000));
        for (int i = 0; i < 20; i++) {
            f.feed(pump, pump.intakeLimit() - pump.intake());
            f.tick();
        }
        assertEquals(6000, BigTest.units(to));
        assertEquals(Status.NO_INPUT, pump.status);
    }
}
