package ferroworks.bridges.ae2;

import ferroworks.bridges.Bridges;
import ferroworks.core.Catalog;
import ferroworks.core.Factory;
import ferroworks.core.Recipe;
import ferroworks.core.Stack;
import ferroworks.core.node.Crafter;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.link.FluidNames;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectRBTreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Arrays;
import java.util.Iterator;

/** The machines of a dimension that work for a pattern provider. Whatever they make goes back to it until they are empty. */
public final class Orders extends SavedData {
    public static final String NAME = Bridges.ID + "_orders";
    private static final Factory<Orders> KIND = new Factory<>(Orders::new, Orders::load);
    /** Ticks between two deliveries. */
    private static final int EVERY = 4;

    /**
     * @param side   where the provider touches the machine
     * @param recipe a player who changes it takes the machine back
     * @param fluids what the provider still waits for, in the order of the recipe
     */
    private record Order(BlockPos provider, Direction side, String recipe, long[] fluids) {}

    /** By the place of the machine. Sorted, so that a loaded world goes on in the same order. */
    private final Long2ObjectMap<Order> orders = new Long2ObjectRBTreeMap<>();

    public static Orders of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(KIND, NAME);
    }

    boolean mayUse(Crafter c, BlockPos provider) {
        Order o = orders.get(c.pos);
        return o == null || o.provider.equals(provider);
    }

    boolean owesFluids(Crafter c) {
        Order o = orders.get(c.pos);
        return o != null && Arrays.stream(o.fluids).anyMatch(n -> n > 0);
    }

    void add(Crafter c, BlockPos provider, Direction side, Recipe r, long[] fluids) {
        Order o = orders.get(c.pos);
        if (o != null && o.recipe.equals(r.name())) for (int i = 0; i < Math.min(fluids.length, o.fluids.length); i++) fluids[i] += o.fluids[i];
        orders.put(c.pos, new Order(provider, side, r.name(), fluids));
        setDirty();
    }

    void tick(ServerLevel level) {
        if (orders.isEmpty() || level.getGameTime() % EVERY != 0) return;
        ferroworks.core.Factory f = FactoryLevel.get(level).factory;
        for (Iterator<Long2ObjectMap.Entry<Order>> i = orders.long2ObjectEntrySet().iterator(); i.hasNext(); ) {
            Long2ObjectMap.Entry<Order> e = i.next();
            Order o = e.getValue();
            if (!level.isLoaded(o.provider)) continue;
            if (f.at(e.getLongKey()) instanceof Crafter c && c.recipe() != null && c.recipe().name().equals(o.recipe) && deliver(level, f.catalog, c, o)) continue;
            i.remove();
            setDirty();
        }
    }

    /** False when there is nothing left to do, or nobody to do it for. Then the products stay in the machine. */
    private boolean deliver(ServerLevel level, Catalog catalog, Crafter c, Order o) {
        Direction face = o.side.getOpposite();
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, o.provider, face);
        if (items == null) return false;
        Stack[] out = c.recipe().out();
        for (int i = 0; i < out.length; i++) {
            if (c.outputCount(i) == 0) continue;
            ItemStack all = new ItemStack(Content.item(catalog, out[i].item()));
            all.setCount(Math.min(all.getMaxStackSize(), c.outputCount(i)));
            int n = all.getCount() - ItemHandlerHelper.insertItemStacked(items, all, false).getCount();
            if (n > 0) c.extract(out[i].item(), n);
        }
        boolean waits = false;
        IFluidHandler tank = level.getCapability(Capabilities.FluidHandler.BLOCK, o.provider, face);
        // A datapack may have changed the recipe since.
        for (int i = 0; i < Math.min(o.fluids.length, c.recipe().fluidOut().length); i++) {
            if (o.fluids[i] == 0) continue;
            waits = true;
            if (tank == null) continue;
            FluidStack all = new FluidStack(FluidNames.own(catalog.fluids.name(c.recipe().fluidOut()[i].item())), (int) Math.min(Integer.MAX_VALUE, o.fluids[i]));
            int n = c.extractFluid(i, tank.fill(all, FluidAction.SIMULATE));
            if (n == 0) continue;
            tank.fill(all.copyWithAmount(n), FluidAction.EXECUTE);
            o.fluids[i] -= n;
            setDirty();
        }
        return waits || !c.isEmpty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        orders.forEach((pos, o) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("machine", pos);
            t.putLong("provider", o.provider.asLong());
            t.putString("side", o.side.getSerializedName());
            t.putString("recipe", o.recipe);
            t.putLongArray("fluids", o.fluids);
            list.add(t);
        });
        tag.put("orders", list);
        return tag;
    }

    public static Orders load(CompoundTag tag, HolderLookup.Provider registries) {
        Orders all = new Orders();
        for (Tag each : tag.getList("orders", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) each;
            Direction side = Direction.byName(t.getString("side"));
            if (side == null) continue;
            all.orders.put(t.getLong("machine"), new Order(BlockPos.of(t.getLong("provider")), side, t.getString("recipe"), t.getLongArray("fluids")));
        }
        return all;
    }
}
