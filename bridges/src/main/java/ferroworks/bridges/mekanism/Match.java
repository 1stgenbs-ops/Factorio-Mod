package ferroworks.bridges.mekanism;

import ferroworks.mod.link.FluidNames;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A fluid of ours that is a chemical for Mekanism.
 *
 * @param worth how much of theirs one unit of ours stands for
 */
record Match(String fluid, String chemical, int worth) {
    /**
     * One unit of our steam gives 30 kJ in an engine, which is 300 FE. A unit of theirs gives at most 10 of their
     * joules in a turbine, and 2.5 of these are one FE.
     */
    private static final Match[] ALL = {new Match("steam", "steam", 75), new Match("sulfuric_acid", "sulfuric_acid", 1)};

    /** Null for a fluid that they do not know. */
    static Match of(FluidStack s) {
        String name = FluidNames.of(s);
        for (Match m : ALL) if (m.fluid.equals(name)) return m;
        return null;
    }

    /** Null for a chemical that we do not know. */
    static Match of(ChemicalStack s) {
        if (!s.isEmpty()) for (Match m : ALL) if (s.is(m.holder())) return m;
        return null;
    }

    private Holder<Chemical> holder() {
        return MekanismAPI.CHEMICAL_REGISTRY.getHolderOrThrow(ResourceKey.create(MekanismAPI.CHEMICAL_REGISTRY_NAME, ResourceLocation.fromNamespaceAndPath("mekanism", chemical)));
    }

    /** This many units of ours, as theirs. */
    ChemicalStack theirs(long units) {
        return units <= 0 ? ChemicalStack.EMPTY : new ChemicalStack(holder(), units * worth);
    }

    /** What this much of theirs is for us. Less than one unit is nothing. */
    FluidStack ours(long amount) {
        long units = Math.min(Integer.MAX_VALUE, amount / worth);
        return units <= 0 ? FluidStack.EMPTY : new FluidStack(FluidNames.own(fluid), (int) units);
    }
}
