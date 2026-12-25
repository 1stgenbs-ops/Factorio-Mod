package ferroworks.core;

import ferroworks.core.belt.Belt;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Machines that are turned or replaced by better ones. */
class SwapTest {
    final Factory f = new Factory(TestCatalog.create());
    final int ore = id("iron_ore"), plate = id("iron_plate"), coal = id("coal");
    final Map<Integer, Integer> out = new HashMap<>();

    int id(String item) {
        return f.catalog.items.id(item);
    }

    static long p(int x, int z) {
        return Pos.of(x, 64, z);
    }

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    Node swap(Node n, String proto) {
        return f.swap(n, f.catalog.protos.get(proto), n.dir, n instanceof BeltNode b && b.isExit(), (item, count) -> out.merge(item, count, Integer::sum));
    }

    Node turn(Node n, Dir dir, boolean exit) {
        return f.swap(n, n.proto, dir, exit, (item, count) -> out.merge(item, count, Integer::sum));
    }

    @Test
    void onlyMachinesOfTheSameKindTakeEachOthersPlace() {
        Map<String, Proto> all = f.catalog.protos;
        assertTrue(all.get("fast_belt").replaces(all.get("belt")));
        assertTrue(all.get("belt").replaces(all.get("fast_belt")));
        assertTrue(all.get("electric_furnace").replaces(all.get("stone_furnace")));
        assertTrue(all.get("inserter").replaces(all.get("burner_inserter")));
        assertFalse(all.get("belt").replaces(all.get("belt")));
        assertFalse(all.get("chest").replaces(all.get("steel_chest")), "a smaller chest would spill");
        assertFalse(all.get("splitter").replaces(all.get("belt")));
        assertFalse(all.get("hall").replaces(all.get("assembler")));
        assertFalse(all.get("kiln").replaces(all.get("assembler")));
    }

    @Test
    void aBetterFurnaceGoesOnWithTheSameWork() {
        Crafter old = (Crafter) f.place("stone_furnace", p(0, 0), Dir.NORTH);
        old.insert(coal, 3);
        old.insert(ore, 2);
        run(30);
        old.damage = 20;
        // One ore is being smelted, and one coal burns.
        Crafter now = (Crafter) swap(old, "steel_furnace");
        assertSame(now, f.at(p(0, 0)));
        assertNull(f.byId(old.id));
        assertEquals(2, now.inputCount(0));
        assertEquals(2, now.burner.count);
        assertEquals(20, now.damage);
        assertTrue(out.isEmpty());
        run(70);
        assertEquals(2, now.outputCount(0));

        Crafter electric = (Crafter) swap(now, "electric_furnace");
        assertEquals(2, electric.outputCount(0));
        assertEquals(1, out.get(coal), "no place for fuel");
    }

    @Test
    void anInserterKeepsItsFilterAndItsHand() {
        Chest a = (Chest) f.place("chest", p(0, 0), Dir.NORTH), b = (Chest) f.place("chest", p(2, 0), Dir.NORTH);
        a.insert(ore, 10);
        Inserter arm = (Inserter) f.place("burner_inserter", p(1, 0), Dir.EAST);
        arm.insert(coal, 2);
        arm.setFilter(ore);
        run(5);
        assertEquals(ore, arm.held());
        Inserter now = (Inserter) swap(arm, "inserter");
        assertEquals(ore, now.filter());
        assertEquals(ore, now.held());
        assertTrue(out.getOrDefault(coal, 0) > 0);
        // Turned round it takes the ore back.
        Inserter back = (Inserter) turn(now, Dir.WEST, false);
        assertEquals(ore, back.held());
        assertEquals(ore, back.filter());
        assertEquals(Dir.WEST, back.dir);
        assertEquals(10, a.extract(ore, 100) + (b.extract(ore, 100)) + 1);
    }

    @Test
    void chestsKeepEverythingAndTheirLimit() {
        Chest c = (Chest) f.place("chest", p(0, 0), Dir.NORTH);
        c.insert(ore, 32 * f.catalog.stackSize(ore));
        c.limit = 3;
        Chest now = (Chest) swap(c, "steel_chest");
        assertEquals(3, now.limit);
        assertEquals(32 * f.catalog.stackSize(ore), now.extract(ore, Integer.MAX_VALUE));
        assertTrue(out.isEmpty());
        now.limit = now.item.length;
        assertEquals(48, ((Chest) turn(now, Dir.EAST, false)).limit);
    }

    @Test
    void beltsKeepTheirItems() {
        for (int x = 0; x < 5; x++) f.place("belt", p(x, 0), Dir.EAST);
        Belt first = f.belts.at(p(0, 0));
        for (int i = 0; i < 60; i++) {
            f.belts.put(first, 0, ore);
            f.belts.put(first, 1, plate);
            f.tick();
        }
        int before = f.belts.itemCount();
        assertTrue(before > 10);
        for (int x = 0; x < 5; x++) swap(f.at(p(x, 0)), "fast_belt");
        assertEquals(before, f.belts.itemCount() + out.values().stream().mapToInt(n -> n).sum());
        assertTrue(out.isEmpty());
        assertEquals(1, f.belts.lines().size());
        run(20);
        turn(f.at(p(2, 0)), Dir.SOUTH, false);
        run(20);
        assertEquals(before, f.belts.itemCount());
    }

    @Test
    void undergroundBeltsTurnRoundAsAPair() {
        BeltNode in = (BeltNode) f.place("underground", p(0, 0), Dir.EAST), exit = (BeltNode) f.place("underground", p(4, 0), Dir.EAST, true);
        assertSame(exit, f.mate(in));
        assertSame(in, f.mate(exit));
        for (int i = 0; i < 40; i++) {
            f.belts.put(in.belt, 0, ore);
            f.tick();
        }
        int before = f.belts.itemCount();
        in = (BeltNode) turn(in, Dir.WEST, true);
        exit = (BeltNode) turn(exit, Dir.WEST, false);
        assertSame(in, f.mate(exit), "what was the entrance is the exit now");
        assertEquals(before, f.belts.itemCount() + out.getOrDefault(ore, 0));
        run(50);
        assertEquals(before, f.belts.itemCount() + out.getOrDefault(ore, 0));
    }

    @Test
    void splittersKnowTheirOtherHalf() {
        BeltNode a = (BeltNode) f.place("splitter", p(0, 0), Dir.EAST);
        assertNull(f.mate(a));
        BeltNode b = (BeltNode) f.place("splitter", p(0, 1), Dir.EAST);
        assertSame(b, f.mate(a));
        b.setFilter(ore);
        b.belt.setFirst(Belt.FIRST_OUT);
        a = (BeltNode) turn(a, Dir.WEST, false);
        b = (BeltNode) turn(b, Dir.WEST, false);
        assertNotNull(f.mate(a));
        assertEquals(ore, b.filter());
        assertEquals(Belt.FIRST_OUT, b.belt.first());
    }

    @Test
    void turnedBoilersKeepTheirWater() {
        FactoryTest.powerPlant(f, 0, 0);
        run(100);
        long before = f.segments().stream().filter(s -> s.fluid == f.catalog.fluids.id("steam")).mapToLong(s -> s.amount).sum();
        assertTrue(before > 0);
        turn(f.at(p(0, 0)), Dir.WEST, false);
        long after = f.segments().stream().filter(s -> s.fluid == f.catalog.fluids.id("steam")).mapToLong(s -> s.amount).sum();
        assertEquals(before, after, 5);
    }
}
