package ferroworks.mod.menu;

import ferroworks.core.Catalog;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Proto;
import ferroworks.core.Recipe;
import ferroworks.core.Shape;
import ferroworks.core.Stack;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.fluid.Vat;
import ferroworks.core.fluid.Ways;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.power.Battery;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.card.CardItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.Comparator;
import java.util.List;

/** One menu for everything that holds items: chests, furnaces, assemblers and whatever burns fuel. */
public final class NodeMenu extends AbstractContainerMenu {
    public static final int PROGRESS = 0, FUEL = 1, STATUS = 2, RECIPE = 3, LIMIT = 4;
    /**
     * Only for big machines: the size, how many small machines it is worth, what is wrong with it, and where that is,
     * counted from the control block.
     */
    public static final int WIDTH = 5, HEIGHT = 6, DEPTH = 7, UNITS = 8, FAULT = 9, FAULT_CELL = 10, MISSING = 11, FAULT_X = 12, FAULT_Y = 13, FAULT_Z = 14;
    /** The two halves of a number that is too large for one: units in a tank, kilowatts from a turbine, or kilojoules in a battery. */
    private static final int LARGE = 15;
    /** How many cards fit in, and what those inside do in thousandths. */
    public static final int CARD_SLOTS = 17, SPEED = 18, POWER = 19, POLLUTION = 20, EXTRA = 21;
    /**
     * Only for reactors: degrees, height of the rods in thousandths, where the player wants them or -1, what is left of
     * the burning cell in thousandths, and 1 after a shutdown.
     */
    public static final int DEGREES = 22, RODS = 23, MODE = 24, BURNING = 25, TRIPPED = 26;
    /** Only for batteries: what goes in, or out if it is negative, in thousandths of the most that is possible. */
    public static final int CURRENT = 27;
    /** How many there are of each of {@link Content#CARDS}. */
    public static final int CARDS = 28;
    /** Two numbers for each gauge: which of {@link Content#FLUIDS} belongs in it, from 1, and how full it is in thousandths. */
    public static final int FLUIDS = CARDS + 9;

