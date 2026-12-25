package ferroworks.core;

import ferroworks.core.circuit.Circuits;
import ferroworks.core.circuit.Signals;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Combinator;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.power.Battery;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CircuitTest {
    final Factory f = new Factory(TestCatalog.create());
    final int iron = f.catalog.items.id("iron_plate"), gear = f.catalog.items.id("gear");

    static long p(int x, int z) {
        return Pos.of(x, 64, z);
    }

    Node put(String proto, int x, int z, Dir dir) {
        return f.place(proto, p(x, z), dir);
    }

    void wire(Node a, Node b, int color) {
        assertEquals(1, f.circuits.toggle(a.pos, Circuits.IN, b.pos, Circuits.IN, color));
    }

    void run(int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    int read(Node n, String signal) {
        return f.circuits.input(n.pos, Circuits.IN).getOrDefault(signal, 0);
    }

    @Test
    void redAndGreenAreSeparateAndSignalsAddUp() {
        Chest a = (Chest) put("chest", 0, 0, Dir.NORTH);
        Chest b = (Chest) put("chest", 2, 0, Dir.NORTH);
        Node pole = put("pole", 1, 2, Dir.NORTH);
        Chest c = (Chest) put("chest", 0, 4, Dir.NORTH);
        a.insert(iron, 5);
        b.insert(iron, 7);
        c.insert(gear, 3);
        wire(a, pole, Circuits.RED);
        wire(pole, b, Circuits.RED);
        wire(a, c, Circuits.GREEN);
        run(1);
        // The pole joins the two red wires.
        assertEquals(12, read(pole, "iron_plate"));
        assertEquals(12, read(b, "iron_plate"));
        assertEquals(0, read(b, "gear"));
        // Green is its own network.
        assertEquals(3, f.circuits.network(c.pos, Circuits.GREEN, Circuits.IN).get("gear"));
        assertEquals(5, f.circuits.network(c.pos, Circuits.GREEN, Circuits.IN).get("iron_plate"));
        assertEquals(0, f.circuits.network(pole.pos, Circuits.GREEN, Circuits.IN).size());
        // Taking a wire away splits the network again.
        assertEquals(0, f.circuits.toggle(pole.pos, 0, b.pos, 0, Circuits.RED));
        run(1);
        // Without a wire, chest b is on no network.
        assertEquals(0, read(b, "iron_plate"));
        assertEquals(7, b.count(iron));
    }

    @Test
    void tanksAndAccumulatorsTellTheirContents() {
        Node tank = put("tank", 0, 0, Dir.NORTH);
        Node acc = put("accumulator", 2, 0, Dir.NORTH);
        int water = f.catalog.fluids.id("water");
        f.segments();
        tank.boxes()[0].segment.fill(water, 12_500 * 1000 / 1000 * 1);
        ((Battery) acc).add(acc.proto.supply() * 1000L / 2);
        wire(tank, acc, Circuits.GREEN);
        run(1);
        Map<String, Integer> s = f.circuits.input(acc.pos, Circuits.IN);
        assertEquals(12, s.getOrDefault(Signals.fluid("water"), 0) + (s.getOrDefault(Signals.fluid("water"), 0) == 12 ? 0 : 0));
        assertTrue(s.getOrDefault(Signals.fluid("water"), 0) > 0, "tank fluid " + s);
        assertEquals(50, s.get(Signals.VIRTUAL + "a"));
    }

    Circuits.Setup setup(Node n) {
        return f.circuits.setup(n.pos);
    }

    @Test
    void constantCombinatorGivesOutWhatIsSet() {
        Combinator k = (Combinator) put("constant", 0, 0, Dir.NORTH);
        Chest chest = (Chest) put("chest", 2, 0, Dir.NORTH);
        Circuits.Setup s = setup(k);
        s.signals[0] = "signal:a";
        s.counts[0] = 4;
        s.signals[1] = "iron_plate";
        s.counts[1] = -2;
        wire(k, chest, Circuits.RED);
        run(1);
        assertEquals(4, read(chest, "signal:a"));
        assertEquals(-2, read(chest, "iron_plate"));
        s.on = false;
        run(1);
        assertEquals(0, read(chest, "signal:a"));
    }

    Combinator chain(String kind, int x) {
        return (Combinator) put(kind, x, 0, Dir.NORTH);
    }

    @Test
    void arithmeticCombinatorWorksOneTickLater() {
        Combinator k = (Combinator) put("constant", 0, 0, Dir.NORTH);
        Combinator a = chain("arithmetic", 2);
        Chest out = (Chest) put("chest", 4, 0, Dir.NORTH);
        Circuits.Setup c = setup(k);
        c.signals[0] = "signal:a";
        c.counts[0] = 6;
        Circuits.Setup s = setup(a);
        s.left = "signal:a";
        s.op = Circuits.Setup.MUL;
        s.constant = 7;
        s.out = "signal:b";
        // Into the back (south, opposite of north) and out of the front (north).
        assertEquals(1, f.circuits.toggle(k.pos, 0, a.pos, Circuits.IN, Circuits.RED));
        assertEquals(1, f.circuits.toggle(a.pos, Circuits.OUT, out.pos, 0, Circuits.GREEN));
        f.tick();
        assertEquals(0, read(out, "signal:b"), "nothing in the first tick");
        f.tick();
        assertEquals(42, read(out, "signal:b"));
        // The output side does not join the input side.
        assertEquals(0, read(out, "signal:a"));
        for (int op : new int[]{Circuits.Setup.ADD, Circuits.Setup.SUB, Circuits.Setup.DIV, Circuits.Setup.MOD, Circuits.Setup.SHL, Circuits.Setup.SHR,
                Circuits.Setup.AND, Circuits.Setup.OR, Circuits.Setup.XOR}) {
            s.op = op;
            run(2);
            int want = Circuits.operate(6, op, 7);
            assertEquals(want, read(out, "signal:b"), "op " + op);
        }
        s.op = Circuits.Setup.DIV;
        s.constant = 0;
        run(2);
        assertEquals(0, read(out, "signal:b"), "division by zero gives zero");
    }

    @Test
    void eachWorksOnEverySignal() {
        Combinator k = (Combinator) put("constant", 0, 0, Dir.NORTH);
        Combinator a = chain("arithmetic", 2);
        Circuits.Setup c = setup(k);
        c.signals[0] = "iron_plate";
        c.counts[0] = 3;
        c.signals[1] = "gear";
        c.counts[1] = 5;
        Circuits.Setup s = setup(a);
        s.left = Signals.EACH;
        s.op = Circuits.Setup.MUL;
        s.constant = 2;
        s.out = Signals.EACH;
        f.circuits.toggle(k.pos, 0, a.pos, Circuits.IN, Circuits.RED);
        run(2);
        Map<String, Integer> out = f.circuits.output(a);
        assertEquals(6, out.get("iron_plate"));
        assertEquals(10, out.get("gear"));
    }

    @Test
    void deciderCombinatorCompares() {
        Combinator k = (Combinator) put("constant", 0, 0, Dir.NORTH);
        Combinator d = chain("decider", 2);
        Circuits.Setup c = setup(k);
        c.signals[0] = "iron_plate";
        c.counts[0] = 10;
        c.signals[1] = "gear";
        c.counts[1] = 2;
        Circuits.Setup s = setup(d);
        s.left = "iron_plate";
        s.op = Circuits.Setup.GT;
        s.constant = 5;
        s.out = "signal:x";
        f.circuits.toggle(k.pos, 0, d.pos, Circuits.IN, Circuits.RED);
        run(2);
        assertEquals(1, f.circuits.output(d).get("signal:x"));
        s.copy = true;
        s.out = "iron_plate";
        run(2);
        assertEquals(10, f.circuits.output(d).get("iron_plate"));
        s.out = "signal:x";
        s.op = Circuits.Setup.LT;
        run(2);
        assertTrue(f.circuits.output(d).isEmpty());
        // Each: every signal above 1, giving out its count.
        s.left = Signals.EACH;
        s.out = Signals.EACH;
        s.op = Circuits.Setup.GT;
        s.constant = 1;
        run(2);
        assertEquals(Map.of("iron_plate", 10, "gear", 2), f.circuits.output(d));
        // Anything and everything.
        s.copy = false;
        s.left = Signals.ANYTHING;
        s.out = "signal:y";
        s.constant = 5;
        run(2);
        assertEquals(1, f.circuits.output(d).get("signal:y"));
        s.left = Signals.EVERYTHING;
        run(2);
        assertEquals(null, f.circuits.output(d).get("signal:y"));
        s.constant = 1;
        run(2);
        assertEquals(1, f.circuits.output(d).get("signal:y"));
    }

    @Test
    void feedbackLoopDoesNotRunForever() {
        Combinator a = chain("arithmetic", 0);
        Circuits.Setup s = setup(a);
        s.left = "signal:a";
        s.op = Circuits.Setup.ADD;
        s.constant = 1;
        s.out = "signal:a";
        // Output back into its own input.
        assertEquals(1, f.circuits.toggle(a.pos, Circuits.OUT, a.pos, Circuits.IN, Circuits.RED));
        run(5);
        assertEquals(5, f.circuits.output(a).get("signal:a"));
        run(5);
        assertEquals(10, f.circuits.output(a).get("signal:a"));
    }

    @Test
    void inserterObeysItsCircuitCondition() {
        Chest from = (Chest) put("chest", 0, 0, Dir.NORTH);
        Inserter arm = (Inserter) f.place("burner_inserter", p(1, 0), Dir.EAST);
        arm.insert(f.catalog.items.id("coal"), 5);
        Chest to = (Chest) put("chest", 2, 0, Dir.NORTH);
        from.insert(iron, 20);
        wire(from, arm, Circuits.RED);
        Circuits.Setup s = setup(arm);
        s.condition = true;
        s.condLeft = "iron_plate";
        s.cmp = Circuits.Setup.GT;
        s.condConstant = 15;
        run(200);
        int moved = 20 - from.count(iron);
        assertTrue(moved > 0, "moves while there are more than 15: " + moved);
        assertTrue(from.count(iron) >= 14, "stops near 15: " + from.count(iron));
        assertEquals(Node.Status.DISABLED, arm.status);
        assertFalse(f.circuits.enabled(arm));
        // Taking the condition away lets it go on.
        s.condition = false;
        run(400);
        assertEquals(0, from.count(iron));
        assertEquals(20, to.count(iron));
    }

    @Test
    void conditionOnlyCountsWhenWired() {
        Chest from = (Chest) put("chest", 0, 0, Dir.NORTH);
        Inserter arm = (Inserter) f.place("burner_inserter", p(1, 0), Dir.EAST);
        arm.insert(f.catalog.items.id("coal"), 5);
        put("chest", 2, 0, Dir.NORTH);
        from.insert(iron, 3);
        Circuits.Setup s = setup(arm);
        s.condition = true;
        s.condLeft = "iron_plate";
        s.cmp = Circuits.Setup.GT;
        s.condConstant = 100;
        run(200);
        assertEquals(0, from.count(iron), "not wired, so the condition does nothing");
    }

    @Test
    void saveAndLoadKeepsWiresAndSettings(@TempDir Path dir) throws Exception {
        Chest a = (Chest) put("chest", 0, 0, Dir.NORTH);
        Combinator k = chain("arithmetic", 2);
        a.insert(iron, 9);
        f.circuits.toggle(a.pos, 0, k.pos, Circuits.IN, Circuits.GREEN);
        Circuits.Setup s = setup(k);
        s.left = "iron_plate";
        s.op = Circuits.Setup.ADD;
        s.constant = 3;
        s.out = "signal:c";
        run(3);
        assertEquals(12, f.circuits.output(k).get("signal:c"));
        RegionStore store = new RegionStore(dir);
        store.save(f);
        Factory g = new Factory(TestCatalog.create());
        new RegionStore(dir).load(g);
        assertEquals(1, g.circuits.wires().size());
        assertEquals(Circuits.GREEN, g.circuits.wires().get(0).color());
        assertEquals("iron_plate", g.circuits.setting(k.pos).left);
        assertEquals(3, g.circuits.setting(k.pos).constant);
        g.tick();
        assertEquals(12, g.circuits.output(g.at(k.pos)).get("signal:c"));
    }

    @Test
    void removingABlockTakesItsWiresAway() {
        Chest a = (Chest) put("chest", 0, 0, Dir.NORTH);
        Chest b = (Chest) put("chest", 2, 0, Dir.NORTH);
        wire(a, b, Circuits.RED);
        f.remove(a, (item, n) -> {});
        assertTrue(f.circuits.wires().isEmpty());
    }
}
