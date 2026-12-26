package ferroworks.mod.test;

import ferroworks.core.Factory;
import ferroworks.core.circuit.Circuits;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Combinator;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.net.Packets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.node;
import static ferroworks.mod.test.FactoryTests.put;

/** Circuit wires, combinators, circuit conditions, copies and saving. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class CircuitTests {
    private static long pos(GameTestHelper h, int x, int y, int z) {
        return h.absolutePos(new BlockPos(x, y, z)).asLong();
    }

    @GameTest(template = "large")
    public static void wiresJoinBlocksAndPolesInTheWorld(GameTestHelper h) {
        Factory f = factory(h);
        Node chest = put(h, "iron_chest", 1, 2, 1, Direction.NORTH);
        Node pole = put(h, "small_pole", 3, 2, 1, Direction.NORTH);
        Node other = put(h, "steel_chest", 5, 2, 1, Direction.NORTH);
        ((Chest) chest).insert(FactoryTests.id(h, FactoryTests.ours("iron_plate")), 6);
        h.assertTrue(f.circuits.toggle(chest.pos, 0, pole.pos, 0, Circuits.RED) == 1, "red wire to the pole");
        h.assertTrue(f.circuits.toggle(pole.pos, 0, other.pos, 0, Circuits.RED) == 1, "red wire from the pole");
        h.assertTrue(f.circuits.toggle(chest.pos, 0, other.pos, 0, Circuits.GREEN) == 1, "green wire");
        h.runAfterDelay(3, () -> {
            h.assertTrue(f.circuits.input(other.pos, Circuits.IN).getOrDefault("ferroworks:iron_plate", 0) == 12, "red and green both carry the chest: "
                    + f.circuits.input(other.pos, Circuits.IN));
            h.assertTrue(f.circuits.network(other.pos, Circuits.RED, Circuits.IN).getOrDefault("ferroworks:iron_plate", 0) == 6, "red alone");
            h.assertTrue(f.circuits.toggle(chest.pos, 0, pole.pos, 0, Circuits.RED) == 0, "the same wire again goes away");
            h.assertTrue(f.circuits.wiresAt(pole.pos).size() == 1 && f.circuits.wiresAt(other.pos).size() == 2, "two wires are left: " + f.circuits.wiresAt(other.pos));
            h.assertTrue(Packets.CircuitWires.of(f).wires().length == f.circuits.wires().size() * 3, "wires are sent to clients");
            h.succeed();
        });
    }

    /** A machine may hold more of an item than one stack of the game, but a larger stack in a hand could not be saved. */
    @GameTest(template = "large")
    public static void aWindowHandsOutNoMoreThanAStack(GameTestHelper h) {
        Chest chest = (Chest) put(h, "iron_chest", 1, 2, 1, Direction.NORTH);
        int plate = FactoryTests.id(h, FactoryTests.ours("iron_plate"));
        chest.set(0, plate, 1000);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), chest);
        menu.clicked(0, 0, net.minecraft.world.inventory.ClickType.PICKUP, p);
        ItemStack held = menu.getCarried();
        h.assertTrue(held.getCount() == held.getMaxStackSize(), "one stack in the hand, not " + held.getCount());
        h.assertTrue(chest.count[0] == 1000 - held.getCount(), "the rest stays: " + chest.count[0]);
        held.save(h.getLevel().registryAccess());
        h.succeed();
    }

    @GameTest(template = "large", timeoutTicks = 400)
    public static void combinatorChainControlsAnInserter(GameTestHelper h) {
        Factory f = factory(h);
        Chest from = (Chest) put(h, "iron_chest", 1, 2, 2, Direction.NORTH);
        Inserter arm = (Inserter) put(h, "burner_inserter", 2, 2, 2, Direction.EAST);
        Chest to = (Chest) put(h, "iron_chest", 3, 2, 2, Direction.NORTH);
        arm.insert(FactoryTests.id(h, net.minecraft.world.item.Items.COAL), 10);
        int iron = FactoryTests.id(h, FactoryTests.ours("iron_plate"));
        from.insert(iron, 30);
        // Decider combinator facing north: input at the south side, output at the north side.
        Combinator d = (Combinator) put(h, "decider_combinator", 1, 2, 4, Direction.NORTH);
        Circuits.Setup s = f.circuits.setup(d.pos);
        s.left = "ferroworks:iron_plate";
        s.op = Circuits.Setup.GT;
        s.constant = 20;
        s.out = "signal:a";
        f.circuits.toggle(from.pos, 0, d.pos, Circuits.IN, Circuits.RED);
        f.circuits.toggle(d.pos, Circuits.OUT, arm.pos, 0, Circuits.GREEN);
        Circuits.Setup c = f.circuits.setup(arm.pos);
        c.condition = true;
        c.condLeft = "signal:a";
        c.cmp = Circuits.Setup.GT;
        c.condConstant = 0;
        h.runAfterDelay(150, () -> {
            int left = from.count(iron);
            h.assertTrue(left >= 18 && left <= 25 && left < 30, "stops when the chest is down to about 20: " + left);
            h.assertTrue(to.count(iron) > 0, "moved some");
            h.assertTrue(f.circuits.input(d.pos, Circuits.IN).getOrDefault("ferroworks:iron_plate", 0) == left, "decider reads the chest");
            from.insert(iron, 10);
            h.runAfterDelay(200, () -> {
                h.assertTrue(from.count(iron) < left + 10, "goes on when there is more again: " + from.count(iron)
                        + " in " + f.circuits.input(d.pos, Circuits.IN) + " out " + f.circuits.output(d) + " arm " + f.circuits.input(arm.pos, Circuits.IN)
                        + " to " + to.count(iron) + " held " + f.catalog.items.name(arm.held()) + " x" + arm.count() + " dir " + arm.dir + " phase " + arm.phase() + " target " + arm.hasTarget() + " source " + arm.hasSource() + " enabled " + f.circuits.enabled(arm) + " status " + arm.status + " wires " + f.circuits.wiresAt(d.pos));
                h.succeed();
            });
        });
    }

    @GameTest(template = "large")
    public static void blueprintCopiesWiresAndSettings(GameTestHelper h) {
        Factory f = factory(h);
        Node chest = put(h, "iron_chest", 1, 2, 1, Direction.NORTH);
        Combinator k = (Combinator) put(h, "constant_combinator", 3, 2, 1, Direction.NORTH);
        Circuits.Setup s = f.circuits.setup(k.pos);
        s.signals[0] = "signal:b";
        s.counts[0] = 8;
        f.circuits.toggle(chest.pos, 0, k.pos, 0, Circuits.GREEN);
        Blueprint b = Blueprint.copy(h.getLevel(), f, h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(3, 2, 1)));
        h.assertTrue(b != null && b.wires().size() == 1, "the wire is copied");
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        BlueprintItem.paste(h.getLevel(), p, b, h.absolutePos(new BlockPos(2, 2, 4)));
        Node copy = node(h, new BlockPos(3, 2, 4));
        h.assertTrue(copy instanceof Combinator, "combinator copied");
        Circuits.Setup cs = f.circuits.setting(copy.pos);
        h.assertTrue(cs != null && cs.counts[0] == 8 && cs.signals[0].equals("signal:b"), "settings copied");
        h.assertTrue(f.circuits.wiresAt(copy.pos).size() == 1, "wire copied");
        // Other tests in the same batch join and cut wires, and a change of the wires empties the signals until the next tick.
        h.succeedWhen(() -> h.assertTrue(f.circuits.input(copy.pos, Circuits.IN).getOrDefault("signal:b", 0) == 8, "copied combinator gives out its signal"));
    }

    @GameTest(template = "large")
    public static void circuitWindowChangesSettings(GameTestHelper h) {
        Factory f = factory(h);
        Combinator k = (Combinator) put(h, "arithmetic_combinator", 2, 2, 2, Direction.NORTH);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(net.minecraft.world.phys.Vec3.atCenterOf(BlockPos.of(k.pos)));
        NodeMenu menu = new NodeMenu(1, p.getInventory(), f, k);
        menu.circuitEdit(p, new Packets.CircuitEdit(k.pos, NodeMenu.C_LEFT, 0, 0, "signal:each"));
        menu.circuitEdit(p, new Packets.CircuitEdit(k.pos, NodeMenu.C_CONST_SET, 0, 3, ""));
        menu.circuitEdit(p, new Packets.CircuitEdit(k.pos, NodeMenu.C_OUT, 0, 0, "signal:each"));
        Circuits.Setup s = f.circuits.setting(k.pos);
        h.assertTrue(s.left.equals("signal:each") && s.constant == 3 && s.out.equals("signal:each"), "settings from the window");
        h.assertTrue(menu.showsCircuits() && menu.circuitState().setup().equals(s.text()), "window shows them");
        // A change meant for another machine is ignored.
        menu.circuitEdit(p, new Packets.CircuitEdit(k.pos + 1, NodeMenu.C_CONST_SET, 0, 9, ""));
        h.assertTrue(s.constant == 3, "other position ignored");
        h.succeed();
    }

    @GameTest(template = "large")
    public static void researchUnlocksTheCircuitNetwork(GameTestHelper h) {
        var r = ferroworks.mod.research.ResearchData.get(h.getLevel().getServer()).research;
        boolean before = r.isDone("ferroworks:circuit_network");
        h.assertFalse(r.unlocked("ferroworks:red_wire") && !before, "wires wait for the research");
        h.succeed();
    }

    @GameTest(template = "large")
    public static void savingAndLoadingKeepsWiresAndSettings(GameTestHelper h) {
        Factory f = factory(h);
        Node chest = put(h, "iron_chest", 1, 2, 1, Direction.NORTH);
        Combinator k = (Combinator) put(h, "constant_combinator", 3, 2, 1, Direction.NORTH);
        Circuits.Setup s = f.circuits.setup(k.pos);
        s.signals[0] = "signal:c";
        s.counts[0] = 5;
        f.circuits.toggle(chest.pos, 0, k.pos, 0, Circuits.RED);
        try {
            java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ferroworks-circuit");
            var store = new ferroworks.core.save.RegionStore(dir);
            store.save(f);
            Factory g = new Factory(f.catalog);
            new ferroworks.core.save.RegionStore(dir).load(g);
            h.assertTrue(g.circuits.wiresAt(k.pos).size() == 1, "wire loaded");
            Circuits.Setup loaded = g.circuits.setting(k.pos);
            h.assertTrue(loaded != null && loaded.counts[0] == 5 && loaded.signals[0].equals("signal:c"), "settings loaded");
            for (java.nio.file.Path file : java.nio.file.Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).toList()) java.nio.file.Files.deleteIfExists(file);
        } catch (java.io.IOException e) {
            h.fail("saving failed: " + e);
        }
        h.succeed();
    }
}
