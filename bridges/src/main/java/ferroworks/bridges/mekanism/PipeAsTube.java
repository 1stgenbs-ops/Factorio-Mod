package ferroworks.bridges.mekanism;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** One of our pipes or machines, the way the tubes of Mekanism know what they can fill. */
record PipeAsTube(IFluidHandler pipe) implements IChemicalHandler {
    @Override
    public int getChemicalTanks() {
        return pipe.getTanks();
    }

    @Override
    public ChemicalStack getChemicalInTank(int tank) {
        FluidStack s = pipe.getFluidInTank(tank);
        Match m = Match.of(s);
        return m == null ? ChemicalStack.EMPTY : m.theirs(s.getAmount());
    }

    /** Nothing in Mekanism does this to the tanks of others, but it has to be answered. */
    @Override
    public void setChemicalInTank(int tank, ChemicalStack s) {
        pipe.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.EXECUTE);
        insertChemical(tank, s, Action.EXECUTE);
    }

    @Override
    public long getChemicalTankCapacity(int tank) {
        Match m = Match.of(pipe.getFluidInTank(tank));
        return (long) pipe.getTankCapacity(tank) * (m == null ? 1 : m.worth());
    }

    @Override
    public boolean isValid(int tank, ChemicalStack s) {
        Match m = Match.of(s);
        return m != null && pipe.isFluidValid(tank, m.ours(m.worth()));
    }

    /** Gives back what does not fit, and what is less than one unit of ours. */
    @Override
    public ChemicalStack insertChemical(int tank, ChemicalStack s, Action action) {
        Match m = Match.of(s);
        FluidStack ours = m == null ? FluidStack.EMPTY : m.ours(s.getAmount());
        if (ours.isEmpty()) return s;
        long left = s.getAmount() - (long) pipe.fill(ours, action.toFluidAction()) * m.worth();
        return left == 0 ? ChemicalStack.EMPTY : s.copyWithAmount(left);
    }

    @Override
    public ChemicalStack extractChemical(int tank, long amount, Action action) {
        Match m = Match.of(pipe.getFluidInTank(tank));
        FluidStack ours = m == null ? FluidStack.EMPTY : m.ours(amount);
        return ours.isEmpty() ? ChemicalStack.EMPTY : m.theirs(pipe.drain(ours, action.toFluidAction()).getAmount());
    }
}
