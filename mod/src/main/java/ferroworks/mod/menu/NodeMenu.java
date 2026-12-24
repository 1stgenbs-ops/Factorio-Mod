package ferroworks.mod.menu;

import ferroworks.core.Catalog;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Recipe;
import ferroworks.core.fluid.Box;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.Comparator;
import java.util.List;

/** One menu for everything that holds items: chests, furnaces, assemblers and whatever burns fuel. */
public final class NodeMenu extends AbstractContainerMenu {
    public static final int PROGRESS = 0, FUEL = 1, STATUS = 2, RECIPE = 3, LIMIT = 4;
    /** Two numbers for each fluid box: which of {@link Content#FLUIDS} belongs in it, from 1, and how full it is in thousandths. */
    public static final int FLUIDS = 5;

    /** Rows of recipes on the screen at once. */
    public static final int ROWS = 5;

    /** Slots are in this order: inputs or chest slots, outputs, fuel. {@code fuel} is -1 when there is none. */
    public record Layout(int in, int out, int fuel) {
        public int size() {
            return in + out + (fuel >= 0 ? 1 : 0);
        }

        static Layout of(Proto p) {
            return switch (p.kind()) {
                case CHEST -> new Layout(p.supply(), 0, -1);
                case CRAFTER -> p.category().equals("oil_processing") ? new Layout(0, 0, -1) : p.ports().size() > 0 ? new Layout(2, 1, -1)
                        : new Layout(4, 1, p.burner() ? 5 : -1);
                case LAB -> new Layout(Content.PACKS.size(), 0, -1);
                case TURRET -> new Layout(1, 0, -1);
                case FURNACE -> new Layout(1, 1, p.burner() ? 2 : -1);
                default -> new Layout(0, 0, 0);
            };
        }
    }

    public final Proto proto;
    public final Layout layout;
    public final ContainerData data;
    /** Recipes an assembler can be set to, in the same order on both sides. */
    public final List<RecipeHolder<MachineRecipe>> recipes;
    /** Height of the part above the player's inventory. */
    public final int top;
    private final Container container;
    private final Factory factory;
    private final Node node;

    public static boolean hasMenu(Proto p) {
        return p.kind() == Kind.CHEST || p.kind() == Kind.CRAFTER || p.kind() == Kind.FURNACE || p.kind() == Kind.LAB || p.kind() == Kind.TURRET
                || p.burner() && p.kind() != Kind.INSERTER;
    }

    /** True when the machine holds items, even if it has no screen. */
    public static boolean hasSlots(Proto p) {
        return (hasMenu(p) || p.burner()) && Layout.of(p).size() > 0;
    }

