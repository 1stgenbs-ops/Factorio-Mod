package ferroworks.mod.test;

import ferroworks.core.fluid.FluidNode;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Machines next to blocks of other mods. A test passes at once when its mod is missing. Run with {@code -PwithTechMods}. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class BridgeTests {
    private BridgeTests() {}

    private static boolean without(GameTestHelper h, String mod) {
        if (ModList.get().isLoaded(mod)) return false;
        h.succeed();
        return true;
    }

    /** Places a block of another mod. Those that have a front get it on the given side. */
    private static void theirs(GameTestHelper h, String id, int x, int y, int z, Direction front) {
        BlockState s = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow().defaultBlockState();
        Direction d = h.getTestRotation().rotate(front);
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
        else if (s.hasProperty(BlockStateProperties.FACING)) s = s.setValue(BlockStateProperties.FACING, d);
        BlockPos pos = h.absolutePos(new BlockPos(x, y, z));
        h.getLevel().setBlockAndUpdate(pos, s);
        // As when a player places it. Machines of Mekanism get the settings of their sides from the item.
        BlockEntity e = h.getLevel().getBlockEntity(pos);
        if (e != null) e.applyComponentsFromItemStack(new ItemStack(s.getBlock()));
    }

    private static int stored(GameTestHelper h, int x, int y, int z, Item item) {
        int most = 0;
        for (Direction d : Direction.values()) {
            IItemHandler i = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(x, y, z)), d);
            int n = 0;
            if (i != null) for (int k = 0; k < i.getSlots(); k++) if (i.getStackInSlot(k).is(item)) n += i.getStackInSlot(k).getCount();
            most = Math.max(most, n);
        }
        return most;
    }

    private static FluidStack fluid(GameTestHelper h, int x, int y, int z) {
        for (Direction d : Direction.values()) {
            IFluidHandler f = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(new BlockPos(x, y, z)), d);
            if (f != null && f.getTanks() > 0) return f.getFluidInTank(0);
        }
        return FluidStack.EMPTY;
    }

    /** Steam power with a pole at (3, 2, 2). */
    private static void power(GameTestHelper h) {
        h.setBlock(1, 1, 1, Blocks.WATER);
        put(h, "offshore_pump", 1, 2, 1, Direction.NORTH);
        give(h, put(h, "boiler", 2, 2, 1, Direction.NORTH), Items.COAL, 5);
        put(h, "steam_engine", 2, 3, 1, Direction.NORTH);
        put(h, "small_pole", 3, 2, 2, Direction.NORTH);
    }

    private static void giver(GameTestHelper h, int x, int y, int z) {
        put(h, "power_coupler", x, y, z, Direction.NORTH);
        FactoryLevel.get(h.getLevel()).use(h.makeMockPlayer(GameType.SURVIVAL), h.absolutePos(new BlockPos(x, y, z)));
    }

    /** A chest with iron ore, an inserter, one block of another mod, an inserter and a second chest, all in one row. */
    private static Node through(GameTestHelper h, String block) {
        Node from = put(h, "iron_chest", 1, 2, 3, Direction.NORTH);
        give(h, from, Items.RAW_IRON, 8);
        give(h, put(h, "burner_inserter", 2, 2, 3, Direction.EAST), Items.COAL, 4);
        theirs(h, block, 3, 2, 3, Direction.NORTH);
        give(h, put(h, "burner_inserter", 4, 2, 3, Direction.EAST), Items.COAL, 4);
        return put(h, "iron_chest", 5, 2, 3, Direction.NORTH);
    }

    // ---- Mekanism ----

    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void mekanismItems(GameTestHelper h) {
        if (without(h, "mekanism")) return;
        Node to = through(h, "mekanism:basic_bin");
        h.succeedWhen(() -> h.assertTrue(count(h, to, Items.RAW_IRON) == 8, "came through the bin: " + count(h, to, Items.RAW_IRON) + ", inside " + stored(h, 3, 2, 3, Items.RAW_IRON)));
    }

    /** An inserter feeds a transporter, which finds its way to an assembler. */
    @GameTest(template = ROOM, timeoutTicks = 800)
    public static void mekanismTransporter(GameTestHelper h) {
        if (without(h, "mekanism")) return;
        Node from = put(h, "iron_chest", 1, 2, 2, Direction.NORTH);
        give(h, from, ours("iron_plate"), 4);
        give(h, put(h, "burner_inserter", 2, 2, 2, Direction.EAST), Items.COAL, 4);
        for (int x = 3; x < 6; x++) theirs(h, "mekanism:basic_logistical_transporter", x, 2, 2, Direction.NORTH);
        Crafter a = (Crafter) put(h, "assembler", 6, 2, 2, Direction.NORTH);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        // Two of the four are already in the gear that waits for power.
        h.succeedWhen(() -> h.assertTrue(a.inputCount(0) == 2 && a.status == Node.Status.NO_POWER, "plates in the assembler: " + a.inputCount(0)));
    }

    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void mekanismFluids(GameTestHelper h) {
        if (without(h, "mekanism")) return;
        h.setBlock(1, 1, 1, Blocks.WATER);
        put(h, "offshore_pump", 1, 2, 1, Direction.NORTH);
        put(h, "pipe", 2, 2, 1, Direction.NORTH);
        for (int x = 3; x < 5; x++) theirs(h, "mekanism:basic_mechanical_pipe", x, 2, 1, Direction.NORTH);
        FluidNode ours = (FluidNode) put(h, "storage_tank", 5, 2, 1, Direction.NORTH);
        theirs(h, "mekanism:basic_fluid_tank", 2, 3, 1, Direction.NORTH);
        h.succeedWhen(() -> {
            h.assertTrue(ours.boxes()[0].segment.amount > 1000 * FluidNode.UNIT, "through their pipe: " + ours.boxes()[0].segment.amount / FluidNode.UNIT);
            h.assertTrue(fluid(h, 2, 3, 1).is(Fluids.WATER) && fluid(h, 2, 3, 1).getAmount() > 1000, "in their tank: " + fluid(h, 2, 3, 1));
        });
    }

    /** Our steam engine runs their smelter over their cable. */
    @GameTest(template = ROOM, timeoutTicks = 1200)
    public static void mekanismTakesPower(GameTestHelper h) {
        if (without(h, "mekanism")) return;
        power(h);
        giver(h, 4, 2, 2);
        theirs(h, "mekanism:basic_universal_cable", 5, 2, 2, Direction.NORTH);
        theirs(h, "mekanism:energized_smelter", 6, 2, 2, Direction.NORTH);
        IItemHandler in = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(6, 2, 2)), Direction.UP);
        h.assertTrue(in != null && ItemHandlerHelper.insertItem(in, new ItemStack(Items.RAW_IRON, 3), false).isEmpty(), "ore goes in at the top");
        h.succeedWhen(() -> h.assertTrue(stored(h, 6, 2, 2, Items.IRON_INGOT) == 3, "ingots: " + stored(h, 6, 2, 2, Items.IRON_INGOT)));
    }

    /** An energy cube of theirs runs our assembler. */
    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void mekanismGivesPower(GameTestHelper h) {
        if (without(h, "mekanism")) return;
        theirs(h, "mekanism:basic_energy_cube", 1, 2, 2, Direction.EAST);
        for (Direction d : Direction.values()) {
            IEnergyStorage e = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, h.absolutePos(new BlockPos(1, 2, 2)), d);
            if (e != null) e.receiveEnergy(200_000, false);
        }
        for (int x = 2; x < 4; x++) theirs(h, "mekanism:basic_universal_cable", x, 2, 2, Direction.NORTH);
        Crafter a = (Crafter) put(h, "assembler", 4, 2, 2, Direction.NORTH);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        give(h, a, ours("iron_plate"), 4);
        h.succeedWhen(() -> h.assertTrue(a.outputCount(0) == 2, "no gears, status " + a.status));
    }

    // ---- Applied Energistics 2 ----

    /** Our power runs an ME network, and an inserter puts ore into it. */
    @GameTest(template = ROOM, timeoutTicks = 1200)
    public static void appliedEnergistics(GameTestHelper h) {
        if (without(h, "ae2")) return;
        power(h);
        giver(h, 4, 2, 2);
        theirs(h, "ae2:energy_acceptor", 5, 2, 2, Direction.NORTH);
        theirs(h, "ae2:drive", 5, 3, 2, Direction.NORTH);
        theirs(h, "ae2:interface", 6, 3, 2, Direction.NORTH);
        IItemHandler drive = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(5, 3, 2)), Direction.UP);
        ItemStack cell = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:item_storage_cell_1k")));
        h.assertTrue(drive != null && ItemHandlerHelper.insertItem(drive, cell, false).isEmpty(), "the drive takes a cell");
        Node from = put(h, "iron_chest", 6, 3, 4, Direction.NORTH);
        give(h, from, Items.RAW_IRON, 8);
        give(h, put(h, "burner_inserter", 6, 3, 3, Direction.NORTH), Items.COAL, 4);
        h.succeedWhen(() -> {
            h.assertTrue(count(h, from, Items.RAW_IRON) == 0, "left in the chest: " + count(h, from, Items.RAW_IRON));
            h.assertTrue(!drive.getStackInSlot(0).getComponentsPatch().isEmpty(), "nothing in the cell: " + drive.getStackInSlot(0));
        });
    }

    // ---- Create ----

    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void createVault(GameTestHelper h) {
        if (without(h, "create")) return;
        Node to = through(h, "create:item_vault");
        h.succeedWhen(() -> h.assertTrue(count(h, to, Items.RAW_IRON) == 8, "came through the vault: " + count(h, to, Items.RAW_IRON)));
    }

    @GameTest(template = ROOM, timeoutTicks = 900)
    public static void createDepot(GameTestHelper h) {
        if (without(h, "create")) return;
        Node to = through(h, "create:depot");
        h.succeedWhen(() -> h.assertTrue(count(h, to, Items.RAW_IRON) == 8, "came over the depot: " + count(h, to, Items.RAW_IRON)));
    }

    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void createFluids(GameTestHelper h) {
        if (without(h, "create")) return;
        h.setBlock(1, 1, 1, Blocks.WATER);
        put(h, "offshore_pump", 1, 2, 1, Direction.NORTH);
        put(h, "pipe", 2, 2, 1, Direction.NORTH);
        theirs(h, "create:fluid_tank", 3, 2, 1, Direction.NORTH);
        FluidNode far = (FluidNode) put(h, "storage_tank", 4, 2, 1, Direction.NORTH);
        h.succeedWhen(() -> {
            h.assertTrue(fluid(h, 3, 2, 1).is(Fluids.WATER) && fluid(h, 3, 2, 1).getAmount() > 1000, "in their tank: " + fluid(h, 3, 2, 1));
            h.assertTrue(far.boxes()[0].segment.amount > 1000 * FluidNode.UNIT, "and out again: " + far.boxes()[0].segment.amount / FluidNode.UNIT);
        });
    }
}
