package ferroworks.core;

import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whole orders, the way storage systems of other mods send them. */
class OrderTest {
    private final Catalog c = TestCatalog.create();
    private final Factory f = new Factory(c);
    private final Recipe gear = c.recipes.get("gear"), circuit = c.recipes.get("circuit"), plastic = c.recipes.get("plastic");

    private Crafter crafter(String proto, int y) {
        return (Crafter) f.place(proto, Pos.of(0, y, 0), Dir.NORTH);
    }

    @Test
    void emptyMachineTakesAnyOrder() {
        Crafter a = crafter("assembler", 0);
        assertTrue(a.order(gear, 100, false));
        assertSame(gear, a.recipe());
        assertEquals(200, a.inputCount(0), "more than inserters would give it");
        assertFalse(a.order(circuit, 1, false), "busy with something else");
        assertFalse(a.order(gear, 1, false), "has enough of the same");
        assertEquals(200, a.inputCount(0));
    }

    @Test
    void busyMachineTakesALittleMore() {
        Crafter a = crafter("assembler", 0);
        assertTrue(a.order(gear, 1, false));
        assertTrue(a.order(gear, 1, false));
        assertFalse(a.order(gear, 2, false));
        assertEquals(4, a.inputCount(0));
    }

    @Test
    void refusesWhatItCannotMake() {
        Crafter a = crafter("assembler", 0);
        assertFalse(a.order(plastic, 1, false), "another kind of machine");
        assertFalse(a.order(c.recipes.get("electric_engine"), 1, false), "no opening for the fluid");
        assertFalse(a.order(gear, 0, false));
        assertNull(a.recipe());
        f.research.setTechs(List.of(new Research.Tech("gears", List.of(), new int[]{1, 0}, 10, 1, 0, List.of("gear"))));
        assertFalse(a.order(gear, 1, false), "not researched");
    }

    @Test
    void fluidsComeWithTheOrder() {
        Crafter a = crafter("chemical_plant", 0);
        assertFalse(a.order(plastic, 100, true), "2,000 units do not fit");
        assertNull(a.recipe(), "and nothing has changed");
        assertTrue(a.order(plastic, 2, true));
        assertEquals(2, a.inputCount(0));
        assertEquals(40 * FluidNode.UNIT, a.boxes()[0].segment.amount);
        assertTrue(a.order(plastic, 1, false), "gas may also come through pipes");
        assertEquals(3, a.inputCount(0));
        assertEquals(40 * FluidNode.UNIT, a.boxes()[0].segment.amount);
    }

    @Test
    void givesItsFluids() {
        Crafter a = crafter("refinery", 0);
        Recipe r = c.recipes.get("basic_oil");
        assertTrue(a.order(r, 1, true));
        for (int i = 0; i < 2000 && a.status != Node.Status.OUTPUT_FULL; i++) {
            f.feed(a, a.intakeLimit() - a.intake());
            f.tick();
        }
        assertEquals(40, a.extractFluid(0, 40));
        assertEquals(5, a.extractFluid(0, 40));
        assertEquals(0, a.extractFluid(0, 40));
        assertTrue(a.isEmpty());
    }
}
