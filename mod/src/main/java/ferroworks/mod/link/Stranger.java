package ferroworks.mod.link;

import ferroworks.core.Catalog;
import ferroworks.core.Dir;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.function.IntPredicate;

/**
 * A block outside of the factory, as an inserter or drill sees it that touches one side of it. It may hold items or
 * not, and that can change at any time.
 */
public final class Stranger extends Node {
    /** Blocks like the furnace, which take ore only from above and give plates only to below. Inserters reach these sides too. */
    public static final TagKey<Block> ALL_SIDES = TagKey.create(Registries.BLOCK, Ferroworks.id("inserters_reach_all_sides"));

    private final ServerLevel level;
    private final Catalog catalog;
    private final BlockCapabilityCache<IItemHandler, Direction> side, above, below;
    /** The slot that {@link #offers} has just found. */
    private int found;

    public Stranger(ServerLevel level, Catalog catalog, long pos, Dir side) {
        super(0, null, pos, side);
        this.level = level;
        this.catalog = catalog;
        this.side = cache(MachineBlock.direction(side));
        above = cache(Direction.UP);
        below = cache(Direction.DOWN);
    }

    private BlockCapabilityCache<IItemHandler, Direction> cache(Direction d) {
        return BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, level, BlockPos.of(pos), d);
    }

    private boolean open() {
        return level.getBlockState(BlockPos.of(pos)).is(ALL_SIDES);
    }

    @Override
    public boolean silent() {
        return true;
    }

    /** Where this item can go in, or null. */
    private IItemHandler entry(ItemStack s) {
        IItemHandler h = side.getCapability();
        if (h == null) return null;
        if (ItemHandlerHelper.insertItemStacked(h, s, true).isEmpty()) return h;
        if (!open()) return null;
        h = above.getCapability();
        return h != null && ItemHandlerHelper.insertItemStacked(h, s, true).isEmpty() ? h : null;
    }

    /** What items come out of, or null. */
    private IItemHandler exit() {
        IItemHandler h = side.getCapability();
        return h != null && open() ? below.getCapability() : h;
    }

    @Override
    public int accepts(int item) {
        return entry(new ItemStack(Content.item(catalog, item))) == null ? 0 : 1;
    }

    @Override
    public void insert(int item, int count) {
        for (; count > 0; count--) {
            ItemStack s = new ItemStack(Content.item(catalog, item));
            IItemHandler h = entry(s);
            if (h != null) s = ItemHandlerHelper.insertItemStacked(h, s, false);
            // It said that there was room, but nothing may be lost when that was wrong.
            if (!s.isEmpty()) Block.popResource(level, BlockPos.of(pos), s);
        }
    }

    @Override
    public int offers(IntPredicate wanted) {
        IItemHandler h = exit();
        if (h == null) return 0;
        for (int i = 0, n = h.getSlots(); i < n; i++) {
            ItemStack s = h.getStackInSlot(i);
            // The factory only knows plain items.
            if (s.isEmpty() || !s.isComponentsPatchEmpty()) continue;
            int item = Content.id(catalog, s.getItem());
            if (!wanted.test(item) || h.extractItem(i, 1, true).isEmpty()) continue;
            found = i;
            return item;
        }
        return 0;
    }

    @Override
    public int extract(int item, int max) {
        IItemHandler h = exit();
        if (h == null) return 0;
        ItemStack s = h.extractItem(found, max, false);
        if (s.isEmpty() || Content.id(catalog, s.getItem()) == item && s.isComponentsPatchEmpty()) return s.getCount();
        // Another item than the one that was shown.
        Block.popResource(level, BlockPos.of(pos), s);
        return 0;
    }
}
