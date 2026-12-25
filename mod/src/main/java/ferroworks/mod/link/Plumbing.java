package ferroworks.mod.link;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Segment;
import ferroworks.core.node.Node;
import ferroworks.mod.block.MachineBlock;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.ArrayList;
import java.util.List;

/**
 * Moves fluid between the pipes and machines of the factory and the tanks of other mods that touch them. A tank that
 * can be filled and emptied ends up as full as the pipe, just like one of ours. Machines are filled or emptied completely.
 */
public final class Plumbing {
    /** Ticks between two exchanges, and until every pipe has looked at its surroundings again. */
    private static final int EVERY = 5, ROUND = 100;
    /** Tanks of one block that are looked at. */
    private static final int MOST_TANKS = 64;

    private record Joint(Box box, Dir side, BlockCapabilityCache<IFluidHandler, Direction> other) {}

    private final ServerLevel level;
    private final Factory f;
    /** Told about pipes that have to be drawn anew. */
    private final LongConsumer changed;
    private final Long2ObjectLinkedOpenHashMap<List<Joint>> joints = new Long2ObjectLinkedOpenHashMap<>();
    private final LongSet fresh = new LongLinkedOpenHashSet();

    public Plumbing(ServerLevel level, Factory f, LongConsumer changed) {
        this.level = level;
        this.f = f;
        this.changed = changed;
    }

    /** Something at or next to this cell has changed. */
    public void look(long cell) {
        fresh.add(cell);
    }

    /** True when the pipe in this cell is joined to a block outside of the factory on that side. */
    public boolean connects(long cell, Dir side) {
        List<Joint> here = joints.get(cell);
        return here != null && here.stream().anyMatch(j -> j.side == side);
    }

    public void tick() {
        List<Node> nodes = f.nodes();
        for (int i = (int) (f.time() % ROUND); i < nodes.size(); i += ROUND) if (nodes.get(i).boxes().length > 0) fresh.add(nodes.get(i).pos);
        if (!fresh.isEmpty()) {
            for (long c : fresh) search(c);
            fresh.clear();
        }
        if (f.time() % EVERY != 0 || joints.isEmpty()) return;
        f.segments();
        for (List<Joint> here : joints.values()) {
            for (Joint j : here) {
                IFluidHandler other = j.other.getCapability();
                if (other != null && j.box.only() != Box.CLOSED) exchange(j.box, other);
            }
        }
    }

    private void search(long cell) {
        Node n = f.at(cell);
        List<Joint> was = joints.getOrDefault(cell, List.of()), now = new ArrayList<>();
        if (n != null && n.boxes().length > 0 && level.hasChunkAt(BlockPos.of(cell))) {
            for (Dir d : Dir.ALL) {
                Box b = Box.at(n, d);
                long next = Pos.step(cell, d);
                if (b == null || b.only() == f.catalog.fluids.id(Heat.NAME) || f.at(next) != null) continue;
                Joint old = was.stream().filter(j -> j.side == d && j.box == b).findFirst().orElse(null);
                Direction face = MachineBlock.direction(d.opposite());
                BlockPos at = BlockPos.of(next);
                if (!level.hasChunkAt(at)) {
                    if (old != null) now.add(old);
                } else if (level.getCapability(Capabilities.FluidHandler.BLOCK, at, face) != null) {
                    now.add(old != null ? old : new Joint(b, d, BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, at, face)));
                }
            }
        }
        if (now.equals(was)) return;
        if (now.isEmpty()) joints.remove(cell);
        else joints.put(cell, now);
        changed.accept(cell);
    }

    // ---- Moving ----

    private void exchange(Box b, IFluidHandler other) {
        Segment s = b.segment;
        // What the block next to us holds of our fluid, or of any fluid that we could take.
        FluidStack kind = FluidStack.EMPTY;
        int fluid = s.fluid;
        long theirs = 0, space = 0;
        for (int i = 0, n = Math.min(MOST_TANKS, other.getTanks()); i < n; i++) {
            FluidStack in = other.getFluidInTank(i);
            if (in.isEmpty()) {
                space = Math.max(space, other.getTankCapacity(i));
                continue;
            }
            String name = FluidNames.of(in);
            int id = name == null ? 0 : f.catalog.fluids.id(name);
            if (id == 0 || s.fluid != 0 && s.fluid != id || s.fluid == 0 && s.room(id) == 0) continue;
            kind = in.copy();
            fluid = id;
            theirs = in.getAmount();
            space = other.getTankCapacity(i);
            break;
        }
        if (fluid == 0 || space <= 0) return;
        long ours = s.amount / FluidNode.UNIT, capacity = s.capacity / FluidNode.UNIT, room = s.room(fluid) / FluidNode.UNIT;
        // How much has to go over for both to be equally full. A full pipe fills the last bit too.
        double exact = ((double) ours * space - (double) theirs * capacity) / ((double) capacity + space);
        long even = (long) (room == 0 ? Math.ceil(exact) : exact);
        boolean gives = theirs > 0 && !other.drain(kind.copyWithAmount(1000), FluidAction.SIMULATE).isEmpty();
        long give = even;
        if (b.flow == Box.Flow.OUT || b.flow == Box.Flow.BOTH && theirs > 0 && !gives) give = ours;
        else if (b.flow == Box.Flow.IN || gives && theirs < space && other.fill(kind.copyWithAmount(1000), FluidAction.SIMULATE) == 0) give = -room;
        if (give > 0 && b.flow != Box.Flow.IN) push(s, other, kind, (int) Math.min(Integer.MAX_VALUE, give));
        else if (give < 0 && gives && b.flow != Box.Flow.OUT) pull(s, other, kind, fluid, (int) Math.min(room, Math.min(theirs, -give)));
    }

    private void push(Segment s, IFluidHandler other, FluidStack kind, int n) {
        FluidStack offer = null;
        if (!kind.isEmpty()) {
            offer = offer(other, kind.getFluid(), n);
        } else {
            // Most machines only know the fluid of their own mod.
            for (Fluid like : FluidNames.all(f.catalog.fluids.name(s.fluid))) if ((offer = offer(other, like, n)) != null) break;
        }
        if (offer != null) s.drain(other.fill(offer, FluidAction.EXECUTE) * FluidNode.UNIT);
    }

    private static FluidStack offer(IFluidHandler other, Fluid fluid, int n) {
        int fits = other.fill(new FluidStack(fluid, n), FluidAction.SIMULATE);
        return fits <= 0 ? null : new FluidStack(fluid, Math.min(n, fits));
    }

    private static void pull(Segment s, IFluidHandler other, FluidStack kind, int fluid, int n) {
        if (n <= 0) return;
        FluidStack got = other.drain(kind.copyWithAmount(n), FluidAction.EXECUTE);
        s.fill(fluid, got.getAmount() * FluidNode.UNIT);
    }
}
