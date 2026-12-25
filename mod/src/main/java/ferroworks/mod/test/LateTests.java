package ferroworks.mod.test;

import ferroworks.core.Factory;
import ferroworks.core.Research;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Beacon;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Reason;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Beacons, the third assembler, the better upgrade cards and the last two science packs. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class LateTests {
    private LateTests() {}

    /** Gives a machine all the power that it wants. */
    private static void plug(GameTestHelper h, Node n) {
        IEnergyStorage wall = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(n.pos), Direction.NORTH);
        h.assertTrue(wall != null, "a cable fits on " + n.proto.name());
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
    }

    private static InteractionResult click(GameTestHelper h, Player p, Node n) {
        BlockPos pos = BlockPos.of(n.pos);
        return p.getMainHandItem().useOn(new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, p.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
    }

    /** With cards and power it speeds up what is near, and its lights are on. The windows of both tell so. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void beaconSpeedsUpMachines(GameTestHelper h) {
        Factory f = factory(h);
        Beacon b = (Beacon) put(h, "beacon", 2, 1, 2, Direction.NORTH);
        Machine near = (Machine) put(h, "assembler_3", 5, 1, 2, Direction.NORTH), far = (Machine) put(h, "assembler_3", 6, 1, 2, Direction.NORTH);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), f, b), other = new NodeMenu(2, p.getInventory(), f, near);
        plug(h, b);
        h.startSequence().thenIdle(2).thenExecute(() -> {
            h.assertTrue(menu.reason() == Reason.NO_CARDS, "asks for cards, not " + menu.reason());
            h.assertTrue(b.addCards(f, id(h, ours("speed_card_3")), 5) == 2, "room for two");
        }).thenWaitUntil(() -> {
            h.assertTrue(near.cardSpeed() == 2500 && near.cardPower() == 3100, "one and a half times two cards, not " + near.cardSpeed());
            h.assertTrue(h.getBlockState(new BlockPos(2, 1, 2)).getValue(MachineBlock.ACTIVE), "its lights are on");
        }).thenExecute(() -> {
            h.assertTrue(far.cardSpeed() == 1000, "too far away");
            h.assertTrue(menu.data.get(NodeMenu.BEACONS) == 1 && menu.data.get(NodeMenu.SPEED) == 2500 && menu.reason() == Reason.WORKING, "the window of the beacon");
            h.assertTrue(other.data.get(NodeMenu.BEACONS) == 1 && other.data.get(NodeMenu.SPEED) == 2500, "the window of the machine");
            h.getLevel().destroyBlock(BlockPos.of(b.pos), true);
        }).thenIdle(2).thenExecute(() -> {
            h.assertTrue(near.cardSpeed() == 1000, "without it as before");
            h.assertItemEntityPresent(ours("speed_card_3"), new BlockPos(2, 1, 2), 2);
        }).thenSucceed();
    }

    /** Cards for extra items stay out of a beacon, by hand and by shift-click. */
    @GameTest(template = ROOM)
    public static void beaconRefusesProductivity(GameTestHelper h) {
        Beacon b = (Beacon) put(h, "beacon", 2, 1, 2, Direction.NORTH);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ours("productivity_card_2"), 3));
        h.assertTrue(click(h, p, b).consumesAction() && b.cards.total() == 0 && p.getMainHandItem().getCount() == 3, "not by hand");
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), b);
        for (Slot s : menu.slots) if (s.hasItem()) menu.quickMoveStack(p, s.index);
        h.assertTrue(b.cards.total() == 0 && p.getInventory().countItem(ours("productivity_card_2")) == 3, "not in its window");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ours("efficiency_card_2"), 3));
        click(h, p, b);
        h.assertTrue(b.cards.total() == 2 && p.getMainHandItem().getCount() == 1, "others fit");
        h.succeed();
    }

    /** What the cards of each level do, as in the game that this one follows. */
    @GameTest(template = ROOM)
    public static void levelsOfCards(GameTestHelper h) {
        Machine a = (Machine) put(h, "assembler_3", 2, 1, 2, Direction.NORTH);
        String[] cards = {"speed_card", "speed_card_2", "speed_card_3", "efficiency_card", "efficiency_card_2", "efficiency_card_3", "productivity_card", "productivity_card_2", "productivity_card_3"};
        int[][] does = {{1200, 1500, 0}, {1300, 1600, 0}, {1500, 1700, 0}, {1000, 700, 0}, {1000, 600, 0}, {1000, 500, 0}, {950, 1400, 40}, {900, 1600, 60}, {850, 1800, 100}};
        h.assertTrue(Content.CARDS.size() == cards.length, "all of them");
        for (int i = 0; i < cards.length; i++) {
            int item = id(h, ours(cards[i]));
            a.addCards(factory(h), item, 1);
            h.assertTrue(Arrays.equals(does[i], new int[] {a.cardSpeed(), a.cardPower(), a.cardExtra()}), cards[i] + ": " + a.cardSpeed() + ", " + a.cardPower() + ", " + a.cardExtra());
            h.assertTrue(a.addCards(factory(h), item, 9) == 3 && a.takeCards(item, 9) == 4, "room for four");
        }
        h.succeed();
    }

    /** It makes a purple pack out of a rail and parts, and takes oil at its back. */
    @GameTest(template = ROOM, timeoutTicks = 500)
    public static void thirdAssemblerWorks(GameTestHelper h) {
        Factory f = factory(h);
        Crafter a = (Crafter) put(h, "assembler_3", 1, 1, 2, Direction.NORTH), c = (Crafter) put(h, "assembler_3", 4, 1, 2, Direction.NORTH);
        a.setRecipe(f.catalog.recipes.get("ferroworks:crafting/purple_science"), (i, n) -> {});
        a.addCards(f, id(h, ours("speed_card_3")), 4);
        give(h, a, ours("train_rail"), 30);
        give(h, a, ours("electric_furnace"), 1);
        give(h, a, ours("productivity_card"), 1);
        c.setRecipe(f.catalog.recipes.get("ferroworks:crafting/electric_engine_unit"), (i, n) -> {});
        FluidNode pipe = (FluidNode) put(h, "pipe", 4, 1, 3, Direction.NORTH);
        f.segments();
        pipe.boxes()[0].segment.fill(f.catalog.fluids.id("lubricant"), 20_000);
        give(h, c, ours("engine_unit"), 1);
        give(h, c, ours("circuit"), 2);
        plug(h, a);
        plug(h, c);
        h.succeedWhen(() -> {
            // 21 seconds at 1.25 times 3.
            h.assertTrue(a.outputCount(0) == 3, "no purple packs, status " + a.status);
            h.assertTrue(c.outputCount(0) == 1, "no electric engine, status " + c.status);
        });
    }

    /** A lab has a place for every pack, and technologies ask for all five. */
    @GameTest(template = ROOM)
    public static void labTakesFivePacks(GameTestHelper h) {
        Lab lab = (Lab) put(h, "lab", 2, 1, 2, Direction.NORTH);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        for (var pack : Content.PACKS) p.getInventory().add(new ItemStack(pack.get(), 7));
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), lab);
        h.assertTrue(menu.layout.size() == Content.PACKS.size() && Content.PACKS.size() == 6, "a slot for each of the six packs");
        int own = menu.layout.size();
        for (int i = 0; i < own; i++) for (Slot s : menu.slots) if (s.index >= own && s.hasItem()) menu.quickMoveStack(p, s.index);
        for (int i = 0; i < own; i++) h.assertTrue(lab.count(i) == 7, "all packs of kind " + i);
        Research r = factory(h).research;
        h.assertTrue(Arrays.equals(r.tech("ferroworks:lab_speed_6").packs(), new int[] {1, 1, 1, 1, 1, 0}), "all five");
        h.assertTrue(Arrays.equals(r.tech("ferroworks:beacons").packs(), new int[] {1, 1, 1, 1, 0, 0}), "without yellow");
        h.succeed();
    }
}