    /** Client side. */
    public NodeMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, Content.MACHINES.get(buf.readUtf()).get().proto, null, null);
    }

    public NodeMenu(int id, Inventory inv, Factory factory, Node node) {
        this(id, inv, node.proto, factory, node);
    }

    private NodeMenu(int id, Inventory inv, Proto proto, Factory factory, Node node) {
        super(Content.MENU.get(), id);
        this.proto = proto;
        this.factory = factory;
        this.node = node;
        layout = Layout.of(proto);
        container = node == null ? new SimpleContainer(layout.size()) : new NodeContainer(factory, node);
        data = node == null ? new SimpleContainerData(FLUIDS + 2 * proto.ports().size()) : new NodeData();
        recipes = inv.player.level().getRecipeManager().getAllRecipesFor(Content.RECIPE_TYPE.get()).stream()
                .filter(h -> h.value().category().equals(proto.category()) && h.value().usable())
                .sorted(Comparator.comparing(RecipeHolder::id)).toList();

        if (proto.kind() == Kind.CHEST) {
            int rows = (layout.in + 8) / 9;
            top = 18 + rows * 18 + 14;
            for (int i = 0; i < layout.in; i++) addSlot(new NodeSlot(i, 8 + i % 9 * 18, 18 + i / 9 * 18));
        } else {
            // Below the slots of a crafter is a grid with nine recipes in a row.
            top = proto.kind() == Kind.CRAFTER ? 60 + Math.min(ROWS, (recipes.size() + 8) / 9) * 18 : 84;
            for (int i = 0; i < layout.in; i++) {
                addSlot(new NodeSlot(i, proto.kind() == Kind.CRAFTER ? 8 + i * 18 : 44 + i * 18, proto.kind() == Kind.CRAFTER ? 20 : 22));
            }
            for (int i = 0; i < layout.out; i++) addSlot(new NodeSlot(layout.in + i, 124, proto.kind() == Kind.CRAFTER ? 20 : 31));
            if (layout.fuel >= 0) {
                boolean picks = proto.kind() == Kind.CRAFTER;
                addSlot(new NodeSlot(layout.fuel, picks ? 150 : 44, picks ? 20 : layout.in == 0 ? 31 : 53));
            }
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inv, 9 + i, 8 + i % 9 * 18, top + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, 8 + i * 18, top + 58));
        addDataSlots(data);
    }

    /** Numbers for the screen, read from the machine whenever the menu is sent. */
    private final class NodeData implements ContainerData {
        @Override
        public int get(int i) {
            return switch (i) {
                case PROGRESS -> node instanceof Crafter c ? c.progress() : node instanceof Lab l ? l.left() : 0;
                case FUEL -> node instanceof Machine m && m.burner != null && m.burner.energyMax > 0
                        ? (int) (m.burner.energy * 1000 / m.burner.energyMax) : 0;
                case STATUS -> node.status.ordinal();
                case RECIPE -> node instanceof Crafter c ? recipeIndex(c.recipe()) + 1 : 0;
                case LIMIT -> node instanceof Chest c ? c.limit : 0;
                default -> fluid(node.boxes()[(i - FLUIDS) / 2], (i - FLUIDS) % 2 == 0);
            };
        }

        private int fluid(Box b, boolean which) {
            factory.segments();
            if (b.only() == Box.CLOSED) return 0;
            return which ? Content.FLUIDS.indexOf(factory.catalog.fluids.name(b.only())) + 1 : (int) (b.segment.amount * 1000 / b.segment.capacity);
        }

        @Override
        public void set(int i, int value) {}

        @Override
        public int getCount() {
            return FLUIDS + 2 * proto.ports().size();
        }
    }

    private int recipeIndex(Recipe r) {
        if (r != null) {
            for (int i = 0; i < recipes.size(); i++) if (recipes.get(i).id().toString().equals(r.name())) return i;
        }
        return -1;
    }

    /** The current recipe, or null. */
    public MachineRecipe recipe() {
        int i = data.get(RECIPE) - 1;
        return i < 0 || i >= recipes.size() ? null : recipes.get(i).value();
    }

    /** The button that sets a recipe and puts in what the player has for it: enough for one craft, or as much as fits. */
    public int fillButton(int recipe, boolean all) {
        return recipe + recipes.size() * (all ? 2 : 1);
    }

    /** Crafters: sets the recipe and may fill it. Chests: sets how many slots automation may fill. */
    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (node instanceof Crafter c && button >= 0 && button < 3 * recipes.size()) {
            Catalog cat = factory.catalog;
            RecipeHolder<MachineRecipe> chosen = recipes.get(button % recipes.size());
            Recipe r = cat.recipes.get(chosen.id().toString());
            if (r == null || !factory.unlocked(r)) return false;
            // Furnaces choose by themselves.
            if (!c.isFurnace()) {
                c.setRecipe(r, (item, count) ->
                        Content.stacks(cat, item, count, player.getInventory()::placeItemBackInInventory));
            }
            if (button >= recipes.size()) fill(player.getInventory(), chosen.value(), button >= 2 * recipes.size());
            return true;
        }
        if (node instanceof Chest c && button >= 0 && button <= c.item.length) {
            c.limit = button;
            c.changed();
            return true;
        }
        return false;
    }

    private void fill(Inventory from, MachineRecipe r, boolean all) {
        for (int i = 0; i < Math.min(layout.in, r.ingredients().size()); i++) {
            MachineRecipe.Part part = r.ingredients().get(i);
            Slot to = slots.get(i);
            for (int j = 0; j < Inventory.INVENTORY_SIZE; j++) {
                ItemStack have = from.getItem(j);
                int more = (all ? have.getMaxStackSize() : part.count()) - to.getItem().getCount();
                if (more > 0 && part.test(have)) to.safeInsert(have, more);
            }
        }
        from.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    /** Shift-click. Node slots hand out copies, so vanilla's moveItemStackTo, which edits stacks in place, cannot fill them. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot from = slots.get(index);
        ItemStack stack = from.getItem().copy();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        int before = stack.getCount(), own = layout.size();
        if (index < own) {
            moveItemStackTo(stack, own, slots.size(), true);
        } else {
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < own && !stack.isEmpty(); i++) {
                    Slot to = slots.get(i);
                    // First top up stacks, then use empty slots.
                    if (to.hasItem() == (pass == 0)) stack = to.safeInsert(stack);
                }
            }
        }
        if (stack.getCount() != before) from.setByPlayer(stack);
        return ItemStack.EMPTY;
    }

    private final class NodeSlot extends Slot {
        private final int slot;

        NodeSlot(int slot, int x, int y) {
            super(NodeMenu.this.container, slot, x, y);
            this.slot = slot;
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            if (slot >= layout.in && slot != layout.fuel) return false;
            if (node != null) return container.canPlaceItem(slot, s);
            // The client only guesses; the server decides.
            if (!s.isComponentsPatchEmpty()) return false;
            if (slot == layout.fuel) return s.getBurnTime(null) > 0;
            if (proto.kind() == Kind.CHEST) return true;
            if (proto.kind() == Kind.TURRET) return Content.AMMO.keySet().stream().anyMatch(s::is);
            if (proto.kind() == Kind.LAB) return s.is(Content.PACKS.get(slot));
            if (proto.kind() == Kind.CRAFTER) {
                MachineRecipe r = recipe();
                return r != null && slot < r.ingredients().size() && r.ingredients().get(slot).test(s);
            }
            return recipes.stream().anyMatch(h -> h.value().ingredients().get(0).test(s));
        }
    }
}
