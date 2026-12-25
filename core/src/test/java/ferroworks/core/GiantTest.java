package ferroworks.core;

import ferroworks.core.Shape.Cell;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.node.Part;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Machines that are a single item but take up many blocks. */
class GiantTest {
    private final Catalog c = TestCatalog.create();
    private final Factory f = new Factory(c);

    /** Puts the control block down with everything that comes with it, as the item does. */
    private Body giant(long pos, Dir front) {
        Body b = ((Big) f.place("giant_control", pos, front)).body();
        for (long p : b.brought()) {
            Cell cell = b.cell(p);
            f.place(cell == Cell.WALL ? "outlet" : cell.name().toLowerCase(), p, front);
        }
        f.expect(b.control);
        f.segments();
        return b;
    }

    @Test
    void aGiantIsCompleteWithoutBeingJoined() {
        for (Dir front : new Dir[]{Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST}) {
            Body b = giant(Pos.of(100 * front.ordinal(), 70, 5), front);
            assertTrue(b.complete(), front + ": " + b.fault());
            assertEquals(Shape.GIANTS, b.units());
            // Two outlets, the skid and the mast with the gearbox.
            assertEquals(2 + 24 + 4 + 2, b.brought().size());
            for (long p : b.brought()) {
                if (f.at(p) instanceof Part) assertSame(b.control, f.at(p).master());
                assertSame(b, f.wholeAt(p));
            }
            assertSame(b, f.wholeAt(b.control.pos));
        }
    }

    @Test
    void itPumpsAsMuchAsEightFromTheSeepUnderItsHorsehead() {
        Body b = giant(Pos.of(0, 70, 0), Dir.NORTH);
        Pumpjack p = (Pumpjack) b.control;
        f.deposits.set(Pos.add(p.pos, 0, -1, 0), c.oil, 100 * Pumpjack.PER_PERCENT);
        long out = b.at(0, 0, 0);
        Node tank = f.place("tank", Pos.step(out, b.outward(out)), Dir.NORTH);
        for (int i = 0; i < 201; i++) {
            f.feed(p, p.intakeLimit() - p.intake());
            f.tick();
        }
        assertEquals(800, tank.boxes()[0].segment.amount / FluidNode.UNIT, 24);
        assertEquals(Status.WORKING, p.status);
    }

    @Test
    void nothingMayStandWhereTheBeamSwings() {
        Body b = giant(Pos.of(0, 70, 0), Dir.NORTH);
        assertEquals(Cell.OPEN, b.cell(b.at(1, 5, 1)));
        f.place("chest", b.at(1, 5, 1), Dir.NORTH);
        f.segments();
        assertFalse(b.complete());
        f.remove(f.at(b.at(1, 5, 1)), (item, n) -> {});
        f.segments();
        assertTrue(b.complete());
        // Below the front of the beam is a way through.
        f.place("chest", b.at(1, 1, 2), Dir.NORTH);
        f.segments();
        assertTrue(b.complete());
    }
}
