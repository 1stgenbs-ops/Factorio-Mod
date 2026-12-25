package ferroworks.mod.test;

import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.core.power.Coupler;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Machines next to blocks of Minecraft, which use the same connections as those of other mods. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class LinkTests {
    private LinkTests() {}

    private static Container container(GameTestHelper h, int x, int y, int z) {
        return h.getBlockEntity(new BlockPos(x, y, z));
    }

    private static IItemHandler items(GameTestHelper h, int x, int y, int z) {
        IItemHandler i = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(x, y, z)), Direction.UP);
        h.assertTrue(i != null, "no connection for items at " + x + " " + y + " " + z + " " + h.getBlockState(new BlockPos(x, y, z)) + " hall " + (factory(h).at(h.absolutePos(new BlockPos(3, 3, 1)).asLong()) instanceof ferroworks.core.node.Crafter c && c.body() != null ? c.body().fault() + " ports " + c.body().ports().size() : "none"));
        return i;
    }

    /** From one vanilla chest into another, through a furnace of Minecraft that inserters fill and empty. */
    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void insertersUseVanillaBlocks(GameTestHelper h) {
        h.setBlock(1, 2, 1, Blocks.CHEST);
        ItemStack named = new ItemStack(Items.RAW_IRON);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep me"));
        container(h, 1, 2, 1).setItem(0, named);
        container(h, 1, 2, 1).setItem(1, new ItemStack(Items.RAW_IRON));
        container(h, 1, 2, 1).setItem(2, new ItemStack(Items.COAL));
        give(h, put(h, "burner_inserter", 2, 2, 1, Direction.EAST), Items.COAL, 5);
        h.setBlock(3, 2, 1, Blocks.FURNACE);
        give(h, put(h, "burner_inserter", 4, 2, 1, Direction.EAST), Items.COAL, 5);
        h.setBlock(5, 2, 1, Blocks.BARREL);
        h.succeedWhen(() -> {
            h.assertTrue(container(h, 5, 2, 1).countItem(Items.IRON_INGOT) == 1, "no iron yet");
            h.assertTrue(container(h, 1, 2, 1).getItem(0).getCount() == 1, "items with a name stay where they are");
            h.assertTrue(container(h, 5, 2, 1).countItem(Items.COAL) == 0, "the fuel stays in the furnace");
        });
    }

    /** Hoppers bring plates and coal to a kiln, take the bronze out and put it into one of our chests. */
    @GameTest(template = ROOM, timeoutTicks = 900)
    public static void hoppersServeMachines(GameTestHelper h) {
        Crafter kiln = (Crafter) put(h, "alloy_kiln", 2, 3, 2, Direction.NORTH);
        kiln.setRecipe(factory(h).catalog.recipes.get("ferroworks:alloying/bronze_plate"), (i, n) -> {});
        h.setBlock(2, 4, 2, Blocks.HOPPER);
        container(h, 2, 4, 2).setItem(0, new ItemStack(Items.COAL, 8));
        container(h, 2, 4, 2).setItem(1, new ItemStack(ours("copper_plate"), 20));
        container(h, 2, 4, 2).setItem(2, new ItemStack(ours("tin_plate"), 5));
        h.setBlock(2, 2, 2, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, h.getTestRotation().rotate(Direction.EAST)));
        Node chest = put(h, "iron_chest", 3, 2, 2, Direction.NORTH);
        h.succeedWhen(() -> {
            h.assertTrue(count(h, chest, ours("bronze_plate")) >= 4, "no bronze yet, status " + kiln.status);
            h.assertTrue(container(h, 2, 4, 2).countItem(Items.COAL) >= 2, "only a little fuel goes in, as with an inserter");
        });
    }

    /** A hopper drops onto a belt, and another one at its end takes from it. */
    @GameTest(template = ROOM, timeoutTicks = 400)
    public static void hoppersServeBelts(GameTestHelper h) {
        for (int x = 1; x < 5; x++) put(h, "transport_belt", x, 3, 2, Direction.EAST);
        h.setBlock(1, 4, 2, Blocks.HOPPER);
        container(h, 1, 4, 2).setItem(0, new ItemStack(Items.REDSTONE, 6));
        h.setBlock(4, 2, 2, Blocks.HOPPER);
        h.succeedWhen(() -> h.assertTrue(container(h, 4, 2, 2).countItem(Items.REDSTONE) == 6, "still on the way"));
    }

    /** What pipes and storage systems of other mods may do with a chest and an assembler. */
    @GameTest(template = ROOM)
    public static void slotsKeepTheRules(GameTestHelper h) {
        ferroworks.core.node.Chest chest = (ferroworks.core.node.Chest) put(h, "iron_chest", 1, 2, 1, Direction.NORTH);
        chest.limit = 2;
        IItemHandler c = items(h, 1, 2, 1);
        ItemStack left = ItemHandlerHelper.insertItem(c, new ItemStack(Items.DIAMOND, 64), false);
        h.assertTrue(left.isEmpty(), "one stack fits");
        for (int i = 0; i < 2; i++) left = ItemHandlerHelper.insertItem(c, new ItemStack(Items.DIAMOND, 64), false);
        h.assertTrue(left.getCount() == 64 && count(h, chest, Items.DIAMOND) == 128, "the slot limit counts for pipes too");
        ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(3);
        h.assertTrue(!c.insertItem(0, worn, true).isEmpty(), "worn tools would lose their damage");
        h.assertTrue(c.extractItem(0, 10, true).getCount() == 10 && count(h, chest, Items.DIAMOND) == 128, "simulated");
        h.assertTrue(c.extractItem(0, 10, false).getCount() == 10 && count(h, chest, Items.DIAMOND) == 118, "taken out");

        Crafter a = (Crafter) put(h, "assembler", 3, 2, 1, Direction.NORTH);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        IItemHandler m = items(h, 3, 2, 1);
        ItemStack plates = new ItemStack(ours("iron_plate"), 64);
        int asked = 64 - ItemHandlerHelper.insertItem(m, plates, true).getCount(), given = 64 - ItemHandlerHelper.insertItem(m, plates, false).getCount();
        h.assertTrue(asked == given && given == a.inputCount(0) && given > 1 && given < 20, "enough for a few crafts, not " + given);
        h.assertTrue(ItemHandlerHelper.insertItem(m, new ItemStack(ours("circuit")), true).getCount() == 1, "nothing else goes in");
        h.assertTrue(m.extractItem(0, 1, true).isEmpty(), "ingredients stay inside");
        a.setOutput(0, 3);
        h.assertTrue(m.extractItem(4, 64, false).getCount() == 3 && a.outputCount(0) == 0, "products come out");
        h.assertTrue(id(h, ours("iron_gear")) > 0, "known");

        BlockPos pos = h.absolutePos(new BlockPos(3, 2, 1));
        h.getLevel().removeBlock(pos, false);
        h.assertTrue(m.getSlots() == 0 && m.insertItem(0, plates, false).getCount() == 64, "a machine that is gone takes nothing");
        h.succeed();
    }

    // ---- Fluids ----

    private static FluidTank tank(GameTestHelper h, int x, int y, int z, FluidTank t) {
        BlockPos pos = new BlockPos(x, y, z);
        Strangers.TANKS.put(h.absolutePos(pos), t);
        h.setBlock(pos, Blocks.SPONGE);
        return t;
    }

    private static Fluid fluid(String name) {
        return BuiltInRegistries.FLUID.get(Ferroworks.id(name));
    }

    /** A pump fills a pipe with a tank of another mod at its end, and the pipe reaches for it. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void pipesShareWithTanks(GameTestHelper h) {
        h.setBlock(1, 1, 1, Blocks.WATER);
        put(h, "offshore_pump", 1, 2, 1, Direction.NORTH);
        put(h, "pipe", 2, 2, 1, Direction.NORTH);
        FluidTank t = tank(h, 3, 2, 1, new FluidTank(4000));
        FluidNode far = (FluidNode) put(h, "pipe", 4, 2, 1, Direction.NORTH);
        h.succeedWhen(() -> {
            h.assertTrue(t.getFluidAmount() == 4000 && t.getFluid().is(Fluids.WATER), "the tank fills up: " + t.getFluidAmount());
            h.assertTrue(far.boxes()[0].segment.amount >= 95 * FluidNode.UNIT, "and passes water on");
            h.assertBlockProperty(new BlockPos(2, 2, 1), MachineBlock.side(h.getTestRotation().rotate(Direction.EAST)), true);
        });
    }

    /** Between a tank of ours and one of another mod both end up equally full, and nothing is lost. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void tanksLevelOut(GameTestHelper h) {
        FluidTank t = tank(h, 2, 2, 1, new FluidTank(10_000));
        t.fill(new FluidStack(fluid("light_oil"), 7000), IFluidHandler.FluidAction.EXECUTE);
        FluidNode ours = (FluidNode) put(h, "storage_tank", 1, 2, 1, Direction.NORTH);
        h.runAfterDelay(40, () -> {
            long units = ours.boxes()[0].segment.amount / FluidNode.UNIT;
            h.assertTrue(units + t.getFluidAmount() == 7000, "nothing is lost: " + units + " and " + t.getFluidAmount());
            h.assertTrue(Math.abs(units - 5000) <= 2, "both are a fifth full, ours has " + units);
            h.succeed();
        });
    }

    /** Machines take all they can from a tank and give all they have to one that lets nothing out again. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void machinesUseTanks(GameTestHelper h) {
        Crafter plant = (Crafter) put(h, "chemical_plant", 2, 3, 2, Direction.NORTH);
        plant.setRecipe(factory(h).catalog.recipes.get("ferroworks:chemistry/plastic"), (i, n) -> {});
        FluidTank below = tank(h, 2, 2, 2, new FluidTank(10_000));
        below.fill(new FluidStack(fluid("petroleum_gas"), 1000), IFluidHandler.FluidAction.EXECUTE);
        FluidTank south = tank(h, 2, 3, 3, new FluidTank(10_000));
        south.fill(new FluidStack(fluid("petroleum_gas"), 1000), IFluidHandler.FluidAction.EXECUTE);

        FluidNode full = (FluidNode) put(h, "storage_tank", 6, 2, 2, Direction.NORTH);
        factory(h).segments();
        full.boxes()[0].segment.fill(factory(h).catalog.fluids.id("crude_oil"), 500 * FluidNode.UNIT);
        FluidTank sink = tank(h, 7, 2, 2, new FluidTank(10_000) {
            @Override
            public FluidStack drain(int max, FluidAction action) {
                return FluidStack.EMPTY;
            }

            @Override
            public FluidStack drain(FluidStack wanted, FluidAction action) {
                return FluidStack.EMPTY;
            }
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(below.getFluidAmount() + south.getFluidAmount() == 1700, "the plant takes 300, left " + below.getFluidAmount() + " and " + south.getFluidAmount());
            h.assertTrue(sink.getFluidAmount() == 500 && full.boxes()[0].segment.amount == 0, "all oil goes over, not only " + sink.getFluidAmount());
            h.succeed();
        });
    }

    /** What pipes of other mods may do with ours. */
    @GameTest(template = ROOM)
    public static void sidesKeepTheRules(GameTestHelper h) {
        put(h, "boiler", 2, 2, 2, Direction.NORTH);
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(2, 2, 2));
        Direction back = h.getTestRotation().rotate(Direction.SOUTH);
        IFluidHandler water = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, back), steam = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, pos, back.getOpposite()) == null, "nothing connects to the fire");
        h.assertTrue(water.fill(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.EXECUTE) == 0, "no lava");
        h.assertTrue(water.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.SIMULATE) == 200, "asking");
        h.assertTrue(water.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE) == 200, "filling");
        h.assertTrue(water.getFluidInTank(0).getAmount() == 200 && water.drain(100, IFluidHandler.FluidAction.EXECUTE).isEmpty(), "water stays in");
        h.assertTrue(steam.fill(new FluidStack(fluid("steam"), 100), IFluidHandler.FluidAction.EXECUTE) == 0, "steam only comes out");
        h.succeed();
    }

    /** Hoppers, pipes and inserters use a hall through its input and output block and nowhere else. */
    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void hallTradesThroughItsPorts(GameTestHelper h) {
        Crafter hall = (Crafter) put(h, "assembly_hall", 3, 3, 1, Direction.NORTH);
        Node in = put(h, "input_block", 4, 3, 1, Direction.NORTH), out = put(h, "output_block", 2, 3, 1, Direction.NORTH);
        BlockPos pos = h.absolutePos(new BlockPos(3, 3, 1));
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.getInventory().setItem(0, new ItemStack(ours("steel_casing"), 32));
        p.getInventory().setItem(1, new ItemStack(ours("machine_glass"), 16));
        BlueprintItem.paste(h.getLevel(), p, Blueprint.plan(h.getLevel(), pos), Blueprint.planTarget(h.getLevel(), pos));
        
        h.assertFalse(Blueprint.needsPlan(h.getLevel(), pos), "nothing is missing");
        factory(h).nets();
        hall.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        // A hopper feeds the input block from the side, and one below the output block empties it.
        h.setBlock(5, 3, 1, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, h.getTestRotation().rotate(Direction.WEST)));
        container(h, 5, 3, 1).setItem(0, new ItemStack(ours("iron_plate"), 20));
        h.setBlock(2, 2, 1, Blocks.HOPPER);
        IEnergyStorage e = energy(h, 3, 3, 1);
        h.onEachTick(() -> e.receiveEnergy(100_000, false));
        IItemHandler into = items(h, 4, 3, 1), from = items(h, 2, 3, 1);
        IItemHandler wall = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(3, 4, 1)), Direction.UP);
        h.runAfterDelay(2, () -> {
            ItemStack plates = new ItemStack(ours("iron_plate"), 1);
            h.assertTrue(ItemHandlerHelper.insertItemStacked(from, plates, true).getCount() == 1, "nothing goes in at the output block");
            h.assertTrue(wall == null || wall.getSlots() == 0, "the walls are shut");
            FactoryLevel.get(h.getLevel()).setFilter(p, h.absolutePos(new BlockPos(2, 3, 1)), new ItemStack(Items.DIRT));
        });
        h.runAfterDelay(200, () -> {
            h.assertTrue(((Port) in).control() == hall && ((Port) out).control() == hall, "both belong to the hall");
            h.assertTrue(container(h, 2, 2, 1).isEmpty(), "a filter for something else keeps the gears inside");
            h.assertTrue(container(h, 5, 3, 1).isEmpty(), "all plates went in");
            for (int i = 0; i < into.getSlots(); i++) h.assertTrue(into.extractItem(i, 1, true).isEmpty(), "nothing comes out at the input block");
            FactoryLevel.get(h.getLevel()).setFilter(p, h.absolutePos(new BlockPos(2, 3, 1)), new ItemStack(Items.DIRT));
        });
        h.runAfterDelay(290, () -> {
            h.assertTrue(container(h, 2, 2, 1).countItem(ours("iron_gear")) == 10, "holds " + container(h, 2, 2, 1).countItem(ours("iron_gear")) + " gears");
            h.succeed();
        });
    }

    /** The "+" on a JEI page: sets the recipe and moves the ingredients from the player into the machine. */
    @GameTest(template = ROOM)
    public static void recipeButtonFillsTheMachine(GameTestHelper h) {
        Crafter a = (Crafter) put(h, "assembler", 1, 2, 1, Direction.NORTH);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.getInventory().setItem(3, new ItemStack(ours("iron_plate"), 40));
        p.getInventory().setItem(20, new ItemStack(ours("iron_plate"), 40));
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), a);
        int gear = -1;
        for (int i = 0; i < menu.recipes.size(); i++) if (menu.recipes.get(i).id().getPath().equals("crafting/iron_gear")) gear = i;
        h.assertTrue(menu.clickMenuButton(p, menu.fillButton(gear, false)), "the button works");
        h.assertTrue(a.recipe() != null && a.recipe().name().equals("ferroworks:crafting/iron_gear"), "the recipe is set");
        h.assertTrue(a.inputCount(0) == 2 && p.getInventory().countItem(ours("iron_plate")) == 78, "takes plates for one gear, not " + a.inputCount(0));
        menu.clickMenuButton(p, menu.fillButton(gear, true));
        int in = a.inputCount(0);
        h.assertTrue(in > 2 && in + p.getInventory().countItem(ours("iron_plate")) == 80, "takes more and loses nothing: " + in);
        h.assertFalse(menu.clickMenuButton(p, 3 * menu.recipes.size()), "no such button");
        h.succeed();
    }

    // ---- Power ----

    private static IEnergyStorage energy(GameTestHelper h, int x, int y, int z) {
        IEnergyStorage e = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, h.absolutePos(new BlockPos(x, y, z)), Direction.UP);
        h.assertTrue(e != null, "no connection for power");
        return e;
    }

    /** A cable of another mod runs an assembler that has no pole. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void cablesRunMachines(GameTestHelper h) {
        Crafter a = (Crafter) put(h, "assembler", 2, 2, 2, Direction.NORTH);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        give(h, a, ours("iron_plate"), 4);
        IEnergyStorage e = energy(h, 2, 2, 2);
        h.assertTrue(e.canReceive() && !e.canExtract(), "it only takes power");
        h.onEachTick(() -> e.receiveEnergy(1000, false));
        h.succeedWhen(() -> h.assertTrue(a.outputCount(0) == 2, "no gears, status " + a.status));
    }

    /** A coupler that gives power away fills a battery of another mod, and turned round it takes from cables. */
    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void couplerGivesAndTakes(GameTestHelper h) {
        h.setBlock(1, 1, 1, Blocks.WATER);
        put(h, "offshore_pump", 1, 2, 1, Direction.NORTH);
        give(h, put(h, "boiler", 2, 2, 1, Direction.NORTH), Items.COAL, 5);
        put(h, "steam_engine", 2, 3, 1, Direction.NORTH);
        put(h, "small_pole", 3, 2, 2, Direction.NORTH);
        Coupler c = (Coupler) put(h, "power_coupler", 4, 2, 2, Direction.NORTH);
        BlockPos pos = new BlockPos(4, 2, 2), at = h.absolutePos(new BlockPos(5, 2, 2));
        EnergyStorage battery = new EnergyStorage(100_000);
        Strangers.BATTERIES.put(at, battery);
        h.setBlock(5, 2, 2, Blocks.LODESTONE);
        IEnergyStorage link = energy(h, 4, 2, 2);
        h.assertTrue(link.canReceive() && link.receiveEnergy(100, true) == 100, "takes power at first");
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        FactoryLevel.get(h.getLevel()).use(p, h.absolutePos(pos));
        h.assertBlockProperty(pos, MachineBlock.EXIT, true);
        h.assertTrue(c.gives() && !link.canReceive() && link.canExtract(), "turned round");
        h.succeedWhen(() -> h.assertTrue(battery.getEnergyStored() > 5000, "the battery holds " + battery.getEnergyStored()));
    }
}
