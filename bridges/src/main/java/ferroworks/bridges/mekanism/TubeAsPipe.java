package ferroworks.bridges.mekanism;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A tube, tank or machine of Mekanism, the way our pipes know the pipes of other mods. */
record TubeAsPipe(IChemicalHandler tube) implements IFluidHandler {
    private static Action action(FluidAction a) {
        return Action.fromFluidAction(a);
    }

    @Override
    public int getTanks() {
        return tube.getChemicalTanks();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        ChemicalStack s = tube.getChemicalInTank(tank);
        Match m = Match.of(s);
        return m == null ? FluidStack.EMPTY : m.ours(s.getAmount());
    }

    @Override
    public int getTankCapacity(int tank) {
        Match m = Match.of(tube.getChemicalInTank(tank));
        return (int) Math.min(Integer.MAX_VALUE, tube.getChemicalTankCapacity(tank) / (m == null ? 1 : m.worth()));
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack s) {
        Match m = Match.of(s);
        return m != null && tube.isValid(tank, m.theirs(1));
    }

    @Override
    public int fill(FluidStack s, FluidAction action) {
        Match m = Match.of(s);
        if (m == null) return 0;
        // Only whole units of ours, or some would be lost.
        int units = (int) ((m.theirs(s.getAmount()).getAmount() - tube.insertChemical(m.theirs(s.getAmount()), Action.SIMULATE).getAmount()) / m.worth());
        if (units <= 0 || action.simulate()) return Math.max(0, units);
        return units - (int) Math.ceilDiv(tube.insertChemical(m.theirs(units), action(action)).getAmount(), m.worth());
    }

    @Override
    public FluidStack drain(FluidStack s, FluidAction action) {
        Match m = Match.of(s);
        return m == null ? FluidStack.EMPTY : drain(m, s.getAmount(), action);
    }

    @Override
    public FluidStack drain(int max, FluidAction action) {
        for (int i = 0; i < tube.getChemicalTanks(); i++) {
            Match m = Match.of(tube.getChemicalInTank(i));
            if (m != null) return drain(m, max, action);
        }
        return FluidStack.EMPTY;
    }

    private FluidStack drain(Match m, int max, FluidAction action) {
        if (max <= 0) return FluidStack.EMPTY;
        FluidStack got = m.ours(tube.extractChemical(m.theirs(max), Action.SIMULATE).getAmount());
        if (got.isEmpty() || action.simulate()) return got;
        return m.ours(tube.extractChemical(m.theirs(got.getAmount()), action(action)).getAmount());
    }
}
