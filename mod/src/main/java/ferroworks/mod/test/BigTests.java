package ferroworks.mod.test;

import ferroworks.core.Factory;
import ferroworks.core.Shape;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.fluid.Vat;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.link.FluidNames;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.node;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Big machines, which a blueprint puts together out of single blocks, and upgrade cards. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class BigTests {
    private static final String HALL = "large";

    private BigTests() {}

    static Body body(Node n) {
        return ((Big) n).body();
    }

    /** Builds everything that is missing around a control block, for free. */
    static Player build(GameTestHelper h, Node control) {
        ServerLevel level = h.getLevel();
        BlockPos pos = BlockPos.of(control.pos);
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        h.assertTrue(Blueprint.needsPlan(level, pos), "something is missing");
        BlueprintItem.paste(level, p, Blueprint.plan(level, pos), Blueprint.planTarget(level, pos));
        h.assertFalse(Blueprint.needsPlan(level, pos), "nothing is missing: " + Blueprint.needed(level, pos));
        factory(h).nets();
        h.assertTrue(body(control).fault() == Body.Fault.APART, "nobody has joined it yet, but " + body(control).fault());
        join(h, p, pos);
        h.assertTrue(body(control).complete(), "complete, not " + body(control).fault());
        return p;
    }

    /** A click with the wrench on this block. */
    static void join(GameTestHelper h, Player p, BlockPos pos) {
        ItemStack wrench = new ItemStack(ours("joining_wrench"));
        wrench.onItemUseFirst(new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, wrench, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        factory(h).nets();
    }

    static Port port(GameTestHelper h, Node control, boolean gives, int which) {
        int i = 0;
        for (Port p : body(control).ports()) if (p.gives() == gives && i++ == which) return p;
        throw new IllegalStateException("no such port");
    }

    /** What a pipe of another mod would see at this block of a wall. */
    static IFluidHandler pipe(GameTestHelper h, Node control, Port p) {
        IFluidHandler to = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, BlockPos.of(p.pos),
                Direction.fromDelta(body(control).outward(p.pos).dx, body(control).outward(p.pos).dy, body(control).outward(p.pos).dz));
        h.assertTrue(to != null, "a pipe can be connected");
        return to;
    }

    static int fill(IFluidHandler to, String fluid, int amount) {
        return to.fill(new FluidStack(FluidNames.own(fluid), amount), IFluidHandler.FluidAction.EXECUTE);
    }

    /** The blueprint builds it, any block of the wall takes power, and items go through the two blocks for them. */
    @GameTest(template = HALL, timeoutTicks = 400)
    public static void blastFurnaceSmelts(GameTestHelper h) {
        Crafter c = (Crafter) put(h, "blast_furnace", 6, 1, 2, Direction.NORTH);
        BlockPos pos = BlockPos.of(c.pos);
        Map<Item, Integer> needed = Blueprint.needed(h.getLevel(), pos);
        h.assertTrue(needed.get(ours("heating_coil")) == 48, "needs 48 coils, not " + needed.get(ours("heating_coil")));
        build(h, c);
        h.assertTrue(body(c).units() == 48, "is worth 48 furnaces, not " + body(c).units());
        Port in = port(h, c, false, 0), out = port(h, c, true, 0);
        int ore = id(h, Items.RAW_IRON), plate = id(h, ours("iron_plate"));
        h.assertTrue(in.accepts(ore) == 32, "takes ore for one second and two more, not " + in.accepts(ore));
        in.insert(ore, 32);
        IEnergyStorage wall = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, pos.above(8), Direction.UP);
        h.assertTrue(wall != null, "a cable can be connected to the roof");
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
        h.succeedWhen(() -> h.assertTrue(out.offers(i -> i == plate) == plate && c.outputCount(0) == 32, "no plates, status " + c.status + ", " + c.outputCount(0)));
    }

    /** Each liquid leaves at its own height, the lightest at the top. */
    @GameTest(template = HALL, timeoutTicks = 400)
    public static void distillationTowerSortsOil(GameTestHelper h) {
        Factory f = factory(h);
        Crafter c = (Crafter) put(h, "distillation_tower", 6, 1, 2, Direction.NORTH);
        build(h, c);
        h.assertTrue(body(c).units() == 6, "is worth 6 refineries, not " + body(c).units());
        c.setRecipe(f.catalog.recipes.get("ferroworks:oil_processing/advanced_oil_processing"), (i, n) -> {});
        f.segments();
        h.assertTrue(fill(pipe(h, c, port(h, c, false, 0)), "water", 4000) + fill(pipe(h, c, port(h, c, false, 0)), "crude_oil", 4000) == 4000, "one input takes one of the two fluids");
        h.assertTrue(fill(pipe(h, c, port(h, c, false, 1)), "water", 4000) + fill(pipe(h, c, port(h, c, false, 1)), "crude_oil", 4000) == 4000, "the other input takes the other one");
        IEnergyStorage wall = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(c.pos), Direction.NORTH);
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
        h.succeedWhen(() -> {
            String[] order = {"heavy_oil", "light_oil", "petroleum_gas"};
            for (int i = 0; i < 3; i++) {
                Port p = port(h, c, true, i);
                f.segments();
                h.assertTrue(p.box().segment.fluid == f.catalog.fluids.id(order[i]) && p.box().segment.amount > 0, "no " + order[i] + " from output " + i + ", status " + c.status);
            }
        });
    }

    /** One ring of blades is as good as twelve steam engines. */
    @GameTest(template = HALL, timeoutTicks = 200)
    public static void steamTurbineMakesPower(GameTestHelper h) {
        Turbine t = (Turbine) put(h, "steam_turbine", 6, 1, 3, Direction.NORTH);
        body(t).resize(factory(h), new Shape.Size(7, 7, 5));
        build(h, t);
        h.assertTrue(t.most() == 6 * 1_800_000 / 20, "makes at most " + t.most());
        // The pole reaches the wall, and a furnace wants some of the power.
        put(h, "medium_pole", 1, 1, 3, Direction.NORTH);
        Crafter furnace = (Crafter) put(h, "electric_furnace", 1, 1, 5, Direction.NORTH);
        give(h, furnace, Items.RAW_IRON, 5);
        IFluidHandler pipe = pipe(h, t, port(h, t, false, 0));
        h.assertTrue(fill(pipe, "water", 100) == 0, "takes nothing but steam");
        h.onEachTick(() -> fill(pipe, "steam", 100));
        h.succeedWhen(() -> h.assertTrue(t.output > 0 && furnace.status == Node.Status.WORKING, "no power, status " + t.status + ", " + furnace.status));
    }

    /** The size decides how much fits in, a hole loses nothing, and a bigger tank keeps what the small one had. */
    @GameTest(template = HALL, timeoutTicks = 200)
    public static void bigTankKeepsItsFluid(GameTestHelper h) {
        Factory f = factory(h);
        Vat v = (Vat) put(h, "big_tank", 6, 1, 2, Direction.NORTH);
        body(v).resize(f, new Shape.Size(3, 3, 3));
        build(h, v);
        h.assertTrue(v.capacity() == 25_000L * FluidNode.UNIT, "holds " + v.capacity());
        IFluidHandler pipe = pipe(h, v, port(h, v, false, 0));
        h.onEachTick(() -> {
            if (h.getTick() < 20) fill(pipe, "crude_oil", 1000);
        });
        h.runAfterDelay(25, () -> {
            h.assertTrue(v.fluid() == f.catalog.fluids.id("crude_oil") && v.amount() > 5000L * FluidNode.UNIT, "holds " + v.amount());
            long before = v.amount();
            BlockPos wall = BlockPos.of(body(v).at(0, 1, 1));
            h.getLevel().destroyBlock(wall, false);
            f.nets();
            h.assertTrue(!body(v).complete() && body(v).fault() == Body.Fault.MISSING && body(v).faultAt() == wall.asLong(), "says where the hole is");
            h.assertTrue(v.amount() == before, "the hole loses nothing");
            // One more block of width makes the old walls stand in the way of the new inside.
            body(v).resize(f, new Shape.Size(5, 3, 3));
            f.nets();
            h.assertFalse(Blueprint.obstacles(h.getLevel(), BlockPos.of(v.pos)).isEmpty(), "shows what is in the way");
        });
        h.runAfterDelay(30, h::succeed);
    }

    /** A block that is not a machine keeps it from being complete, until it is gone. */
    @GameTest(template = HALL, timeoutTicks = 200)
    public static void foreignBlocksAreInTheWay(GameTestHelper h) {
        Vat v = (Vat) put(h, "big_tank", 6, 1, 2, Direction.NORTH);
        body(v).resize(factory(h), new Shape.Size(3, 3, 3));
        build(h, v);
        h.setBlock(6, 2, 3, Blocks.DIRT);
        // Only a new look at the blocks finds it, for example when a wall is built again.
        h.getLevel().destroyBlock(BlockPos.of(body(v).at(0, 1, 1)), false);
        put(h, "steel_casing", 5, 2, 3, Direction.NORTH);
        h.runAfterDelay(3, () -> {
            h.assertTrue(body(v).fault() == Body.Fault.WRONG, "the dirt is in the way, not " + body(v).fault());
            h.setBlock(6, 2, 3, Blocks.AIR);
        });
        h.runAfterDelay(100, () -> {
            h.assertTrue(body(v).complete(), "complete again");
            h.succeed();
        });
    }

    /** A copy has the same size, recipe and cards. The cards are paid for. */
    @GameTest(template = HALL, timeoutTicks = 200)
    public static void blueprintCopiesBigMachines(GameTestHelper h) {
        Factory f = factory(h);
        ServerLevel level = h.getLevel();
        Crafter c = (Crafter) put(h, "distillation_tower", 3, 1, 2, Direction.NORTH);
        body(c).resize(f, new Shape.Size(5, 6, 5));
        build(h, c);
        c.setRecipe(f.catalog.recipes.get("ferroworks:oil_processing/basic_oil_processing"), (i, n) -> {});
        h.assertTrue(c.addCards(f, id(h, ours("speed_card")), 9) == 6, "three cards for each of two refineries");
        Blueprint copy = Blueprint.copy(level, f, BlockPos.of(body(c).at(0, 0, 0)), BlockPos.of(body(c).at(4, 5, 4)));
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        int slot = 0;
        for (var e : Map.of("steel_casing", 128, "machine_glass", 64, "distillation_tray", 18, "input_block", 2, "output_block", 3, "distillation_tower", 1, "speed_card", 4).entrySet()) {
            for (int left = e.getValue(); left > 0; left -= 64) p.getInventory().setItem(slot++, new ItemStack(ours(e.getKey()), Math.min(64, left)));
        }
        BlueprintItem.paste(level, p, copy.turned(), h.absolutePos(new BlockPos(11, 1, 5)));
        f.nets();
        Crafter d = null;
        for (Body b : f.bodies()) if (b.control != c && h.getBounds().contains(Vec3.atCenterOf(BlockPos.of(b.control.pos)))) d = (Crafter) b.control;
        h.assertTrue(d != null && body(d).complete() && body(d).size().equals(new Shape.Size(5, 6, 5)), "the copy is complete");
        h.assertTrue(d.recipe() == c.recipe(), "with the same recipe");
        h.assertTrue(d.cards.total() == 4 && p.getInventory().countItem(ours("speed_card")) == 0, "and as many cards as there were");
        h.succeed();
    }

    /** Cards go in with a click on the machine, by shift-click in its screen, and come out with the button. */
    @GameTest(template = ROOM)
    public static void upgradeCards(GameTestHelper h) {
        Factory f = factory(h);
        Machine a = (Machine) put(h, "assembler_2", 1, 2, 1, Direction.NORTH);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ours("speed_card"), 5));
        p.setShiftKeyDown(true);
        BlockPos pos = BlockPos.of(a.pos);
        UseOnContext click = new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, p.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        InteractionResult r = p.getMainHandItem().useOn(click);
        h.assertTrue(r.consumesAction() && a.cards.total() == 2 && p.getMainHandItem().getCount() == 3, "two of the five go in");
        h.assertTrue(a.cardSpeed() == 1400 && a.cardPower() == 2000, "faster by 40% for twice the power");
        NodeMenu menu = new NodeMenu(1, p.getInventory(), f, a);
        h.assertTrue(menu.data.get(NodeMenu.CARDS) == 2 && menu.data.get(NodeMenu.CARD_SLOTS) == 2 && menu.data.get(NodeMenu.SPEED) == 1400, "the screen knows");
        h.assertTrue(menu.clickMenuButton(p, NodeMenu.cardButton(0, false)) && a.cards.total() == 1, "the button takes one out");
        h.assertTrue(p.getInventory().countItem(ours("speed_card")) == 4, "the player gets it");
        p.getInventory().setItem(9, new ItemStack(ours("efficiency_card"), 3));
        int from = -1;
        for (Slot s : menu.slots) if (s.getItem().is(ours("efficiency_card"))) from = s.index;
        menu.quickMoveStack(p, from);
        h.assertTrue(a.cards.total() == 2 && p.getInventory().countItem(ours("efficiency_card")) == 2, "a shift-click puts one in");
        h.assertTrue(a.cardPower() == 1200, "both work together: " + a.cardPower());
        p.setShiftKeyDown(false);
        h.getLevel().destroyBlock(pos, true);
        h.assertItemEntityPresent(ours("speed_card"), new BlockPos(1, 2, 1), 2);
        h.assertItemEntityPresent(ours("efficiency_card"), new BlockPos(1, 2, 1), 2);
        h.succeed();
    }

    /** The screen of a big machine changes its size, and sneaking with an empty hand chooses the fluid of an input block. */
    @GameTest(template = HALL)
    public static void screenOfABigMachine(GameTestHelper h) {
        Factory f = factory(h);
        Crafter c = (Crafter) put(h, "distillation_tower", 6, 1, 2, Direction.NORTH);
        Player p = build(h, c);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), f, c);
        h.assertTrue(menu.size().equals(new Shape.Size(5, 10, 5)) && menu.data.get(NodeMenu.UNITS) == 6 && menu.fault() == Body.Fault.NONE, "shows the size");
        c.setRecipe(f.catalog.recipes.get("ferroworks:oil_processing/advanced_oil_processing"), (i, n) -> {});
        f.segments();
        Port in = port(h, c, false, 0);
        int was = in.box().only();
        p.setShiftKeyDown(true);
        FactoryLevel.get(h.getLevel()).use(p, BlockPos.of(in.pos));
        h.assertTrue(in.box().only() != was && in.box().only() > 0, "the block takes the other fluid now");
        p.setShiftKeyDown(false);
        h.assertTrue(menu.clickMenuButton(p, NodeMenu.sizeButton(1, false, false)), "the button works");
        f.nets();
        h.assertTrue(body(c).size().height() == 9 && !body(c).complete() && menu.fault() != Body.Fault.NONE, "lower, and no longer complete");
        h.assertFalse(menu.faultText().getString().isEmpty(), "says why");
        menu.clickMenuButton(p, NodeMenu.sizeButton(1, true, false));
        f.nets();
        h.assertTrue(body(c).fault() == Body.Fault.APART, "a new size has to be joined again, not " + body(c).fault());
        join(h, p, BlockPos.of(c.pos));
        h.assertTrue(body(c).complete(), "complete again");
        h.succeed();
    }

    /** Eight items in one swing. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void bulkInserterCarriesEight(GameTestHelper h) {
        Node from = put(h, "iron_chest", 1, 2, 1, Direction.NORTH);
        give(h, from, ours("iron_plate"), 64);
        put(h, "small_pole", 2, 2, 2, Direction.NORTH);
        put(h, "bulk_inserter", 2, 2, 1, Direction.EAST);
        Node to = put(h, "iron_chest", 3, 2, 1, Direction.NORTH);
        Node coupler = put(h, "power_coupler", 1, 2, 3, Direction.NORTH);
        IEnergyStorage e = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(coupler.pos), null);
        h.assertTrue(e != null, "the coupler takes power");
        int[] least = {99};
        int[] last = {0};
        h.onEachTick(() -> {
            e.receiveEnergy(10_000, false);
            int now = count(h, to, ours("iron_plate"));
            if (now > last[0]) least[0] = Math.min(least[0], now - last[0]);
            last[0] = now;
        });
        h.succeedWhen(() -> {
            h.assertTrue(last[0] == 64, "moved " + last[0]);
            h.assertTrue(least[0] == 8, "moved " + least[0] + " at once");
        });
    }

    /** Productivity cards help with parts, not with machines. */
    @GameTest(template = ROOM)
    public static void recipesOfPartsAreMarked(GameTestHelper h) {
        var recipes = factory(h).catalog.recipes;
        h.assertTrue(recipes.get("ferroworks:crafting/iron_gear").part() && recipes.get("ferroworks:oil_processing/basic_oil_processing").part(), "parts");
        h.assertFalse(recipes.get("ferroworks:crafting/assembler").part() || recipes.get("ferroworks:crafting/speed_card").part(), "machines");
        h.succeed();
    }
}
