package ferroworks.core;

import ferroworks.core.fluid.Engine;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Pole;
import ferroworks.core.power.Coupler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Power that comes from the cables of other mods or goes into them. */
class CouplerTest {
    private final Factory f = new Factory(TestCatalog.create());
    private Crafter assembler;

    @BeforeEach
    void setUp() {
        assembler = assembler(0);
    }

    private Crafter assembler(int x) {
        Crafter a = (Crafter) f.place("assembler", Pos.of(x, 0, 0), Dir.NORTH);
        a.setRecipe(f.catalog.recipes.get("gear"), (i, n) -> {});
        a.insert(f.catalog.items.id("iron_plate"), 4);
        return a;
    }

    private Engine engine() {
        Engine e = (Engine) f.place("engine", Pos.of(1, 0, 1), Dir.NORTH);
        f.segments();
        e.boxes()[0].segment.fill(f.catalog.fluids.id("steam"), 200 * FluidNode.UNIT);
        return e;
    }

    @Test
    void aCableRunsAMachineWithoutPoles() {
        for (int i = 0; i < 30; i++) {
            f.feed(assembler, Math.min(3000, assembler.intakeLimit() - assembler.intake()));
            f.tick();
        }
        assertEquals(1, assembler.outputCount(0));
        f.place("pole", Pos.of(0, 0, 2), Dir.NORTH);
        for (int i = 0; i < 40; i++) f.tick();
        assertTrue(assembler.intake() < 3875, "nothing comes from nowhere");
        assertSame(((Pole) f.at(Pos.of(0, 0, 2))).net, assembler.net);
    }

    @Test
    void aCableStaysConnectedWhileOthersBuild() {
        f.feed(assembler, assembler.intakeLimit());
        for (int i = 0; i < 9; i++) {
            f.place("chest", Pos.of(50, 0, i), Dir.NORTH);
            f.place("assembler", Pos.of(60, 0, i), Dir.NORTH);
            f.tick();
        }
        assertTrue(assembler.intake() < assembler.intakeLimit() / 2, "it still uses what the cable has brought");
    }

    @Test
    void aCableAtOneMachineHelpsTheWholeNetwork() {
        Crafter second = assembler(2);
        f.place("pole", Pos.of(1, 0, 0), Dir.NORTH);
        for (int i = 0; i < 30; i++) {
            f.feed(assembler, assembler.intakeLimit() - assembler.intake());
            f.tick();
        }
        assertTrue(second.outputCount(0) > 0);
        assertEquals(Machine.FULL, second.net.satisfaction);
    }

    @Test
    void aCouplerBringsPowerIn() {
        f.place("pole", Pos.of(1, 0, 0), Dir.NORTH);
        Coupler c = (Coupler) f.place("coupler", Pos.of(1, 0, 1), Dir.NORTH);
        assertEquals(1_000_000, c.room());
        c.add(100_000);
        for (int i = 0; i < 21; i++) f.tick();
        assertEquals(1, assembler.outputCount(0));
        // One tick of standing by and 20 ticks of work.
        assertEquals(100_000 - 125 - 20 * 3875, c.stored());
    }

    @Test
    void aCouplerGivesOnlyWhatIsLeftOver() {
        f.place("pole", Pos.of(1, 0, 0), Dir.NORTH);
        Engine e = engine();
        Coupler c = (Coupler) f.place("coupler", Pos.of(2, 0, 1), Dir.NORTH, true);
        f.tick();
        f.tick();
        assertNotNull(c.net);
        assertEquals(Machine.FULL, c.net.satisfaction);
        assertEquals(2 * 45_000 - 125 - 3875, c.stored(), "the engine works at full power");
        assertEquals(45_000, e.output);
        assertEquals((200_000 - 2 * 1500) , e.boxes()[0].segment.amount, "and uses as much steam as that takes");
        // A full coupler needs no more steam.
        c.add(c.room());
        f.tick();
        assertEquals(3875, e.output);
    }

    @Test
    void powerFromCablesSavesSteam() {
        f.place("pole", Pos.of(1, 0, 0), Dir.NORTH);
        Engine e = engine();
        ((Coupler) f.place("coupler", Pos.of(2, 0, 1), Dir.NORTH)).add(500_000);
        for (int i = 0; i < 10; i++) f.tick();
        assertEquals(200_000, e.boxes()[0].segment.amount);
    }
}
