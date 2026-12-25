package ferroworks.mod.test;

import ferroworks.core.Factory;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.worldgen.WorldRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

import static ferroworks.mod.test.BigTests.body;
import static ferroworks.mod.test.BigTests.build;
import static ferroworks.mod.test.BigTests.fill;
import static ferroworks.mod.test.BigTests.pipe;
import static ferroworks.mod.test.BigTests.port;
import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** From uranium in the ground to steam, and back to water. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class NuclearTests {
    private static final String HALL = "large", FIELD = "huge";

    private NuclearTests() {}

    private static Reactor reactor(GameTestHelper h) {
        Reactor r = (Reactor) put(h, "nuclear_reactor", 7, 1, 4, Direction.NORTH);
        Map<Item, Integer> needed = Blueprint.needed(h.getLevel(), BlockPos.of(r.pos));
        h.assertTrue(needed.get(ours("fuel_channel")) == 16 && needed.get(ours("control_rod")) == 4, "needs 16 channels and 4 rods: " + needed);
        build(h, r);
        h.assertTrue(body(r).units() == 48, "is worth 48, not " + body(r).units());
        return r;
    }

    /** The blueprint gives it two inputs and two outputs, which are enough for cells, water and steam. */
    @GameTest(template = HALL, timeoutTicks = 2500)
    public static void reactorMakesSteam(GameTestHelper h) {
        Factory f = factory(h);
        Reactor r = reactor(h);
        Port in = port(h, r, false, 0), water = port(h, r, false, 1);
        h.assertTrue(in.accepts(id(h, ours("fuel_cell"))) > 0, "takes fuel cells");
        h.assertTrue(in.accepts(id(h, ours("used_fuel_cell"))) == 0, "takes no used ones");
        in.insert(id(h, ours("fuel_cell")), 2);
        IFluidHandler pipe = pipe(h, r, water);
        h.onEachTick(() -> fill(pipe, "water", 500));
        h.succeedWhen(() -> {
            f.segments();
            int hot = f.catalog.fluids.id("hot_steam");
            boolean steam = false;
            for (Port p : body(r).ports()) if (p.gives() && p.box().segment.fluid == hot) steam |= p.box().segment.amount > 0;
            h.assertTrue(steam && r.degrees() >= Heat.BOILING && r.status == Node.Status.WORKING, "no steam at " + r.degrees() + " degrees, status " + r.status);
        });
    }

    /** Heat goes through a heat pipe into a heat exchanger, and never into pipes of other mods. */
    @GameTest(template = HALL, timeoutTicks = 3000)
    public static void heatExchangerMakesSteam(GameTestHelper h) {
        Reactor r = reactor(h);
        Port out = port(h, r, true, 0);
        BlockPos wall = BlockPos.of(out.pos).subtract(h.absolutePos(BlockPos.ZERO));
        Direction away = Direction.fromDelta(body(r).outward(out.pos).dx, 0, body(r).outward(out.pos).dz);
        BlockPos first = wall.relative(away), second = first.relative(away);
        put(h, "heat_pipe", first.getX(), first.getY(), first.getZ(), Direction.NORTH);
        Exchanger x = (Exchanger) put(h, "heat_exchanger", second.getX(), second.getY(), second.getZ(), away.getOpposite());
        port(h, r, false, 0).insert(id(h, ours("fuel_cell")), 2);
        BlockPos at = BlockPos.of(x.pos);
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, BlockPos.of(h.absolutePos(first).asLong()), Direction.UP) == null, "heat is no fluid");
        IFluidHandler water = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at, away), steam = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
        h.assertTrue(water != null && steam != null, "has sides for water and steam");
        h.onEachTick(() -> fill(water, "water", 100));
        h.succeedWhen(() -> {
            h.assertTrue(steam.getFluidInTank(0).getAmount() > 100, "no steam, status " + x.status + " at " + x.degrees() + " degrees, " + r.degrees() + " in the reactor");
            h.assertTrue(steam.getFluidInTank(0).getFluid() == Content.PIPE_FLUIDS.get("hot_steam").get(), "superheated");
            h.assertBlockProperty(first, MachineBlock.ACTIVE, true);
        });
    }

    /** Ten parts of used steam become one of water. */
    @GameTest(template = FIELD, timeoutTicks = 200)
    public static void coolingTowerGivesWaterBack(GameTestHelper h) {
        Cooler c = (Cooler) put(h, "cooling_tower", 10, 1, 4, Direction.NORTH);
        build(h, c);
        IFluidHandler in = pipe(h, c, port(h, c, false, 0)), out = pipe(h, c, port(h, c, true, 0));
        h.assertTrue(fill(in, "steam", 100) == 0, "takes only used steam");
        int[] sum = {0, 0};
        h.onEachTick(() -> {
            if (sum[0] < 5000) sum[0] += fill(in, "used_steam", Math.min(500, 5000 - sum[0]));
            sum[1] += out.drain(1000, IFluidHandler.FluidAction.EXECUTE).getAmount();
        });
        h.succeedWhen(() -> h.assertTrue(sum[0] == 5000 && sum[1] == 500, sum[0] + " steam in and " + sum[1] + " water out, status " + c.status));
    }

    /** An electric drill on uranium waits for acid. */
    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void uraniumNeedsAcid(GameTestHelper h) {
        for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) h.setBlock(x, 1, z, BuiltInRegistries.BLOCK.get(Ferroworks.id("uranium_deposit")));
        Drill d = (Drill) put(h, "electric_drill", 2, 2, 2, Direction.EAST);
        Node chest = put(h, "iron_chest", 3, 2, 2, Direction.NORTH);
        put(h, "small_pole", 2, 2, 4, Direction.NORTH);
        Node coupler = put(h, "power_coupler", 4, 2, 4, Direction.NORTH);
        IEnergyStorage power = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(coupler.pos), null);
        h.onEachTick(() -> power.receiveEnergy(10_000, false));
        h.runAfterDelay(100, () -> {
            h.assertTrue(d.status == Node.Status.NO_INPUT && d.needsAcid(), "waits for acid, not " + d.status);
            IFluidHandler acid = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, BlockPos.of(d.pos), Direction.WEST);
            h.assertTrue(acid != null && fill(acid, "water", 10) == 0 && fill(acid, "sulfuric_acid", 10) == 10, "takes acid at the back");
        });
        h.succeedWhen(() -> h.assertTrue(FactoryTests.count(h, chest, Content.RAW_URANIUM.get()) > 0, "no uranium, status " + d.status));
    }

    /** Ten pieces of raw uranium make one piece of either kind. */
    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void centrifugeSortsUranium(GameTestHelper h) {
        Factory f = factory(h);
        Crafter c = (Crafter) put(h, "centrifuge", 1, 2, 1, Direction.NORTH);
        put(h, "small_pole", 2, 2, 2, Direction.NORTH);
        Node coupler = put(h, "power_coupler", 3, 2, 3, Direction.NORTH);
        IEnergyStorage power = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(coupler.pos), null);
        c.setRecipe(f.catalog.recipes.get("ferroworks:centrifuging/uranium_processing"), (i, n) -> {});
        give(h, c, Content.RAW_URANIUM.get(), 20);
        h.onEachTick(() -> power.receiveEnergy(100_000, false));
        h.succeedWhen(() -> h.assertTrue(c.outputCount(0) + c.outputCount(1) == 2, c.outputCount(0) + " and " + c.outputCount(1) + ", status " + c.status));
    }

    /** The buttons for the rods, and the shutdown that every reactor has as long as the world does not allow anything else. */
    @GameTest(template = HALL, timeoutTicks = 4000)
    public static void hotReactorShutsDown(GameTestHelper h) {
        Reactor r = reactor(h);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), r);
        h.assertTrue(menu.data.get(NodeMenu.MODE) < 0, "starts by itself");
        h.assertTrue(menu.clickMenuButton(p, NodeMenu.ROD_BUTTON + 100) && r.mode() == Reactor.UP, "all the way up");
        port(h, r, false, 0).insert(id(h, ours("fuel_cell")), 4);
        boolean[] was = {false};
        h.onEachTick(() -> {
            if (!r.tripped() || was[0]) return;
            was[0] = true;
            h.assertTrue(r.degrees() >= Heat.MOST && menu.data.get(NodeMenu.TRIPPED) == 1, "at " + r.degrees());
            h.assertFalse(menu.clickMenuButton(p, NodeMenu.RESTART_BUTTON) && !r.tripped(), "does not start while it is hot");
        });
        h.succeedWhen(() -> h.assertTrue(was[0] && r.rods() == 0 && r.status == Node.Status.OVERHEATED, r.degrees() + " degrees"));
    }

    /** With the setting of the world, it melts. Alone, because it takes the rooms around it with it. */
    @GameTest(template = FIELD, timeoutTicks = 4000, batch = "zz_meltdown")
    public static void reactorMeltsDown(GameTestHelper h) {
        h.getLevel().getGameRules().getRule(WorldRules.MELTDOWN).set(true, h.getLevel().getServer());
        Reactor r = (Reactor) put(h, "nuclear_reactor", 10, 5, 7, Direction.NORTH);
        build(h, r);
        r.setMode(Reactor.UP);
        port(h, r, false, 0).insert(id(h, ours("fuel_cell")), 4);
        h.succeedWhen(() -> {
            h.assertBlockNotPresent(Content.MACHINES.get("nuclear_reactor").get(), new BlockPos(10, 5, 7));
            h.assertTrue(factory(h).at(r.pos) == null, "the reactor is gone");
            h.getLevel().getGameRules().getRule(WorldRules.MELTDOWN).set(false, h.getLevel().getServer());
            h.assertTrue(h.getBlockState(new BlockPos(9, 6, 9)).isAir(), "so is the fuel in the core");
            for (ItemEntity e : h.getEntities(EntityType.ITEM, new BlockPos(10, 8, 10), 30)) {
                h.assertFalse(e.getItem().is(Content.FUEL_CELL.get()), "nobody finds fuel cells");
                e.discard();
            }
            BlockPos.betweenClosedStream(h.getBounds()).filter(b -> h.getLevel().getBlockState(b).is(Blocks.FIRE)).forEach(b -> h.getLevel().removeBlock(b, false));
        });
    }
}
