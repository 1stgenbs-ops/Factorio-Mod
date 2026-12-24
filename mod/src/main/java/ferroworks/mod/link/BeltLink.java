package ferroworks.mod.link;

import ferroworks.core.Factory;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.mod.Content;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** What other mods see of a belt: one slot for each item that is on the block. First the left lane, then the right one. */
final class BeltLink implements IItemHandler {
    private final Factory f;
    private final long pos;

    BeltLink(Factory f, long pos) {
        this.f = f;
        this.pos = pos;
    }

    private Belt belt() {
        return f.belts.at(pos);
    }

    @Override
    public int getSlots() {
        return 2 * Belts.PER_LANE;
    }

    private boolean has(int slot) {
        return slot >= 0 && slot < getSlots() && belt() != null;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return extractItem(slot, 1, true);
    }

    /** Puts one item in the middle of the lane, as an inserter does. */
    @Override
    public ItemStack insertItem(int slot, ItemStack s, boolean simulate) {
        if (s.isEmpty() || !isItemValid(slot, s)) return s;
        if (!f.belts.put(belt(), slot / Belts.PER_LANE, Content.id(f.catalog, s.getItem()), simulate)) return s;
        return s.copyWithCount(s.getCount() - 1);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0 || !has(slot)) return ItemStack.EMPTY;
        int lane = slot / Belts.PER_LANE, place = slot % Belts.PER_LANE;
        int item = simulate ? f.belts.peek(belt(), lane, place) : f.belts.takeAt(belt(), lane, place);
        return item == 0 ? ItemStack.EMPTY : new ItemStack(Content.item(f.catalog, item));
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack s) {
        return has(slot) && s.isComponentsPatchEmpty();
    }
}
