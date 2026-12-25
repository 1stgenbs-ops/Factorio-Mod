package ferroworks.bridges.test;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import ferroworks.bridges.ae2.Orders;
import ferroworks.core.Catalog;
import ferroworks.core.Recipe;
import ferroworks.core.Research;
import ferroworks.core.Stack;
import ferroworks.core.node.Crafter;
import ferroworks.mod.Content;
import ferroworks.mod.link.FluidNames;
import ferroworks.mod.research.ResearchData;
import ferroworks.mod.test.FactoryTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Whole ME networks that order from our machines. Apart from {@link BridgeTests}, which has to load without them. */
final class NetworkRuns {
    private NetworkRuns() {}

    /** A small network with a pattern provider at (3, 1, 2), so that a machine at (4, 1, 2) touches it. */
    private static final class Net {
        final GameTestHelper h;
        final PatternProviderBlockEntity provider;
        private int patterns;

        Net(GameTestHelper h) {
            this.h = h;
            Research r = ResearchData.get(h.getLevel().getServer()).research;
            List.copyOf(r.techs()).forEach(t -> r.finish(t.name()));
            BridgeTests.theirs(h, "ae2:creative_energy_cell", 1, 1, 2);
            BridgeTests.theirs(h, "ae2:drive", 2, 1, 2);
            BridgeTests.theirs(h, "ae2:1k_crafting_storage", 2, 2, 2);
            BridgeTests.theirs(h, "ae2:pattern_provider", 3, 1, 2);
            provider = h.getBlockEntity(new BlockPos(3, 1, 2));
            IItemHandler drive = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(2, 1, 2)), Direction.UP);
            for (String cell : List.of("ae2:item_storage_cell_1k", "ae2:fluid_storage_cell_1k")) {
                ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(cell)));
                h.assertTrue(ItemHandlerHelper.insertItem(drive, s, false).isEmpty(), "the drive takes " + cell);
            }
        }

        IGrid grid() {
            return provider.getLogic().getGrid();
        }

        /** Writes a pattern for this recipe, as the button in JEI does. */
        void teach(String recipe) {
            Recipe r = recipe(recipe);
            List<GenericStack> in = stacks(r.in(), false), out = stacks(r.out(), false);
            in.addAll(stacks(r.fluidIn(), true));
            out.addAll(stacks(r.fluidOut(), true));
            provider.getLogic().getPatternInv().setItemDirect(patterns++, PatternDetailsHelper.encodeProcessingPattern(in, out));
        }

        Recipe recipe(String name) {
            return factory(h).catalog.recipes.get("ferroworks:" + name);
        }

        private List<GenericStack> stacks(Stack[] stacks, boolean fluid) {
            Catalog c = factory(h).catalog;
            List<GenericStack> all = new ArrayList<>();
            for (Stack s : stacks) {
                all.add(new GenericStack(fluid ? AEFluidKey.of(FluidNames.own(c.fluids.name(s.item()))) : AEItemKey.of(Content.item(c, s.item())), s.count()));
            }
            return all;
        }

        void store(AEKey what, long n) {
            long in = grid().getStorageService().getInventory().insert(what, n, Actionable.MODULATE, IActionSource.empty());
            h.assertTrue(in == n, "the network stores " + in + " of " + n + " " + what);
        }

        long stored(AEKey what) {
            return grid().getStorageService().getInventory().getAvailableStacks().get(what);
        }

        /** Waits for the network to start, fills it and orders something. */
        void order(AEKey what, long n, Runnable fill) {
            h.runAfterDelay(40, () -> {
                fill.run();
                h.assertTrue(provider.getMainNode().isActive(), "the provider is on");
                h.runAfterDelay(5, () -> {
                    var crafting = grid().getCraftingService();
                    Future<ICraftingPlan> plan = crafting.beginCraftingCalculation(h.getLevel(), () -> IActionSource.ofMachine(provider), what, n, CalculationStrategy.REPORT_MISSING_ITEMS);
                    h.runAfterDelay(20, () -> {
                        try {
                            h.assertTrue(plan.isDone(), "still planning");
                            h.assertTrue(!plan.get().simulation(), "missing: " + plan.get().missingItems().keySet());
                            var result = crafting.submitJob(plan.get(), null, null, false, IActionSource.ofMachine(provider));
                            h.assertTrue(result.successful(), "order refused: " + result.errorCode());
                        } catch (InterruptedException | ExecutionException e) {
                            throw new IllegalStateException(e);
                        }
                    });
                });
            });
        }
    }

    private static Crafter machine(GameTestHelper h, String name) {
        Crafter c = (Crafter) put(h, name, 4, 1, 2, Direction.NORTH);
        IEnergyStorage wall = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(c.pos), Direction.NORTH);
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
        return c;
    }

    /** One assembler without a recipe makes cables and then circuits out of them. */
    static void circuits(GameTestHelper h) {
        Crafter a = machine(h, "assembler_2");
        Net net = new Net(h);
        net.teach("crafting/copper_cable");
        net.teach("crafting/circuit");
        // As if the world was closed and opened all the time.
        var storage = h.getLevel().getDataStorage();
        var registries = h.getLevel().registryAccess();
        h.onEachTick(() -> storage.set(Orders.NAME, Orders.load(Orders.of(h.getLevel()).save(new CompoundTag(), registries), registries)));
        AEItemKey circuit = AEItemKey.of(ours("circuit"));
        net.order(circuit, 4, () -> {
            net.store(AEItemKey.of(ours("iron_plate")), 10);
            net.store(AEItemKey.of(ours("copper_plate")), 10);
        });
        h.succeedWhen(() -> {
            h.assertTrue(net.grid() != null && net.stored(circuit) == 4, "circuits: " + (net.grid() == null ? 0 : net.stored(circuit)) + ", status " + a.status);
            h.assertTrue(net.stored(AEItemKey.of(ours("iron_plate"))) == 6 && net.stored(AEItemKey.of(ours("copper_plate"))) == 4, "used as much as the recipes say");
            h.assertTrue(a.isEmpty() && a.recipe() == net.recipe("crafting/circuit"), "nothing is left in the machine");
        });
    }

    /** Fluids go in with the order, and come back too. */
    static void acid(GameTestHelper h) {
        Crafter plant = machine(h, "chemical_plant");
        Net net = new Net(h);
        net.teach("chemistry/sulfuric_acid");
        net.teach("chemistry/plastic");
        AEFluidKey acid = AEFluidKey.of(FluidNames.own("sulfuric_acid"));
        net.order(acid, 100, () -> {
            net.store(AEItemKey.of(ours("iron_plate")), 2);
            net.store(AEItemKey.of(ours("sulfur")), 10);
            net.store(AEFluidKey.of(FluidNames.own("water")), 200);
        });
        h.succeedWhen(() -> h.assertTrue(net.grid() != null && net.stored(acid) == 100, "acid: " + (net.grid() == null ? 0 : net.stored(acid)) + ", status " + plant.status));
    }

    /** An electric furnace takes orders too. */
    static void plates(GameTestHelper h) {
        machine(h, "electric_furnace");
        Net net = new Net(h);
        net.teach("smelting/iron_plate");
        AEItemKey plate = AEItemKey.of(ours("iron_plate"));
        net.order(plate, 3, () -> net.store(AEItemKey.of(Items.RAW_IRON), 3));
        h.succeedWhen(() -> h.assertTrue(net.grid() != null && net.stored(plate) == 3, "plates: " + (net.grid() == null ? 0 : net.stored(plate))));
    }

    /** What a player makes by hand in the machine stays there. */
    static void leavesTheRestAlone(GameTestHelper h) {
        Crafter a = machine(h, "assembler_2");
        Net net = new Net(h);
        net.teach("crafting/copper_cable");
        a.setRecipe(net.recipe("crafting/iron_gear"), (i, n) -> {});
        FactoryTests.give(h, a, ours("iron_plate"), 2);
        AEItemKey cable = AEItemKey.of(ours("copper_cable"));
        net.order(cable, 2, () -> net.store(AEItemKey.of(ours("copper_plate")), 1));
        h.runAfterDelay(200, () -> {
            h.assertTrue(a.recipe() == net.recipe("crafting/iron_gear") && a.outputCount(0) == 1, "the gear is still there");
            h.assertTrue(net.stored(cable) == 0, "nothing else was made");
            a.extract(a.offers(i -> true), 1);
        });
        h.succeedWhen(() -> {
            h.assertTrue(net.grid() != null && net.stored(cable) == 2, "no cable after the machine was emptied");
            h.assertTrue(net.stored(AEItemKey.of(ours("iron_gear"))) == 0, "the gear is not for the network");
        });
    }
}
