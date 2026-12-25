package ferroworks.mod.link;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Segment;
import ferroworks.core.node.Node;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * What pipes of other mods see of one side of a machine or pipe: a single tank, as big as everything that is connected
 * to it. One unit of fluid is one millibucket.
 */
final class FluidLink implements IFluidHandler {
    private final Factory f;
    private final long pos;
    /** Null when it is not known which side is asked for. */
    private final Dir side;

    private FluidLink(Factory f, long pos, Dir side) {
        this.f = f;
        this.pos = pos;
        this.side = side;
    }

    /** Null for a side without an opening, so that pipes do not join it. */
    static FluidLink of(Factory f, long pos, Dir side) {
        FluidLink l = new FluidLink(f, pos, side);
        return l.box() == null ? null : l;
    }

    /** The box that opens to this side at the moment, or null. */
    private Box box() {
        Node n = f.at(pos);
        if (n == null || n.boxes().length == 0) return null;
        // Also builds the segments, if an edit has taken them apart.
        f.segments();
        if (side != null) return pipes(Box.at(n, side));
        for (Box b : n.boxes()) if (b.only() != Box.CLOSED) return pipes(b);
        return null;
    }

    /** Heat is no fluid for other mods. */
    private Box pipes(Box b) {
        return b == null || b.only() == f.catalog.fluids.id(Heat.NAME) ? null : b;
    }

    private FluidStack stack(int fluid, long amount) {
        return fluid == 0 || amount == 0 ? FluidStack.EMPTY : new FluidStack(FluidNames.own(f.catalog.fluids.name(fluid)), (int) amount);
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        Box b = tank == 0 ? box() : null;
        return b == null ? FluidStack.EMPTY : stack(b.segment.fluid, Math.min(Integer.MAX_VALUE, b.segment.amount / FluidNode.UNIT));
    }

    @Override
    public int getTankCapacity(int tank) {
        Box b = tank == 0 ? box() : null;
        return b == null ? 0 : (int) Math.min(Integer.MAX_VALUE, b.segment.capacity / FluidNode.UNIT);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack s) {
        String name = FluidNames.of(s);
        Box b = tank == 0 ? box() : null;
        return name != null && b != null && (b.only() == 0 || b.only() == f.catalog.fluids.id(name));
    }

    @Override
    public int fill(FluidStack s, FluidAction action) {
        String name = FluidNames.of(s);
        Box b = name == null ? null : box();
        if (b == null || b.flow == Box.Flow.OUT) return 0;
        int fluid = f.catalog.fluids.id(name);
        int n = (int) Math.min(s.getAmount(), b.segment.room(fluid) / FluidNode.UNIT);
        if (n > 0 && action.execute()) b.segment.fill(fluid, n * FluidNode.UNIT);
        return n;
    }

    @Override
    public FluidStack drain(FluidStack s, FluidAction action) {
        String name = FluidNames.of(s);
        if (name == null) return FluidStack.EMPTY;
        FluidStack got = drain(s.getAmount(), f.catalog.fluids.id(name), action);
        // Whoever asks for the steam of another mod by its name gets that.
        Fluid asked = s.getFluid();
        return got.isEmpty() || got.is(asked) ? got : new FluidStack(asked, got.getAmount());
    }

    @Override
    public FluidStack drain(int max, FluidAction action) {
        return drain(max, 0, action);
    }

    private FluidStack drain(int max, int wanted, FluidAction action) {
        Box b = box();
        if (b == null || b.flow == Box.Flow.IN) return FluidStack.EMPTY;
        Segment s = b.segment;
        if (wanted != 0 && s.fluid != wanted) return FluidStack.EMPTY;
        FluidStack got = stack(s.fluid, Math.min(max, s.amount / FluidNode.UNIT));
        if (action.execute()) s.drain(got.getAmount() * FluidNode.UNIT);
        return got;
    }
}