    /** Buttons that change the size of a big machine, pour a tank out and take cards out. Lower ones choose recipes. */
    private static final int SIZE_BUTTON = 1 << 20, EMPTY_BUTTON = SIZE_BUTTON + 100, CARD_BUTTON = SIZE_BUTTON + 200;
    /** Buttons of reactors. The last one is the first of 101 that hold the rods at a height in percent. */
    public static final int AUTO_BUTTON = SIZE_BUTTON + 300, RESTART_BUTTON = AUTO_BUTTON + 1, ROD_BUTTON = AUTO_BUTTON + 10;
    /** Where the slot for cards is, to the right of the window. */
    public static final int CARD_X = 182, CARD_Y = 20;
    /** Height of the lines about the size of a big machine. */
    public static final int STRIP = 44;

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
                case CRAFTER -> p.category().equals("oil_processing") ? new Layout(0, 0, -1) : p.category().equals("chemistry") ? new Layout(2, 1, -1)
                        : p.category().equals("centrifuging") ? new Layout(2, 2, -1) : new Layout(4, 1, p.burner() ? 5 : -1);
                case REACTOR -> new Layout(1, 1, -1);
                case LAB -> new Layout(Content.PACKS.size(), 0, -1);
                case TURRET -> new Layout(1, 0, -1);
                case FURNACE -> new Layout(1, 1, p.burner() ? 2 : -1);
                default -> new Layout(0, 0, p.burner() ? 0 : -1);
            };
        }
    }

    /** How many gauges for fluids there are, for what goes in and for what comes out. */
    public record Gauges(int in, int out) {
        public int size() {
            return in + out;
        }

        static Gauges of(Proto p) {
            if (p.shape() == null) return new Gauges(p.ports().in().size(), p.ports().out().size());
            return switch (p.shape()) {
                case FURNACE, BANK -> new Gauges(0, 0);
                case LINE -> new Gauges(1, 0);
                case VESSEL -> new Gauges(2, 1);
                case TOWER -> new Gauges(2, 3);
                case TANK -> new Gauges(1, 0);
                case TURBINE, REACTOR, COOLER -> new Gauges(1, 1);
            };
        }
    }

    public final Proto proto;
    public final Layout layout;
    public final Gauges gauges;
    /** Where the machine is. */
    public final BlockPos pos;
    /** True while the client shows the slot for cards. */
    public boolean cardsShown;
    public final ContainerData data;
    /** Recipes an assembler can be set to, in the same order on both sides. */
    public final List<RecipeHolder<MachineRecipe>> recipes;
    /** Height of the part above the player's inventory. */
    public final int top;
    private final Level level;
    private final Container container;
    private final Factory factory;
    private final Node node;

    public static boolean hasMenu(Proto p) {
        return p.kind() == Kind.CHEST || p.kind() == Kind.CRAFTER || p.kind() == Kind.FURNACE || p.kind() == Kind.LAB || p.kind() == Kind.TURRET
                || p.shape() != null || p.slots() > 0 || p.burner() && p.kind() != Kind.INSERTER;
    }

    /** False for a recipe with more fluids than the machine has openings. */
    private static boolean hasRoom(Proto p, MachineRecipe r) {
        return p.shape() != null || r.fluids().size() <= p.ports().in().size() && r.fluidResults().size() <= p.ports().out().size();
    }

    /** True when the machine holds items, even if it has no screen. */
    public static boolean hasSlots(Proto p) {
        return (hasMenu(p) || p.burner()) && Layout.of(p).size() > 0;
    }

    /** Client side. */
    public NodeMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, Content.MACHINES.get(buf.readUtf()).get().proto, buf.readBlockPos(), null, null);
    }

    public NodeMenu(int id, Inventory inv, Factory factory, Node node) {
        this(id, inv, node.proto, BlockPos.of(node.pos), factory, node);
    }

    /** Opens the screen of a machine for a player. */
    public static void open(Player player, Factory factory, Node node) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new NodeMenu(id, inv, factory, node), Content.MACHINES.get(node.proto.name()).get().getName()), buf -> {
            buf.writeUtf(node.proto.name());
            buf.writeBlockPos(BlockPos.of(node.pos));
        });
    }

    private NodeMenu(int id, Inventory inv, Proto proto, BlockPos pos, Factory factory, Node node) {
        super(Content.MENU.get(), id);
        this.proto = proto;
        this.factory = factory;
        this.node = node;
        this.pos = pos;
        level = inv.player.level();
        layout = Layout.of(proto);
        gauges = Gauges.of(proto);
        container = node == null ? new SimpleContainer(layout.size()) : new NodeContainer(factory, node);
        data = node == null ? new SimpleContainerData(FLUIDS + 2 * gauges.size()) : new NodeData();
        recipes = level.getRecipeManager().getAllRecipesFor(Content.RECIPE_TYPE.get()).stream()
                .filter(h -> h.value().category().equals(proto.category()) && h.value().usable() && hasRoom(proto, h.value()))
                .sorted(Comparator.comparing(RecipeHolder::id)).toList();

        if (proto.kind() == Kind.CHEST) {
            int rows = (layout.in + 8) / 9;
            top = 18 + rows * 18 + 14;
            for (int i = 0; i < layout.in; i++) addSlot(new NodeSlot(i, 8 + i % 9 * 18, 18 + i / 9 * 18));
        } else {
            // Below the slots of a crafter is a grid with nine recipes in a row.
            top = (proto.kind() == Kind.CRAFTER ? 60 + Math.min(ROWS, (recipes.size() + 8) / 9) * 18 : 84) + (proto.shape() == null ? 0 : STRIP);
            if (proto.kind() == Kind.REACTOR) {
                addSlot(new NodeSlot(0, 8, 20));
                addSlot(new NodeSlot(1, 8, 46));
            } else {
                for (int i = 0; i < layout.in; i++) {
                    addSlot(new NodeSlot(i, proto.kind() == Kind.CRAFTER ? 8 + i * 18 : 44 + i * 18, proto.kind() == Kind.CRAFTER ? 20 : 22));
                }
                for (int i = 0; i < layout.out; i++) addSlot(new NodeSlot(layout.in + i, 124 + i * 18, proto.kind() == Kind.CRAFTER ? 20 : 31));
            }
            if (layout.fuel >= 0) {
                boolean picks = proto.kind() == Kind.CRAFTER;
                addSlot(new NodeSlot(layout.fuel, picks ? 150 : 44, picks ? 20 : layout.in == 0 ? 31 : 53));
            }
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inv, 9 + i, 8 + i % 9 * 18, top + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, 8 + i * 18, top + 58));
        if (proto.slots() > 0) addSlot(new CardSlot());
        addDataSlots(data);
    }

    /** Numbers for the screen, read from the machine whenever the menu is sent. */
    private final class NodeData implements ContainerData {
        @Override
        public int get(int i) {
            return switch (i) {
                case PROGRESS -> node instanceof Battery b && b.capacity() > 0 ? (int) (b.charge() * 1000 / b.capacity()) : node instanceof Crafter c ? c.progress() : node instanceof Lab l ? l.left()
                        : node instanceof Cooler c && c.most() > 0 ? (int) (c.cooled() * 1000 / c.most()) : 0;
                case FUEL -> node instanceof Machine m && m.burner != null && m.burner.energyMax > 0
                        ? (int) (m.burner.energy * 1000 / m.burner.energyMax) : 0;
                case STATUS -> node.status.ordinal();
                case RECIPE -> node instanceof Crafter c ? recipeIndex(c.recipe()) + 1 : 0;
                case LIMIT -> node instanceof Chest c ? c.limit : 0;
                case LARGE -> (int) (large() >> 15);
                case LARGE + 1 -> (int) (large() & 0x7FFF);
                case CARD_SLOTS -> node instanceof Machine m ? m.cardSlots() : 0;
                case SPEED -> node instanceof Machine m ? m.cardSpeed() : 0;
                case POWER -> node instanceof Machine m ? m.cardPower() : 0;
                case POLLUTION -> node instanceof Machine m ? m.cardPollution() : 0;
                case EXTRA -> node instanceof Machine m ? m.cardExtra() : 0;
                case CURRENT -> node instanceof Battery b && b.rate() > 0 ? (int) (b.moved * 1000 / b.rate()) : 0;
                case DEGREES -> node instanceof Reactor r ? r.degrees() : 0;
                case RODS -> node instanceof Reactor r ? r.rods() : 0;
                case MODE -> node instanceof Reactor r ? r.mode() : 0;
                case BURNING -> node instanceof Reactor r ? r.burning() : 0;
                case TRIPPED -> node instanceof Reactor r && r.tripped() ? 1 : 0;
                default -> i < CARDS ? body(i) : i < FLUIDS ? cards(i - CARDS) : fluid((i - FLUIDS) / 2, (i - FLUIDS) % 2 == 0);
            };
        }

        private long large() {
            return switch (node) {
                case Vat v -> v.amount() / FluidNode.UNIT;
                case Turbine t -> t.output * 20 / 1000;
                case Battery b -> b.charge() / 1000;
                case Reactor r -> r.made() * 20 / 1000;
                case Cooler c -> c.cooled() * 20 / FluidNode.UNIT;
                default -> 0;
            };
        }

        private int body(int i) {
            if (!(node instanceof Big big) || big.body() == null) return 0;
            Body b = big.body();
            return switch (i) {
                case WIDTH -> b.size().width();
                case HEIGHT -> b.size().height();
                case DEPTH -> b.size().depth();
                case UNITS -> b.units();
                case FAULT -> b.fault().ordinal();
                case FAULT_CELL -> b.faultCell().ordinal();
                case MISSING -> b.missing();
                case FAULT_X -> Pos.x(b.faultAt()) - pos.getX();
                case FAULT_Y -> Pos.y(b.faultAt()) - pos.getY();
                default -> Pos.z(b.faultAt()) - pos.getZ();
            };
        }

        private int cards(int kind) {
            if (!(node instanceof Machine m) || kind >= Content.CARDS.size()) return 0;
            int item = Content.id(factory.catalog, card(kind));
            for (int i = 0; i < m.cards.kinds(); i++) if (m.cards.item(i) == item) return m.cards.count(i);
            return 0;
        }

        private int fluid(int gauge, boolean which) {
            factory.segments();
            if (node instanceof Vat v) return which ? number(v.fluid()) : v.amount() == 0 ? 0 : (int) Math.max(1, v.amount() * 1000 / Math.max(1, v.capacity()));
            if (!(node instanceof Big b) || b.body() == null) {
                Box box = node.boxes()[gauge];
                if (box.only() == Box.CLOSED) return 0;
                return which ? number(box.only()) : (int) (box.segment.amount * 1000 / box.segment.capacity);
            }
            boolean gives = gauge >= gauges.in;
            int fluid = 0;
            Catalog names = factory.catalog;
            if (node instanceof Turbine t) {
                fluid = gives ? names.fluids.id("used_steam") : t.steam();
            } else if (node instanceof Cooler) {
                fluid = names.fluids.id(gives ? "water" : "used_steam");
            } else if (node instanceof Reactor) {
                fluid = names.fluids.id(gives ? "hot_steam" : "water");
            } else if (node instanceof Crafter c && c.recipe() != null) {
                Stack[] all = gives ? c.recipe().fluidOut() : c.recipe().fluidIn();
                int i = gives ? gauge - gauges.in : gauge;
                if (i < all.length) fluid = all[i].item();
            }
            if (which || fluid == 0) return number(fluid);
            long amount = 0, room = 0;
            // Whatever comes may go into a turbine.
            for (Box way : Ways.of(b.body().ports(), gives, node instanceof Turbine && !gives ? 0 : fluid)) {
                amount += way.segment.amount;
                room += way.segment.capacity;
            }
            return room == 0 ? 0 : (int) (amount * 1000 / room);
        }

        private int number(int fluid) {
            return fluid == 0 ? 0 : Content.FLUIDS.indexOf(factory.catalog.fluids.name(fluid)) + 1;
        }

        @Override
        public void set(int i, int value) {}

        @Override
        public int getCount() {
            return FLUIDS + 2 * gauges.size();
        }
    }

    /** The units in a tank, the kilowatts that a turbine or reactor makes, the units of steam that a tower cools, or the kilojoules in a battery. */
    public int largeNumber() {
        return (data.get(LARGE) << 15) + data.get(LARGE + 1);
    }

    public Shape.Size size() {
        return new Shape.Size(data.get(WIDTH), data.get(HEIGHT), data.get(DEPTH));
    }

    public Body.Fault fault() {
        return Body.Fault.values()[data.get(FAULT)];
    }

    /** Says what keeps a big machine from working. */
    public Component faultText() {
        BlockPos at = pos.offset(data.get(FAULT_X), data.get(FAULT_Y), data.get(FAULT_Z));
        return Bodies.fault(proto.shape(), fault(), Shape.Cell.values()[data.get(FAULT_CELL)], at.asLong(), data.get(MISSING));
    }

    // ---- Upgrade cards ----

    private static List<DeferredItem<CardItem>> cardItems() {
        return List.copyOf(Content.CARDS.keySet());
    }

    public static Item card(int kind) {
        return cardItems().get(kind).get();
    }

    /** How many cards are inside. */
    public int cards() {
        int n = 0;
        for (int i = 0; i < Content.CARDS.size(); i++) n += data.get(CARDS + i);
        return n;
    }

    /** The button that takes out one card of a kind, or all of them. */
    public static int cardButton(int kind, boolean all) {
        return CARD_BUTTON + kind * 2 + (all ? 1 : 0);
    }

    /** Whatever is put in here goes to the cards of the machine, so this slot is always empty. */
    private final class CardSlot extends Slot {
        CardSlot() {
            super(new SimpleContainer(1), 0, CARD_X, CARD_Y);
        }

        private int room() {
            return node instanceof Machine m ? m.cardSlots() - m.cards.total() : data.get(CARD_SLOTS) - cards();
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            return s.getItem() instanceof CardItem && s.isComponentsPatchEmpty() && room() > 0;
        }

        @Override
        public int getMaxStackSize(ItemStack s) {
            return Math.max(0, Math.min(room(), s.getMaxStackSize()));
        }

        @Override
        public ItemStack getItem() {
            return ItemStack.EMPTY;
        }

        @Override
        public void setByPlayer(ItemStack now, ItemStack before) {
            if (node instanceof Machine m && !now.isEmpty()) m.addCards(factory, Content.id(factory.catalog, now.getItem()), now.getCount());
        }

        @Override
        public void set(ItemStack s) {}

        /** The server always shows it. */
        @Override
        public boolean isActive() {
            return node != null || cardsShown;
        }
    }

    // ---- Buttons ----

    /**
     * The button that makes a big machine larger or smaller.
     *
     * @param axis 0 for the width, 1 for the height, 2 for the depth
     * @param fast true for several steps at once
     */
    public static int sizeButton(int axis, boolean more, boolean fast) {
        return SIZE_BUTTON + axis * 4 + (more ? 1 : 0) + (fast ? 2 : 0);
    }

    public static int emptyButton() {
        return EMPTY_BUTTON;
    }

    private boolean special(Player player, int button) {
        if (button >= AUTO_BUTTON) {
            if (!(node instanceof Reactor r)) return false;
            if (button == RESTART_BUTTON) return r.restart();
            if (button > AUTO_BUTTON && (button < ROD_BUTTON || button > ROD_BUTTON + 100)) return false;
            r.setMode(button == AUTO_BUTTON ? Reactor.AUTO : (button - ROD_BUTTON) * Reactor.UP / 100);
            return true;
        }
        if (button >= CARD_BUTTON) {
            int kind = (button - CARD_BUTTON) / 2;
            if (!(node instanceof Machine m) || kind >= Content.CARDS.size()) return false;
            int item = Content.id(factory.catalog, card(kind)), n = m.takeCards(item, (button - CARD_BUTTON) % 2 == 1 ? Integer.MAX_VALUE : 1);
            Content.stacks(factory.catalog, item, n, player.getInventory()::placeItemBackInInventory);
            return n > 0;
        }
        if (button == EMPTY_BUTTON) {
            if (!(node instanceof Vat v)) return false;
            v.empty();
            return true;
        }
        int code = button - SIZE_BUTTON;
        if (code >= 12 || !(node instanceof Big b) || b.body() == null) return false;
        Shape.Size s = b.body().size();
        // The width is odd, and the height of a reactor even.
        int step = (code % 2 == 1 ? 1 : -1) * (code % 4 >= 2 ? 4 : code < 4 || b.body().shape == Shape.REACTOR ? 2 : 1);
        b.body().resize(factory, new Shape.Size(s.width() + (code < 4 ? step : 0), s.height() + (code / 4 == 1 ? step : 0), s.depth() + (code / 4 == 2 ? step : 0)));
        return true;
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
        if (button >= SIZE_BUTTON) return special(player, button);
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
            moveItemStackTo(stack, own, own + 36, true);
        } else {
            if (proto.slots() > 0 && stack.getItem() instanceof CardItem) stack = slots.get(own + 36).safeInsert(stack);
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
            if (proto.kind() == Kind.REACTOR) return s.is(Content.FUEL_CELL);
            if (proto.kind() == Kind.CRAFTER) {
                MachineRecipe r = recipe();
                return r != null && slot < r.ingredients().size() && r.ingredients().get(slot).test(s);
            }
            return recipes.stream().anyMatch(h -> h.value().ingredients().get(0).test(s)) || proto.category().equals(MachineRecipe.SMELTING)
                    && level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(s), level).isPresent();
        }
    }
}
