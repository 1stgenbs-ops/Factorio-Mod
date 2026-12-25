package ferroworks.mod.menu;

import ferroworks.core.Factory;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.node.Big;
import ferroworks.core.node.Burner;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Turret;
import ferroworks.core.robot.Roboport;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Shows what a node holds as item stacks. The stacks are copies: changes only count when they are set back. */
public final class NodeContainer implements Container {
    private final Factory f;
    private final Node node;
    private final NodeMenu.Layout layout;

    public NodeContainer(Factory f, Node node) {
        this.f = f;
        this.node = node;
        layout = NodeMenu.Layout.of(node.proto);
    }

    /** True for slots that automation may empty. */
    public boolean isOutput(int slot) {
        return node instanceof Chest || node instanceof Roboport || slot >= layout.in() && slot < layout.in() + layout.out();
    }

    private Burner burner() {
        return ((Machine) node).burner;
    }

    @Override
    public int getContainerSize() {
        return layout.size();
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) return false;
        return true;
    }

    private ItemStack stack(int item, int count) {
        return count <= 0 ? ItemStack.EMPTY : new ItemStack(Content.item(f.catalog, item), count);
    }

    @Override
    public ItemStack getItem(int slot) {
        if (node instanceof Chest c) return stack(c.item[slot], c.count[slot]);
        if (node instanceof Turret t) return stack(t.item, t.count);
        if (node instanceof Roboport p) return stack(p.item[slot], p.count[slot]);
        if (node instanceof Lab l) return stack(f.catalog.packs[slot], l.count(slot));
        if (node instanceof ferroworks.core.node.RocketSilo s) return stack(s.itemOf(slot), s.count(slot));
        if (node instanceof Reactor r) return slot == 0 ? stack(f.catalog.fuelCell, r.cells()) : stack(f.catalog.usedCell, r.used());
        if (slot == layout.fuel()) return stack(burner().item, burner().count);
        Crafter c = (Crafter) node;
        if (c.recipe() == null) return ItemStack.EMPTY;
        if (slot < layout.in()) {
            return slot < c.recipe().in().length ? stack(c.recipe().in()[slot].item(), c.inputCount(slot)) : ItemStack.EMPTY;
        }
        slot -= layout.in();
        return slot < c.recipe().out().length ? stack(c.recipe().out()[slot].item(), c.outputCount(slot)) : ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack s) {
        int item = Content.id(f.catalog, s.getItem()), count = s.getCount();
        if (node instanceof Chest c) {
            c.set(slot, item, count);
        } else if (node instanceof Turret t) {
            t.set(item, count);
        } else if (node instanceof Roboport p) {
            p.set(slot, item, count);
        } else if (node instanceof Lab l) {
            l.set(slot, count);
        } else if (node instanceof ferroworks.core.node.RocketSilo silo) {
            silo.set(slot, count == 0 ? silo.itemOf(slot) : item, count);
        } else if (node instanceof Reactor r) {
            if (slot == 0) r.setCells(count);
            else r.setUsed(count);
        } else if (slot == layout.fuel()) {
            burner().item = count == 0 ? 0 : item;
            burner().count = count;
            node.changed();
        } else if (slot < layout.in()) {
            ((Crafter) node).setInput(slot, item, count);
        } else {
            ((Crafter) node).setOutput(slot - layout.in(), count);
        }
    }

    /** Machines may hold more in a slot than a stack of the game may have, and a larger stack in a hand could not be saved. */
    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack all = getItem(slot);
        ItemStack taken = all.split(Math.min(amount, all.getMaxStackSize()));
        if (!taken.isEmpty()) setItem(slot, all);
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return removeItem(slot, Item.ABSOLUTE_MAX_STACK_SIZE);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack s) {
        // Items with their own data, such as names or damage, would lose it.
        if (!s.isComponentsPatchEmpty()) return false;
        int item = Content.id(f.catalog, s.getItem());
        if (node instanceof Chest) return true;
        if (node instanceof Turret) return f.catalog.ammo(item) > 0;
        if (node instanceof Roboport p) return p.fits(slot, item);
        if (node instanceof Lab) return f.catalog.packs[slot] == item;
        if (node instanceof ferroworks.core.node.RocketSilo silo) return slot < layout.in() && silo.itemOf(slot) == item;
        if (node instanceof Reactor) return slot == 0 && item == f.catalog.fuelCell;
        if (slot == layout.fuel()) return f.catalog.fuel(item) > 0;
        return slot < layout.in() && ((Crafter) node).allows(slot, item);
    }

    @Override
    public void setChanged() {}

    @Override
    public boolean stillValid(Player player) {
        if (f.byId(node.id) != node) return false;
        // The walls of a big machine open its screen, too.
        if (node instanceof Big b && b.body() != null) return Bodies.box(b.body()).distanceToSqr(player.getEyePosition()) < 64;
        return player.distanceToSqr(Vec3.atCenterOf(BlockPos.of(node.pos))) < 64;
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < getContainerSize(); i++) setItem(i, ItemStack.EMPTY);
    }
}
