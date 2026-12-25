package ferroworks.bridges.test;

import ferroworks.bridges.mekanism.MekanismBridge;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Segment;
import ferroworks.core.node.Node;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.put;

/** Pipes next to the tubes of Mekanism. */
final class TubeRuns {
    private TubeRuns() {}

    private static IChemicalHandler chemicals(GameTestHelper h, int x, int y, int z, Direction side) {
        return h.getLevel().getCapability(MekanismBridge.CHEMICALS, h.absolutePos(new BlockPos(x, y, z)), side);
    }

    private static ChemicalStack chemical(String name, long n) {
        return new ChemicalStack(MekanismAPI.CHEMICAL_REGISTRY.getHolderOrThrow(ResourceKey.create(MekanismAPI.CHEMICAL_REGISTRY_NAME,
                ResourceLocation.fromNamespaceAndPath("mekanism", name))), n);
    }

    private static Segment segment(GameTestHelper h, Node n) {
        factory(h).segments();
        return n.boxes()[0].segment;
    }

    /** Our tank, a pipe, two tubes and a tank of theirs at the end. */
    private static Node row(GameTestHelper h) {
        Node tank = put(h, "storage_tank", 1, 1, 2, Direction.NORTH);
        put(h, "pipe", 2, 1, 2, Direction.NORTH);
        for (int x = 3; x < 5; x++) BridgeTests.theirs(h, "mekanism:ultimate_pressurized_tube", x, 1, 2);
        BridgeTests.theirs(h, "mekanism:basic_chemical_tank", 5, 1, 2);
        return tank;
    }

    /** One unit of steam becomes 75 of theirs, and nothing gets lost on the way. */
    static void steamOut(GameTestHelper h) {
        Node tank = row(h);
        segment(h, tank).fill(factory(h).catalog.fluids.id("steam"), 1000 * FluidNode.UNIT);
        h.succeedWhen(() -> {
            long theirs = 0;
            IChemicalHandler tube = chemicals(h, 3, 1, 2, Direction.WEST), end = chemicals(h, 5, 1, 2, Direction.UP);
            h.assertTrue(tube != null && end != null, "tubes and tanks can be asked");
            h.assertTrue(end.getChemicalInTank(0).getAmount() > 20_000, "in their tank: " + end.getChemicalInTank(0));
            theirs = tube.getChemicalInTank(0).getAmount() + end.getChemicalInTank(0).getAmount();
            long ours = segment(h, tank).amount;
            h.assertTrue(ours * 75 / FluidNode.UNIT + theirs == 75_000, "ours: " + ours / FluidNode.UNIT + ", theirs: " + theirs);
        });
    }

    /** Acid from their tank runs into ours. */
    static void acidIn(GameTestHelper h) {
        // Their tank gives at the front, which looks north.
        Node tank = put(h, "storage_tank", 2, 1, 1, Direction.NORTH);
        BridgeTests.theirs(h, "mekanism:basic_chemical_tank", 2, 1, 2);
        IChemicalHandler theirs = null;
        for (Direction d : Direction.values()) {
            IChemicalHandler side = chemicals(h, 2, 1, 2, d);
            if (side != null && side.insertChemical(chemical("sulfuric_acid", 8000), Action.SIMULATE).isEmpty()) theirs = side;
        }
        h.assertTrue(theirs != null, "their tank takes acid somewhere");
        theirs.insertChemical(chemical("sulfuric_acid", 8000), Action.EXECUTE);
        h.succeedWhen(() -> {
            Segment s = segment(h, tank);
            h.assertTrue(s.fluid == factory(h).catalog.fluids.id("sulfuric_acid") && s.amount > 3000 * FluidNode.UNIT, "in our tank: " + s.amount / FluidNode.UNIT);
        });
    }

    /** What the tubes see of a pipe: only what both sides know, and only in whole units. */
    static void wholeUnits(GameTestHelper h) {
        Node pipe = put(h, "storage_tank", 1, 1, 2, Direction.NORTH);
        IChemicalHandler side = chemicals(h, 1, 1, 2, Direction.EAST);
        h.assertTrue(side != null, "a tube fits on our tank");
        h.assertTrue(side.insertChemical(chemical("steam", 160), Action.EXECUTE).getAmount() == 10, "two units of ours, ten are left");
        h.assertTrue(segment(h, pipe).amount == 2 * FluidNode.UNIT, "inside: " + segment(h, pipe).amount);
        h.assertTrue(side.insertChemical(chemical("hydrogen", 100), Action.EXECUTE).getAmount() == 100, "no hydrogen");
        h.assertTrue(side.insertChemical(chemical("sulfuric_acid", 100), Action.EXECUTE).getAmount() == 100, "no acid on top of steam");
        h.assertTrue(side.getChemicalInTank(0).getAmount() == 150, "they see " + side.getChemicalInTank(0));
        h.assertTrue(side.extractChemical(100, Action.EXECUTE).getAmount() == 75, "one unit comes out");
        h.assertTrue(side.extractChemical(70, Action.EXECUTE).isEmpty(), "less than one does not");
        h.succeed();
    }

    static void recipes(GameTestHelper h) {
        for (String r : List.of("oxidizing/fissile_fuel_from_uranium_235", "oxidizing/nuclear_waste_from_used_fuel_cell", "crystallizing/uranium_235")) {
            h.assertTrue(h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("ferroworks_bridges", r)).isPresent(), "no recipe " + r);
        }
        h.succeed();
    }
}
