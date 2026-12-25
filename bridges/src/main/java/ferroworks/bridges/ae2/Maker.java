package ferroworks.bridges.ae2;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import ferroworks.core.Catalog;
import ferroworks.core.Factory;
import ferroworks.core.Recipe;
import ferroworks.core.Stack;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.link.FluidNames;
import it.unimi.dsi.fastutil.ints.Int2LongMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;

import java.util.List;

/**
 * One side of a machine, as the pattern provider there sees it. An empty machine makes whatever pattern it is given,
 * and changes its recipe for that. {@link Orders} brings the products back.
 */
final class Maker implements ICraftingMachine {
    /** More crafts than that in one pattern are not believed. */
    private static final int MOST = 1 << 16;

    private final ServerLevel level;
    private final BlockPos pos;
    private final Direction side;

    Maker(ServerLevel level, BlockPos pos, Direction side) {
        this.level = level;
        this.pos = pos;
        this.side = side;
    }

    private Factory factory() {
        return FactoryLevel.get(level).factory;
    }

    /** The machine that works here, or the larger one this block belongs to. Null when there is none. */
    private Crafter crafter() {
        Node n = factory().at(pos.asLong());
        if (n instanceof Port p) n = p.control();
        return n instanceof Crafter c && c.master() == c ? c : null;
    }

    @Override
    public PatternContainerGroup getCraftingMachineInfo() {
        Crafter c = crafter();
        if (c == null) return PatternContainerGroup.nothing();
        Item item = Content.MACHINES.get(c.proto.name()).get().asItem();
        return new PatternContainerGroup(AEItemKey.of(item), item.getDescription(), List.of());
    }

    /** One that is still at work for another provider waits until that has everything. */
    @Override
    public boolean acceptsPlans() {
        Crafter c = crafter();
        return c != null && Orders.of(level).mayUse(c, pos.relative(side));
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs, Direction side) {
        Crafter c = crafter();
        if (c == null || !acceptsPlans()) return false;
        Amounts in = new Amounts(), out = new Amounts();
        for (KeyCounter k : inputs) for (Object2LongMap.Entry<AEKey> e : k) if (!in.add(e.getKey(), e.getLongValue())) return false;
        for (GenericStack s : pattern.getOutputs()) if (!out.add(s.what(), s.amount())) return false;
        // While something is inside, only more of the same can go in.
        List<Recipe> all = c.recipe() != null && !c.isEmpty() ? List.of(c.recipe()) : factory().catalog.inCategory(c.proto.category());
        for (Recipe r : all) {
            int times = times(r, in, out);
            // Another recipe would have no room for the fluids that are still to be handed over.
            if (r != c.recipe() && Orders.of(level).owesFluids(c)) continue;
            if (times == 0 || !c.order(r, times, !in.fluids.isEmpty())) continue;
            long[] fluids = new long[r.fluidOut().length];
            for (int i = 0; i < fluids.length; i++) fluids[i] = out.fluids.get(r.fluidOut()[i].item());
            Orders.of(level).add(c, pos.relative(side), side, r, fluids);
            return true;
        }
        return all.stream().noneMatch(r -> times(r, in, out) > 0) && putIn(c, in);
    }

    /**
     * How many crafts of this recipe the pattern stands for, or 0 when it means something else. Fluids may be missing
     * in it, then they come through pipes.
     */
    private static int times(Recipe r, Amounts in, Amounts out) {
        // Nobody can wait for what only comes sometimes.
        if (r.chance().length > 0 || r.out().length + r.fluidOut().length == 0) return 0;
        boolean solid = r.out().length > 0;
        Stack first = (solid ? r.out() : r.fluidOut())[0];
        long times = (solid ? out.items : out.fluids).get(first.item()) / first.count();
        if (times < 1 || times > MOST) return 0;
        boolean same = in.items.equals(Amounts.of(r.in(), times)) && out.items.equals(Amounts.of(r.out(), times))
                && (in.fluids.isEmpty() || in.fluids.equals(Amounts.of(r.fluidIn(), times)))
                && (out.fluids.isEmpty() || out.fluids.equals(Amounts.of(r.fluidOut(), times)));
        return same ? (int) times : 0;
    }

    /** A pattern that is only a part of the recipe a player has chosen. The rest comes another way, and so do the products leave. */
    private boolean putIn(Crafter c, Amounts in) {
        if (!in.fluids.isEmpty() || c.recipe() == null || in.items.isEmpty()) return false;
        for (Int2LongMap.Entry e : in.items.int2LongEntrySet()) if (c.accepts(e.getIntKey()) < e.getLongValue()) return false;
        for (Int2LongMap.Entry e : in.items.int2LongEntrySet()) c.insert(e.getIntKey(), (int) e.getLongValue());
        return true;
    }

    /** Items and fluids by their number in the {@link Catalog}. */
    private final class Amounts {
        final Int2LongMap items = new Int2LongOpenHashMap(), fluids = new Int2LongOpenHashMap();

        static Int2LongMap of(Stack[] stacks, long times) {
            Int2LongMap m = new Int2LongOpenHashMap();
            for (Stack s : stacks) m.mergeLong(s.item(), s.count() * times, Long::sum);
            return m;
        }

        /** False for something that the factory does not know. */
        boolean add(AEKey key, long n) {
            if (n <= 0) return true;
            Catalog c = factory().catalog;
            if (key instanceof AEItemKey k && !k.hasComponents()) {
                items.mergeLong(c.main(Content.id(c, k.getItem())), n, Long::sum);
                return true;
            }
            String fluid = key instanceof AEFluidKey k ? FluidNames.of(k.toStack(1)) : null;
            if (fluid == null) return false;
            fluids.mergeLong(c.fluids.id(fluid), n, Long::sum);
            return true;
        }
    }
}
