package ferroworks.mod.test;

import com.mojang.serialization.JsonOps;
import ferroworks.core.Factory;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.robot.LogisticChest;
import ferroworks.core.robot.LogisticChest.Role;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Roboport;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Readout;
import ferroworks.mod.block.Handling;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.robot.BookItem;
import ferroworks.mod.robot.PlannerItem;
import ferroworks.mod.robot.Robots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.node;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/**
 * Robots in the world, and the tools that give them orders. Each test is a batch of its own, because a roboport reaches much
 * further than the room of a test.
 */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class RobotTests {
    private RobotTests() {}

    private static final String ROOM = "large";

    /** A roboport in the corner that always has electricity. Nothing is left of a test before it that has failed. */
    private static Roboport port(GameTestHelper h, int carriers, int builders) {
        for (Roboport old : List.copyOf(factory(h).fleet.ports())) h.getLevel().removeBlock(BlockPos.of(old.pos), false);
        for (Order o : List.copyOf(factory(h).fleet.orders())) factory(h).fleet.cancel(o.pos);
        for (Node n : factory(h).fleet.damaged()) n.damage = 0;
        Roboport p = (Roboport) put(h, "roboport", 0, 1, 0, Direction.NORTH);
        if (carriers > 0) give(h, p, Robots.LOGISTIC.get(), carriers);
        if (builders > 0) give(h, p, Robots.CONSTRUCTION.get(), builders);
        h.onEachTick(() -> {
            if (factory(h).byId(p.id) == p) factory(h).feed(p, Math.max(0, p.demand - p.intake()));
        });
        return p;
    }

    private static LogisticChest chest(GameTestHelper h, Role role, int x, int z) {
        return (LogisticChest) put(h, Robots.chest(role), x, 1, z, Direction.NORTH);
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = FakePlayerFactory.getMinecraft(h.getLevel());
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.moveTo(h.absoluteVec(new Vec3(7, 3, 7)));
        return p;
    }

    private static FactoryLevel home(GameTestHelper h) {
        return FactoryLevel.get(h.getLevel());
    }

    /** Ends the test and takes the roboport away, so that the next one starts alone. */
    private static void done(GameTestHelper h, Runnable all) {
        h.startSequence().thenWaitUntil(all).thenExecute(() -> {
            h.setBlock(0, 1, 0, Blocks.AIR);
            for (Order o : List.copyOf(factory(h).fleet.orders())) factory(h).fleet.cancel(o.pos);
        }).thenSucceed();
    }

    private static boolean idle(GameTestHelper h) {
        return factory(h).fleet.orders().isEmpty() && factory(h).fleet.robots().isEmpty();
    }

    // ---- Construction robots ----

    /** A blueprint without the blocks for it becomes orders. Robots bring the blocks, with their settings. */
    @GameTest(template = ROOM, batch = "robots_build", timeoutTicks = 900)
    public static void robotsBuildABlueprint(GameTestHelper h) {
        Factory f = factory(h);
        ((Inserter) put(h, "inserter", 2, 2, 2, Direction.EAST)).setFilter(id(h, ours("iron_gear")));
        h.setBlock(3, 2, 2, Blocks.STONE_BRICKS);
        LogisticChest asks = (LogisticChest) put(h, "requester_chest", 4, 2, 2, Direction.NORTH);
        asks.request(2, id(h, ours("circuit")), 70);
        asks.setFromBuffers(true);
        Blueprint b = Blueprint.copy(h.getLevel(), f, h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(4, 2, 2)));
        LogisticChest store = chest(h, Role.PASSIVE, 2, 0);
        give(h, store, ours("inserter"), 1);
        give(h, store, Items.STONE_BRICKS, 5);
        port(h, 0, 3);
        ServerPlayer p = player(h);
        BlockPos at = h.absolutePos(new BlockPos(7, 1, 7));
        BlueprintItem.paste(h.getLevel(), p, b, at);
        h.assertTrue(f.fleet.orders().size() == 3 && f.at(b.origin(at).asLong()) == null, "three orders, nothing is built yet");
        BlueprintItem.paste(h.getLevel(), p, b, at);
        h.assertTrue(f.fleet.orders().size() == 3, "the same again changes nothing");
        // One of them is still missing.
        h.runAfterDelay(300, () -> {
            h.assertTrue(f.fleet.orders().size() == 1, "waits for the chest, " + f.fleet.orders().size() + " orders left");
            give(h, store, ours("requester_chest"), 1);
        });
        done(h, () -> {
            h.assertTrue(idle(h), "still busy");
            BlockPos origin = b.origin(at);
            h.assertTrue(f.at(origin.asLong()) instanceof Inserter i && i.filter() == id(h, ours("iron_gear")), "the inserter has its filter");
            h.assertTrue(h.getLevel().getBlockState(origin.east()).is(Blocks.STONE_BRICKS), "an ordinary block");
            h.assertTrue(f.at(origin.east(2).asLong()) instanceof LogisticChest c && c.wants(0) == id(h, ours("circuit")) && c.amount(0) == 70 && c.fromBuffers(), "the chest has its requests");
            h.assertTrue(count(h, store, Items.STONE_BRICKS) == 4 && count(h, store, ours("inserter")) == 0, "what was used is gone");
        });
    }

    /** What a robot takes away comes into a chest with everything that was inside. */
    @GameTest(template = ROOM, batch = "robots_remove", timeoutTicks = 900)
    public static void robotsTakeAwayAndCarryIn(GameTestHelper h) {
        Factory f = factory(h);
        give(h, put(h, "iron_chest", 7, 1, 7, Direction.NORTH), Items.COAL, 9);
        h.setBlock(8, 1, 7, Blocks.STONE_BRICKS);
        h.setBlock(9, 1, 7, Blocks.CHEST);
        LogisticChest store = chest(h, Role.STORAGE, 2, 0);
        port(h, 0, 4);
        ServerPlayer p = player(h);
        BlockPos a = h.absolutePos(new BlockPos(7, 1, 7)), b = h.absolutePos(new BlockPos(9, 1, 7));
        PlannerItem.mark(h.getLevel(), p, PlannerItem.Mode.MACHINES, a, b);
        h.assertTrue(f.fleet.orders().size() == 1, "only the machine");
        PlannerItem.mark(h.getLevel(), p, PlannerItem.Mode.CANCEL, a, b);
        h.assertTrue(f.fleet.orders().isEmpty(), "called off");
        PlannerItem.mark(h.getLevel(), p, PlannerItem.Mode.EVERYTHING, a, b);
        h.assertTrue(f.fleet.orders().size() == 2, "a chest of the game can hold what robots do not carry");
        done(h, () -> {
            h.assertTrue(idle(h), "still busy");
            h.assertTrue(h.getBlockState(new BlockPos(7, 1, 7)).isAir() && h.getBlockState(new BlockPos(8, 1, 7)).isAir(), "both are gone");
            h.assertBlockPresent(Blocks.CHEST, new BlockPos(9, 1, 7));
            h.assertTrue(count(h, store, Items.COAL) == 9 && count(h, store, ours("iron_chest")) == 1 && count(h, store, Items.STONE_BRICKS) == 1, "all of it is in the chest");
        });
    }

    /** A better machine takes the place of the old one and keeps its settings. The old one comes back. */
    @GameTest(template = ROOM, batch = "robots_upgrade", timeoutTicks = 900)
    public static void robotsUpgrade(GameTestHelper h) {
        Factory f = factory(h);
        f.research.finish("ferroworks:fast_inserters");
        f.research.finish("ferroworks:logistics_2");
        ((Inserter) put(h, "inserter", 7, 1, 7, Direction.EAST)).setFilter(id(h, ours("iron_gear")));
        put(h, "transport_belt", 8, 1, 7, Direction.EAST);
        LogisticChest from = chest(h, Role.PASSIVE, 2, 0), store = chest(h, Role.STORAGE, 4, 0);
        BlockPos arm = new BlockPos(7, 1, 7), belt = new BlockPos(8, 1, 7);
        for (BlockPos pos : List.of(arm, belt)) {
            var to = PlannerItem.better(h.getLevel(), (ferroworks.mod.block.MachineBlock) h.getBlockState(pos).getBlock());
            h.assertTrue(to != null, "nothing better than " + h.getBlockState(pos));
            give(h, from, to.asItem(), 1);
        }
        port(h, 0, 2);
        PlannerItem.mark(h.getLevel(), player(h), PlannerItem.Mode.UPGRADE, h.absolutePos(arm), h.absolutePos(belt));
        h.assertTrue(f.fleet.orders().size() == 2, "two orders");
        done(h, () -> {
            h.assertTrue(idle(h), "still busy");
            h.assertTrue(node(h, arm) instanceof Inserter i && i.proto.name().equals("fast_inserter") && i.filter() == id(h, ours("iron_gear")), "a fast inserter with the filter");
            h.assertTrue(node(h, belt).proto.name().equals("fast_transport_belt"), "a fast belt");
            h.assertTrue(count(h, store, ours("inserter")) == 1 && count(h, store, ours("transport_belt")) == 1, "the old ones are in the chest");
        });
    }

    /** Robots repair what is damaged and build what was destroyed once more, with its recipe. */
    @GameTest(template = ROOM, batch = "robots_repair", timeoutTicks = 1200)
    public static void robotsRepairAndRebuild(GameTestHelper h) {
        Factory f = factory(h);
        Crafter a = (Crafter) put(h, "assembler", 7, 1, 7, Direction.EAST);
        a.setRecipe(f.catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        Node wall = put(h, "iron_chest", 9, 1, 7, Direction.NORTH);
        LogisticChest from = chest(h, Role.PASSIVE, 2, 0);
        give(h, from, ours("assembler"), 1);
        Roboport port = port(h, 0, 2);
        give(h, port, ours("repair_kit"), 5);
        FactoryLevel home = home(h);
        h.assertFalse(home.hurt(wall, wall.proto.health() / 2), "damaged");
        h.assertTrue(home.hurt(a, a.proto.health()), "destroyed");
        BlockPos pos = new BlockPos(7, 1, 7);
        h.assertTrue(node(h, pos) == null && f.fleet.orders().size() == 1, "an order in its place");
        done(h, () -> {
            h.assertTrue(idle(h) && wall.damage == 0, "still busy");
            h.assertTrue(node(h, pos) instanceof Crafter c && c != a && c.recipe() == a.recipe() && c.dir == a.dir, "the same machine again");
            h.assertTrue(count(h, from, ours("assembler")) == 0, "built from the chest");
        });
    }

    /** An order that nobody has carried out yet ends when a player places the block, and the block gets the settings. */
    @GameTest(template = ROOM, batch = "robots_ghost", timeoutTicks = 200)
    public static void playersFillInGhosts(GameTestHelper h) {
        Factory f = factory(h);
        Chest c = (Chest) put(h, "iron_chest", 3, 1, 3, Direction.NORTH);
        c.limit = 4;
        BlockPos from = h.absolutePos(new BlockPos(3, 1, 3)), at = h.absolutePos(new BlockPos(7, 1, 7));
        Blueprint b = Blueprint.copy(h.getLevel(), f, from, from);
        port(h, 0, 0);
        ServerPlayer p = player(h);
        BlueprintItem.paste(h.getLevel(), p, b, at);
        BlockPos pos = b.origin(at);
        h.assertTrue(f.fleet.order(pos.asLong()) != null, "no robots yet, the order waits");
        h.setBlock(7, 0, 7, Blocks.STONE);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ours("iron_chest")));
        click(h, p, at.below());
        done(h, () -> {
            h.assertTrue(f.at(pos.asLong()) instanceof Chest, "placed by hand, " + h.getLevel().getBlockState(pos));
            h.assertTrue(f.fleet.orders().isEmpty(), "the order is done");
            h.assertTrue(f.at(pos.asLong()) instanceof Chest n && n.limit == 4, "with its limit");
        });
    }

    // ---- Logistic robots ----

    /** Out of the active chest into storage, out of the passive one to whoever asks. */
    @GameTest(template = ROOM, batch = "robots_carry", timeoutTicks = 900)
    public static void robotsBringWhatIsAskedFor(GameTestHelper h) {
        LogisticChest passive = chest(h, Role.PASSIVE, 2, 7), active = chest(h, Role.ACTIVE, 4, 7), store = chest(h, Role.STORAGE, 6, 7),
                asks = chest(h, Role.REQUESTER, 8, 7);
        give(h, passive, Items.COAL, 20);
        give(h, active, Items.STONE, 3);
        store.setFilter(id(h, Items.STONE));
        asks.request(0, id(h, Items.COAL), 5);
        port(h, 6, 0);
        done(h, () -> {
            h.assertTrue(idle(h), "still busy");
            h.assertTrue(count(h, asks, Items.COAL) == 5 && count(h, passive, Items.COAL) == 15, "five coal, " + count(h, asks, Items.COAL));
            h.assertTrue(count(h, store, Items.STONE) == 3 && count(h, active, Items.STONE) == 0, "stone put away");
        });
    }

    // ---- Windows ----

    @GameTest(template = ROOM)
    public static void requestsAreSetInTheWindow(GameTestHelper h) {
        ServerPlayer p = player(h);
        LogisticChest asks = chest(h, Role.REQUESTER, 7, 6);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), asks);
        int gear = id(h, ours("iron_gear"));
        h.assertTrue(menu.clickMenuButton(p, NodeMenu.requestButton(3, ours("iron_gear"))) && asks.wants(3) == gear && asks.amount(3) == ours("iron_gear").getDefaultMaxStackSize(), "asks for a stack");
        h.assertTrue(menu.clickMenuButton(p, NodeMenu.amountButton(3, 777)) && asks.amount(3) == 777, "777 of them");
        h.assertTrue(menu.wants(3) == ours("iron_gear"), "the window shows it");
        h.assertFalse(menu.clickMenuButton(p, NodeMenu.amountButton(4, 5)), "there is nothing in this place");
        boolean clears = asks.clears(), buffers = asks.fromBuffers();
        menu.clickMenuButton(p, NodeMenu.ruleButton(0));
        menu.clickMenuButton(p, NodeMenu.ruleButton(1));
        h.assertTrue(asks.clears() != clears && asks.fromBuffers() != buffers, "both rules");
        h.assertTrue(menu.clickMenuButton(p, NodeMenu.requestButton(3, Items.AIR)) && asks.wants(3) == 0, "asks for nothing");

        LogisticChest store = chest(h, Role.STORAGE, 8, 6), passive = chest(h, Role.PASSIVE, 9, 6);
        NodeMenu other = new NodeMenu(2, p.getInventory(), factory(h), store);
        h.assertTrue(other.clickMenuButton(p, NodeMenu.filterButton(Items.COAL)) && store.filter() == id(h, Items.COAL), "a storage chest has a filter");
        h.assertFalse(other.clickMenuButton(p, NodeMenu.requestButton(0, Items.COAL)), "but no requests");
        h.assertFalse(new NodeMenu(3, p.getInventory(), factory(h), passive).clickMenuButton(p, NodeMenu.requestButton(0, Items.COAL)), "nor has this one");
        h.succeed();
    }

    /** Robots go into the upper row of a roboport, repair kits into the lower one, and nothing else fits. */
    @GameTest(template = ROOM)
    public static void roboportTakesRobotsAndKits(GameTestHelper h) {
        Roboport port = (Roboport) put(h, "roboport", 7, 1, 6, Direction.NORTH);
        ServerPlayer p = player(h);
        p.getInventory().setItem(9, new ItemStack(Robots.LOGISTIC.get(), 20));
        p.getInventory().setItem(10, new ItemStack(ours("repair_kit")));
        p.getInventory().setItem(11, new ItemStack(Items.COAL, 5));
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), port);
        int first = menu.layout.size();
        for (int i = 0; i < 3; i++) menu.clicked(first + i, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(port.count[0] == 20 && port.item[0] == id(h, Robots.LOGISTIC.get()), "robots above");
        h.assertTrue(port.count[Roboport.ROBOTS] == 1 && port.item[Roboport.ROBOTS] == id(h, ours("repair_kit")), "kits below");
        h.assertTrue(p.getInventory().countItem(Items.COAL) == 5, "no coal");
        menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(port.count[0] == 0 && p.getInventory().countItem(Robots.LOGISTIC.get()) == 20, "and back");
        h.getLevel().destroyBlock(BlockPos.of(port.pos), true);
        h.assertItemEntityCountIs(ours("repair_kit"), new BlockPos(7, 1, 6), 3, 1);
        h.succeed();
    }

    /** One hopper loads robots of both kinds and repair kits, whichever of them comes first. */
    @GameTest(template = ROOM, batch = "robots_hopper", timeoutTicks = 400)
    public static void hopperLoadsBothKindsOfRobots(GameTestHelper h) {
        Roboport port = port(h, 0, 0);
        h.setBlock(0, 2, 0, Blocks.HOPPER);
        HopperBlockEntity hopper = h.getBlockEntity(new BlockPos(0, 2, 0));
        hopper.setItem(0, new ItemStack(Robots.LOGISTIC.get(), 3));
        hopper.setItem(1, new ItemStack(Robots.CONSTRUCTION.get(), 3));
        hopper.setItem(2, new ItemStack(ours("repair_kit")));
        hopper.setItem(3, new ItemStack(ours("repair_kit")));
        hopper.setItem(4, new ItemStack(Robots.LOGISTIC.get()));
        done(h, () -> {
            h.assertTrue(hopper.isEmpty(), "something stays in the hopper");
            h.assertTrue(port.item[0] == id(h, Robots.LOGISTIC.get()) && port.count[0] == 4, "logistic robots in the first slot");
            h.assertTrue(port.item[1] == id(h, Robots.CONSTRUCTION.get()) && port.count[1] == 3, "construction robots in the next one");
            h.assertTrue(port.count[Roboport.ROBOTS] == 1 && port.count[Roboport.ROBOTS + 1] == 1, "kits below, which do not stack");
        });
    }

    /** A roboport with orders and nobody to carry them out says so. */
    @GameTest(template = ROOM, batch = "robots_nobody", timeoutTicks = 200)
    public static void roboportAsksForBuilders(GameTestHelper h) {
        Roboport port = port(h, 2, 0);
        Factory f = factory(h);
        put(h, "inserter", 2, 2, 2, Direction.EAST);
        BlueprintItem.paste(h.getLevel(), player(h), Blueprint.copy(h.getLevel(), f, h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(2, 2, 2))), h.absolutePos(new BlockPos(7, 1, 7)));
        Component needs = Component.translatable("message.ferroworks.robots.no_builders");
        done(h, () -> {
            h.assertTrue(f.fleet.orders().size() == 1, "one order");
            h.assertTrue(Readout.lines(h.getLevel(), port).stream().anyMatch(l -> l.getContents().equals(needs.getContents())), "tells what is missing");
            give(h, port, Robots.CONSTRUCTION.get(), 1);
            h.assertTrue(Readout.lines(h.getLevel(), port).stream().noneMatch(l -> l.getContents().equals(needs.getContents())), "and no longer when there is one");
        });
    }

    // ---- Tools ----

    /** Pages go in and out, keep their names, and survive being saved and sent. */
    @GameTest(template = ROOM)
    public static void bookHoldsBlueprints(GameTestHelper h) {
        ServerPlayer p = player(h);
        put(h, "iron_chest", 7, 1, 6, Direction.NORTH);
        put(h, "transport_belt", 8, 1, 6, Direction.EAST);
        ItemStack book = new ItemStack(Robots.BOOK.get());
        List<Blueprint> prints = new java.util.ArrayList<>();
        for (int x = 7; x < 9; x++) {
            BlockPos at = h.absolutePos(new BlockPos(x, 1, 6));
            Blueprint b = Blueprint.copy(h.getLevel(), factory(h), at, at);
            prints.add(b);
            ItemStack s = new ItemStack(Content.BLUEPRINT.get());
            BlueprintItem.set(s, b);
            if (x == 8) s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Belt"));
            p.getInventory().setItem(9, s);
            h.assertTrue(book.overrideStackedOnOther(slot(p, 9), ClickAction.SECONDARY, p) && p.getInventory().getItem(9).isEmpty(), "goes into the book");
        }
        h.assertTrue(BookItem.of(book).pages().size() == 2 && BookItem.print(book).blocks().equals(prints.get(1).blocks()), "two pages, the last one is open");
        BookItem.leaf(book, -1, p);
        h.assertTrue(BookItem.print(book).blocks().equals(prints.get(0).blocks()), "the page before");
        BookItem.leaf(book, -1, p);
        h.assertTrue(BookItem.print(book).blocks().isEmpty(), "the blank page behind the last one");
        BookItem.leaf(book, -1, p);

        var ops = h.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        ItemStack saved = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, book).getOrThrow()).getOrThrow();
        h.assertTrue(ItemStack.isSameItemSameComponents(saved, book), "the same after saving");
        RegistryFriendlyByteBuf wire = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        ItemStack.STREAM_CODEC.encode(wire, book);
        h.assertTrue(ItemStack.isSameItemSameComponents(ItemStack.STREAM_CODEC.decode(wire), book), "the same after sending");

        ItemStack[] hand = {ItemStack.EMPTY};
        h.assertTrue(book.overrideOtherStackedOnMe(ItemStack.EMPTY, slot(p, 10), ClickAction.SECONDARY, p, SlotAccess.of(() -> hand[0], s -> hand[0] = s)), "takes the page out");
        h.assertTrue(hand[0].is(Content.BLUEPRINT.get()) && hand[0].getHoverName().getString().equals("Belt") && BlueprintItem.get(hand[0]).blocks().equals(prints.get(1).blocks()), "with its name");
        h.assertTrue(BookItem.of(book).pages().size() == 1, "one page is left");
        h.succeed();
    }

    private static net.minecraft.world.inventory.Slot slot(ServerPlayer p, int i) {
        return new net.minecraft.world.inventory.Slot(p.getInventory(), i, 0, 0);
    }

    /** Two clicks with the book copy, the third one pastes. */
    @GameTest(template = ROOM)
    public static void bookCopiesAndPastes(GameTestHelper h) {
        ServerPlayer p = player(h);
        put(h, "iron_chest", 5, 1, 7, Direction.NORTH);
        ItemStack book = new ItemStack(Robots.BOOK.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, book);
        p.getInventory().setItem(1, new ItemStack(ours("iron_chest")));
        h.setBlock(8, 0, 7, Blocks.STONE);
        BlockPos chest = h.absolutePos(new BlockPos(5, 1, 7)), floor = h.absolutePos(new BlockPos(8, 0, 7));
        for (int i = 0; i < 2; i++) click(h, p, chest);
        h.assertTrue(BookItem.of(book).pages().size() == 1, "a page");
        click(h, p, floor);
        h.assertTrue(node(h, new BlockPos(8, 1, 7)) != null, "pasted");
        h.assertTrue(p.getInventory().countItem(ours("iron_chest")) == 0, "and paid");
        h.succeed();
    }

    private static void click(GameTestHelper h, ServerPlayer p, BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
        p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }
}
