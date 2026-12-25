package ferroworks.mod.link;

import ferroworks.core.Factory;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.mod.Content;
import ferroworks.mod.menu.NodeContainer;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * What hoppers, pipes and storage systems see of a machine: the slots of its screen. They get as much into it as an
 * inserter would, and only finished products come out. It always looks at the factory as it is now.
 */
final class ItemLink implements IItemHandler {
    private final Factory f;
    private final long pos;
    private Node node;
    /** Set when this is the input or output block of a larger machine, whose slots are then shown. */
    private Port port;
    private NodeContainer slots;

    ItemLink(Factory f, long pos) {
        this.f = f;
        this.pos = pos;
    }

    /** The slots of the machine that is here at the moment, or null. */
    private NodeContainer slots() {
        Node n = f.at(pos);
        port = n instanceof Port p ? p : null;
        if (port != null) n = port.control();
        else if (n != null && n.shut()) n = null;
        if (n != node) {
            node = n;
            slots = n == null || !NodeMenu.hasSlots(n.proto) ? null : new NodeContainer(f, n);
        }
        return slots;
    }

    private boolean has(int slot) {
        return slots() != null && slot >= 0 && slot < slots.getContainerSize();
    }

    /**
     * The one slot of a machine that takes this item, or -1. Roboports have several for it: then it is one with more of
     * the same, or else the first empty one, as when the machine puts it away.
     */
    private int slotFor(ItemStack s) {
        int first = -1, empty = -1;
        for (int i = 0; i < slots.getContainerSize(); i++) {
            if (!slots.canPlaceItem(i, s)) continue;
            ItemStack here = slots.getItem(i);
            if (here.is(s.getItem()) && here.getCount() < here.getMaxStackSize()) return i;
            if (empty < 0 && here.isEmpty()) empty = i;
            if (first < 0) first = i;
        }
        return empty >= 0 ? empty : first;
    }

    @Override
    public int getSlots() {
        return slots() == null ? 0 : slots.getContainerSize();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return has(slot) ? slots.getItem(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack s, boolean simulate) {
        if (s.isEmpty() || !isItemValid(slot, s)) return s;
        int item = Content.id(f.catalog, s.getItem()), n;
        if (port != null && port.accepts(item) == 0) return s;
        if (node instanceof Chest c) {
            if (slot >= c.limit || c.count[slot] > 0 && c.item[slot] != item) return s;
            n = Math.min(s.getCount(), f.catalog.stackSize(item) - c.count[slot]);
            if (n > 0 && !simulate) c.set(slot, item, c.count[slot] + n);
        } else {
            n = Math.min(s.getCount(), node.accepts(item));
            if (n > 0 && !simulate) node.insert(item, n);
        }
        return n <= 0 ? s : s.copyWithCount(s.getCount() - n);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0 || !has(slot) || !slots.isOutput(slot)) return ItemStack.EMPTY;
        ItemStack s = slots.getItem(slot);
        if (port != null && !(port.gives() && port.passes(Content.id(f.catalog, s.getItem())))) return ItemStack.EMPTY;
        s.setCount(Math.min(s.getCount(), Math.min(amount, s.getMaxStackSize())));
        if (!simulate && !s.isEmpty()) slots.removeItem(slot, s.getCount());
        return s;
    }

    @Override
    public int getSlotLimit(int slot) {
        return Item.ABSOLUTE_MAX_STACK_SIZE;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack s) {
        if (!has(slot)) return false;
        return node instanceof Chest ? slots.canPlaceItem(slot, s) : slot == slotFor(s);
    }
}
