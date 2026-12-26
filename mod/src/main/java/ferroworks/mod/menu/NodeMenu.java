package ferroworks.mod.menu;

import ferroworks.core.Card;
import ferroworks.core.circuit.Circuits;
import ferroworks.core.node.Combinator;
import ferroworks.core.Catalog;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Proto;
import ferroworks.core.Recipe;
import ferroworks.core.Shape;
import ferroworks.core.Stack;
import ferroworks.core.fluid.Boiler;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.fluid.Segment;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.fluid.Vat;
import ferroworks.core.fluid.Ways;
import ferroworks.core.node.Beacon;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Filtered;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.power.Battery;
import ferroworks.core.robot.Fleet;
import ferroworks.core.robot.LogisticChest;
import ferroworks.core.robot.Roboport;
import ferroworks.core.robot.RobotNet;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.Reason;
import ferroworks.mod.card.CardItem;
import ferroworks.mod.robot.RobotItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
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
import java.util.Map;
import java.util.Locale;

/** One menu for everything that holds items or can be set: chests, furnaces, assemblers, inserters and whatever burns fuel. */
public final class NodeMenu extends AbstractContainerMenu {
    /** The status is one of {@link Reason}. */
    public static final int PROGRESS = 0, FUEL = 1, STATUS = 2, RECIPE = 3, LIMIT = 4;
    /**
     * Only for big machines: the size, how many small machines it is worth, what is wrong with it, and where that is,
     * counted from the control block.
     */
    public static final int WIDTH = 5, HEIGHT = 6, DEPTH = 7, UNITS = 8, FAULT = 9, FAULT_CELL = 10, MISSING = 11, FAULT_X = 12, FAULT_Y = 13, FAULT_Z = 14;
    /** The two halves of a number that is too large for one: units in a tank, kilowatts from a turbine, or kilojoules in a battery. */
    public static final int LARGE = 15;
    /** How many cards fit in, and what those inside do in thousandths. For a beacon, what it does to each machine. */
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
    /** The item or fluid that the status is about. */
    public static final int ABOUT = CARDS + 9;
    /**
     * Large numbers in two halves: tenths of an item per minute at full power, watts in hundreds, how fast a crafter is
     * in thousandths, and what is left in the ground. For a tank, how much fits into it and all that is joined to it.
     */
    public static final int RATE = ABOUT + 1, USES = RATE + 2, STRENGTH = USES + 2, LEFT = STRENGTH + 2;
    /** The registry number of an item, or 0: the ore under a drill, or the only thing that an inserter moves. */
    public static final int WHAT = LEFT + 2;
    /** How many beacons work on this machine. For a beacon, how many machines are in reach. */
    public static final int BEACONS = WHAT + 1;
    /** Two numbers for each gauge: which of {@link Content#FLUIDS} belongs in it, from 1, and how full it is in thousandths. */
    public static final int FLUIDS = BEACONS + 1;

    /**
     * Only for logistic chests, which have no gauges: the items that the chest asks for, how many of each, its rules
     * (1 to take from buffer chests, 2 to have other things carried away) and 1 when a roboport reaches it.
     */
    public static final int WANTS = FLUIDS, AMOUNTS = WANTS + LogisticChest.REQUESTS, RULES = AMOUNTS + LogisticChest.REQUESTS, SERVED = RULES + 1;
    /**
     * Only for roboports: how full its own battery is in thousandths, robots that charge here and that wait for it, then for
     * the whole network robots with nothing to do and all robots, of both kinds, its roboports, chests and orders, and two
     * problems: an item that is missing for an order, and 1 when there is no room to store things.
     */
    public static final int STORED = FLUIDS, CHARGES = STORED + 1, QUEUE = STORED + 2, CARRIERS_FREE = STORED + 3, CARRIERS = STORED + 4, BUILDERS_FREE = STORED + 5,
            BUILDERS = STORED + 6, PORTS = STORED + 7, CHESTS = STORED + 8, JOBS = STORED + 9, LACKS = STORED + 10, CROWDED = STORED + 11;

    /** Buttons that change the size of a big machine, pour a tank out and take cards out. Lower ones choose recipes. */
    private static final int SIZE_BUTTON = 1 << 20, EMPTY_BUTTON = SIZE_BUTTON + 100, CARD_BUTTON = SIZE_BUTTON + 200;
    /** Buttons of reactors. The last one is the first of 101 that hold the rods at a height in percent. */
    public static final int AUTO_BUTTON = SIZE_BUTTON + 300, RESTART_BUTTON = AUTO_BUTTON + 1, ROD_BUTTON = AUTO_BUTTON + 10;
    /** The first of the buttons that make an inserter move only one item. The registry number of the item is added to it. */
    private static final int FILTER_BUTTON = SIZE_BUTTON + (1 << 17);
    /**
     * Buttons of logistic chests: which item one of the requests is for, how many of it, and the first of two switches.
     * The place of the request comes above the lowest bits, which hold the item or the number.
     */
    private static final int REQUEST_BUTTON = 1 << 24, AMOUNT_BUTTON = 1 << 25, RULE_BUTTON = 1 << 26, ITEM_BITS = 18, AMOUNT_BITS = 14;
    /**
     * The rocket silo window is wider than the others, so that each of its five slots has room for its own label. Its slots
     * are {@link #SILO_PITCH} apart, the first at {@link #SILO_SLOT_X}, and the player's inventory is centred below them.
     */
    public static final int SILO_WIDTH = 240, SILO_TOP = 158, SILO_SLOT_X = 22, SILO_SLOT_Y = 31, SILO_PITCH = 46, SLOTS_OF_SILO = 5;

    public static int siloSlotX(int slot) {
        return SILO_SLOT_X + slot * SILO_PITCH;
    }

    /** What goes into the four slots of a rocket silo that take items. */
    public static final String[] SILO_ITEMS = {"light_structure", "rocket_fuel", "rocket_control_unit", "satellite"};

    /** Where the slot for cards is, to the right of the window. */
    public static final int CARD_Y = 20;
    /** Height of the lines about the size of a big machine. */
    public static final int STRIP = 44;

    /** Recipes in one row, and the size of each. */
    public static final int COLUMNS = 11, CELL = 18;
    /** Height of the lines above and between the recipes. */
    public static final int HEADING = 11, FOLD = 14;
    /** Where the tabs of the groups are, or the list without them, and how much higher the tabs are. */
    private static final int HEAD = 50, TABS = 22;
    /** So many recipes that groups and a search field help. */
    private static final int MANY = 4 * COLUMNS;
    /** The window has to fit on the smallest screen, which is 240 high. */
    private static final int LOWEST = 156;
    /** Width of the bar of a crafter and of a gauge beside it, with the gap. */
    public static final int BAR = 22, GAUGE = 14;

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
                case TURRET -> new Layout(p.category().isEmpty() ? 1 : 0, 0, -1);
                case ROBOPORT -> new Layout(Roboport.ROBOTS + Roboport.KITS, 0, -1);
                case FURNACE -> new Layout(1, 1, p.burner() ? 2 : -1);
                // Three ingredients and the payload, then the space science packs.
                case ROCKET_SILO -> new Layout(4, 1, -1);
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
            if (p.kind() == Kind.BOILER || p.kind() == Kind.EXCHANGER) return new Gauges(1, 1);
            if (p.kind() == Kind.TURRET && p.category().equals(ferroworks.core.node.Turret.FLAME)) return new Gauges(1, 0);
            if (p.kind() == Kind.TANK) return new Gauges(1, 0);
            if (p.shape() == null) return new Gauges(p.ports().in().size(), p.ports().out().size());
            return switch (p.shape()) {
                case LINE, TANK, ENGINE -> new Gauges(1, 0);
                case VESSEL, MIXER -> new Gauges(2, 1);
                case TOWER -> new Gauges(2, 3);
                case TURBINE, REACTOR, COOLER -> new Gauges(1, 1);
                default -> new Gauges(0, 0);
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
    /** Width of the window, and height of the part above the player's inventory. */
    public final int width, top;
    /** Where the list of recipes begins and how much of it is seen at once. Only crafters have one. */
    public final int listY, listHeight;
    /** True when there are tabs and a search field above the list. */
    public final boolean tabs;
    /** Crafters: where the bar and the free space to the right of the products begin. */
    public final int barX, sideX;
    private final Level level;
    private final Container container;
    private final Factory factory;
    private final Node node;

    public Node node() {
        return node;
    }

    public static boolean hasMenu(Proto p) {
        return p.kind() == Kind.CHEST || p.kind() == Kind.CRAFTER || p.kind() == Kind.FURNACE || p.kind() == Kind.LAB || p.kind() == Kind.TURRET
                || p.kind() == Kind.INSERTER || p.kind() == Kind.DRILL || p.kind() == Kind.ROBOPORT || p.shape() != null || p.slots() > 0 || p.burner()
                || p.kind() == Kind.COMBINATOR || p.kind() == Kind.ROCKET_SILO || p.kind() == Kind.PUMP || p.kind() == Kind.MOVER || p.kind() == Kind.TANK || p.kind() == Kind.BATTERY;
    }

    /** Machines whose window has a large picture and a few lines about it: the ore below, what is moved, or the beacon itself. */
    public static boolean tells(Proto p) {
        return p.kind() == Kind.BEACON || p.kind() == Kind.DRILL || p.kind() == Kind.PUMPJACK || p.kind() == Kind.INSERTER;
    }

    /** True for a chest that robots use. */
    public static boolean isLogistic(Proto p) {
        return p.kind() == Kind.CHEST && !p.category().isEmpty();
    }

    /** What robots do with a chest, or null for any other machine. */
    public LogisticChest.Role role() {
        return isLogistic(proto) ? LogisticChest.Role.valueOf(proto.category().toUpperCase(Locale.ROOT)) : null;
    }

    /** False for a recipe with more fluids than the machine has openings. */
    private static boolean hasRoom(Proto p, MachineRecipe r) {
        return p.shape() != null || r.fluids().size() <= p.ports().in().size() && r.fluidResults().size() <= p.ports().out().size();
    }

    /** True when the machine holds items, even if it has no screen. */
    public static boolean hasSlots(Proto p) {
        return hasMenu(p) && Layout.of(p).size() > 0;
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
        data = node == null ? new SimpleContainerData(numbers()) : new NodeData();
        recipes = level.getRecipeManager().getAllRecipesFor(Content.RECIPE_TYPE.get()).stream()
                .filter(h -> h.value().category().equals(proto.category()) && h.value().usable() && hasRoom(proto, h.value()))
                .sorted(Comparator.comparing(RecipeHolder::id)).toList();

        boolean crafter = proto.kind() == Kind.CRAFTER, big = proto.shape() != null, silo = proto.kind() == Kind.ROCKET_SILO;
        width = crafter ? 214 : proto.kind() == Kind.LAB ? 200 : silo ? SILO_WIDTH : 176;
        tabs = crafter && recipes.size() > MANY;
        listY = HEAD + (tabs ? TABS : 0);
        int rows = (recipes.size() + COLUMNS - 1) / COLUMNS, strip = big ? STRIP : 0;
        listHeight = !crafter ? 0 : Math.min(LOWEST - 2 - strip - listY, HEADING + rows * CELL + 1 + FOLD);
        if (crafter) {
            top = listY + listHeight + 2 + strip;
            int x = 8 + layout.in * CELL;
            for (int i = 0; i < layout.in; i++) addSlot(new NodeSlot(i, 8 + i * CELL, 18));
            // The gauges are in between, see gaugeX.
            barX = x + (gauges.in > 0 ? 2 + gauges.in * GAUGE : 4);
            x = barX + BAR + 4;
            for (int i = 0; i < layout.out; i++) addSlot(new NodeSlot(layout.in + i, x + i * CELL, 18));
            x += layout.out * CELL + gauges.out * GAUGE;
            if (layout.fuel >= 0) addSlot(new NodeSlot(layout.fuel, x + 4, 18));
            sideX = Math.max(128, x + (layout.fuel >= 0 ? CELL + 8 : 4));
        } else if (proto.kind() == Kind.CHEST) {
            top = 18 + (layout.in + 8) / 9 * 18 + 18;
            for (int i = 0; i < layout.in; i++) addSlot(new NodeSlot(i, 8 + i % 9 * 18, 18 + i / 9 * 18));
            barX = sideX = 0;
        } else if (proto.kind() == Kind.ROBOPORT) {
            top = ROBOTS_Y + 100;
            for (int i = 0; i < layout.in; i++) addSlot(new NodeSlot(i, ROBOTS_X + i % Roboport.ROBOTS * 18, ROBOTS_Y + i / Roboport.ROBOTS * 20));
            barX = sideX = 0;
        } else if (silo) {
            // Five slots in a row with room for a label above each, then the assembly bar, the buttons and the build guide.
            top = SILO_TOP;
            barX = sideX = 72;
            for (int i = 0; i < SLOTS_OF_SILO; i++) addSlot(new NodeSlot(i, siloSlotX(i), SILO_SLOT_Y));
        } else {
            top = big ? 84 + STRIP : 96;
            barX = sideX = 72;
            if (proto.kind() == Kind.REACTOR) {
                addSlot(new NodeSlot(0, 8, 20));
                addSlot(new NodeSlot(1, 8, 46));
            } else {
                for (int i = 0; i < layout.in; i++) addSlot(new NodeSlot(i, (proto.kind() == Kind.LAB ? 8 : 44) + i * 18, 22));
                for (int i = 0; i < layout.out; i++) addSlot(new NodeSlot(layout.in + i, 124 + i * 18, 22));
            }
            if (layout.fuel >= 0) addSlot(tells(proto) ? new NodeSlot(layout.fuel, 151, 26) : new NodeSlot(layout.fuel, 44, layout.in == 0 ? 31 : 53));
        }
        int left = (width - 9 * 18) / 2 + 1;
        for (int i = 0; i < 27; i++) addSlot(new Slot(inv, 9 + i, left + i % 9 * 18, top + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, left + i * 18, top + 58));
        if (proto.slots() > 0) addSlot(new CardSlot());
        addDataSlots(data);
    }

    /** Where the first slot of a roboport is. */
    public static final int ROBOTS_X = 44, ROBOTS_Y = 18;

    /** The last number: how much of its demand the power grid of the machine meets, in thousandths, or -1 without a grid. */
    public int gridIndex() {
        return numbers() - 1;
    }

    private int numbers() {
        return 1 + FLUIDS + (isLogistic(proto) ? SERVED + 1 - WANTS : proto.kind() == Kind.ROBOPORT ? CROWDED + 1 - STORED : 2 * gauges.size());
    }

    /** Numbers for the screen, read from the machine whenever the menu is sent. */
    private final class NodeData implements ContainerData {
        /** Counting robots takes some time, so this is only done once in a tick. */
        private Fleet.Crew carriers = NOBODY, builders = NOBODY;
        private int jobs;
        private long counted = -1;
        private static final Fleet.Crew NOBODY = new Fleet.Crew(0, 0);

        private int chest(LogisticChest c, int i) {
            if (i < AMOUNTS) return c.wants(i - WANTS) == 0 ? 0 : BuiltInRegistries.ITEM.getId(Content.item(factory.catalog, c.wants(i - WANTS)));
            if (i < RULES) return c.amount(i - AMOUNTS);
            return i == RULES ? (c.fromBuffers() ? 1 : 0) | (c.clears() ? 2 : 0) : c.served() ? 1 : 0;
        }

        private int port(Roboport p, int i) {
            RobotNet n = p.robotNet();
            if (i == STORED) return (int) (p.energy() * 1000 / Roboport.BUFFER);
            if (i == CHARGES) return p.charging();
            if (i == QUEUE) return p.waiting();
            if (n == null) return 0;
            if (counted != factory.time()) {
                counted = factory.time();
                carriers = factory.fleet.crew(n, false);
                builders = factory.fleet.crew(n, true);
                jobs = factory.fleet.orders(n);
            }
            return switch (i) {
                case CARRIERS_FREE -> carriers.free();
                case CARRIERS -> carriers.all();
                case BUILDERS_FREE -> builders.free();
                case BUILDERS -> builders.all();
                case PORTS -> n.ports.size();
                case CHESTS -> n.chests.size();
                case JOBS -> Math.min(jobs, Short.MAX_VALUE);
                case LACKS -> n.lacks(factory.time()) == 0 ? 0 : BuiltInRegistries.ITEM.getId(Content.item(factory.catalog, n.lacks(factory.time())));
                default -> n.isFull(factory.time()) ? 1 : 0;
            };
        }

        @Override
        public int get(int i) {
            if (i == gridIndex()) return grid();
            if (i >= FLUIDS && node instanceof LogisticChest c) return chest(c, i);
            if (i >= FLUIDS && node instanceof Roboport p) return port(p, i);
            return switch (i) {
                case PROGRESS -> node instanceof ferroworks.core.node.RocketSilo s ? s.progress() : node instanceof Battery b && b.capacity() > 0 ? (int) (b.charge() * 1000 / b.capacity()) : node instanceof Crafter c ? c.progress() : node instanceof Lab l ? l.left()
                        : node instanceof Cooler c && c.most() > 0 ? (int) (c.cooled() * 1000 / c.most()) : 0;
                case FUEL -> node instanceof Machine m && m.burner != null && m.burner.energyMax > 0
                        ? (int) (m.burner.energy * 1000 / m.burner.energyMax) : 0;
                case STATUS -> Reason.of(factory, node).why().ordinal();
                case ABOUT -> Reason.of(factory, node).what();
                case RECIPE -> node instanceof Crafter c ? recipeIndex(c.recipe()) + 1 : 0;
                case LIMIT -> node instanceof ferroworks.core.node.RocketSilo s ? (s.autoLaunch() ? 1 : 0) | (s.ready() ? 2 : 0) | (s.launching() ? 4 : 0) | (s.hasSatellite() ? 8 : 0)
                        | (s.body().hasPort(false) ? 16 : 0) | (s.body().hasPort(true) ? 32 : 0) | (s.count(ferroworks.core.node.RocketSilo.OUTPUT) + ferroworks.core.node.RocketSilo.SCIENCE > ferroworks.core.node.RocketSilo.OUTPUT_LIMIT ? 64 : 0)
                        : node instanceof Chest c ? c.limit : 0;
                case LARGE, RATE, USES, STRENGTH, LEFT -> (int) (Math.min(wide(i), MOST) >> 15);
                case LARGE + 1, RATE + 1, USES + 1, STRENGTH + 1, LEFT + 1 -> (int) (Math.min(wide(i - 1), MOST) & 0x7FFF);
                case WHAT -> what();
                case CARD_SLOTS -> node instanceof Machine m ? m.cardSlots() : 0;
                case BEACONS -> node instanceof Beacon b ? b.machines().size() : node instanceof Machine m ? m.beacons() : 0;
                case SPEED -> node instanceof Beacon b ? 1000 + b.gives(Card::speed) : node instanceof Machine m ? m.cardSpeed() : 0;
                case POWER -> node instanceof Beacon b ? 1000 + b.gives(Card::power) : node instanceof Machine m ? m.cardPower() : 0;
                case POLLUTION -> node instanceof Machine m ? m.cardPollution() : 0;
                case EXTRA -> node instanceof Machine m ? m.cardExtra() : 0;
                case CURRENT -> node instanceof Battery b && b.rate() > 0 ? (int) (b.moved * 1000 / b.rate()) : 0;
                case DEGREES -> node instanceof Reactor r ? r.degrees() : node instanceof Exchanger e ? e.degrees() : 0;
                case RODS -> node instanceof Reactor r ? r.rods() : 0;
                case MODE -> node instanceof Reactor r ? r.mode() : 0;
                case BURNING -> node instanceof Reactor r ? r.burning() : 0;
                case TRIPPED -> node instanceof Reactor r && r.tripped() ? 1 : 0;
                default -> i < CARDS ? body(i) : i < FLUIDS ? cards(i - CARDS) : fluid((i - FLUIDS) / 2, (i - FLUIDS) % 2 == 0);
            };
        }

        /** Thousandths of its demand that the grid of an electric machine meets, or -1 for anything else. */
        private int grid() {
            if (!(node instanceof Machine m) || !m.needsElectricity()) return -1;
            if (m.net == null) return 0;
            return (int) Math.min(1000, Math.max(0, m.net.satisfaction) * 1000L / Machine.FULL);
        }

        private static final long MOST = (1L << 30) - 1;

        private long wide(int which) {
            return switch (which) {
                case RATE -> node instanceof Machine m ? m.rate(factory) / 100 : 0;
                case USES -> node instanceof Machine m ? m.watts() / 100 : 0;
                case STRENGTH -> node instanceof Crafter c ? c.speed() : 0;
                case LEFT -> node instanceof Drill d ? d.left(factory) : node instanceof Pumpjack p ? p.yield(factory) / Pumpjack.PER_PERCENT
                        : proto.kind() == Kind.TANK ? segment().capacity / FluidNode.UNIT : 0;
                default -> large();
            };
        }

        private int what() {
            int item = node instanceof Drill d ? d.ore() : node instanceof Inserter i ? i.filter() : node instanceof LogisticChest c ? c.filter() : 0;
            return item == 0 ? 0 : BuiltInRegistries.ITEM.getId(Content.item(factory.catalog, item));
        }

        /** Of a tank: all that is joined to it. */
        private Segment segment() {
            factory.segments();
            return node.boxes()[0].segment;
        }

        private long large() {
            if (proto.kind() == Kind.TANK) return segment().amount / FluidNode.UNIT;
            return switch (node) {
                case Vat v -> v.amount() / FluidNode.UNIT;
                case Turbine t -> t.output * 20 / 1000;
                case Battery b -> b.charge() / 1000;
                case Reactor r -> r.made() * 20 / 1000;
                case ferroworks.core.node.RocketSilo s -> s.launched();
                case Cooler c -> c.cooled() * 20 / FluidNode.UNIT;
                default -> 0;
            };
        }

        private int body(int i) {
            // A single accumulator is worth one.
            if (i == UNITS && proto.kind() == Kind.BATTERY && proto.shape() == null) return 1;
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
                // A tank takes any fluid, so its gauge shows the one that is in it. Even a little can be seen.
                if (proto.kind() == Kind.TANK) return which ? number(box.fluid()) : box.amount() == 0 ? 0 : (int) Math.max(1, box.segment.amount * 1000 / box.segment.capacity);
                // A flamethrower turret takes any of three oils.
                if (node instanceof ferroworks.core.node.FlameTurret) return which ? number(box.segment.fluid) : (int) (box.segment.amount * 1000 / box.segment.capacity);
                return which ? number(box.only()) : (int) (box.segment.amount * 1000 / box.segment.capacity);
            }
            boolean gives = gauge >= gauges.in;
            int fluid = 0;
            Catalog names = factory.catalog;
            if (node instanceof Turbine t) {
                fluid = gives ? names.fluids.id("used_steam") : t.steam();
            } else if (node instanceof Boiler || node instanceof Exchanger) {
                fluid = names.fluids.id(!gives ? "water" : node instanceof Boiler ? "steam" : "hot_steam");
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
            return numbers();
        }
    }

    /** The units in a tank, the kilowatts that a turbine or reactor makes, the units of steam that a tower cools, or the kilojoules in a battery. */
    public int largeNumber() {
        return number(LARGE);
    }

    /** One of the numbers that are sent in two halves. */
    public int number(int which) {
        return (data.get(which) << 15) + data.get(which + 1);
    }

    /** What the machine is doing, or what keeps it from working. */
    public Reason reason() {
        return Reason.values()[data.get(STATUS)];
    }

    public Component status() {
        return reason().text(data.get(ABOUT) & 0xFFFF);
    }

    /** The item that a logistic chest asks for in this place, or air. */
    public Item wants(int i) {
        return BuiltInRegistries.ITEM.byId(data.get(WANTS + i) & 0xFFFF);
    }

    /** The item that the window tells about, or air. */
    public Item what() {
        return BuiltInRegistries.ITEM.byId(data.get(WHAT) & 0xFFFF);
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
        return Bodies.fault(proto, pos.asLong(), fault(), Shape.Cell.values()[data.get(FAULT_CELL)], at.asLong(), data.get(MISSING));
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
            super(new SimpleContainer(1), 0, width + 6, CARD_Y);
        }

        private int room() {
            return node instanceof Machine m ? m.cardSlots() - m.cards.total() : data.get(CARD_SLOTS) - cards();
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            return s.getItem() instanceof CardItem c && proto.takes(c.card) && s.isComponentsPatchEmpty() && room() > 0;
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

    /** Buttons of a rocket silo: launch the finished rocket, and switch launching by itself with a satellite on or off. */
    public static final int LAUNCH_BUTTON = SIZE_BUTTON + 400, AUTO_LAUNCH_BUTTON = LAUNCH_BUTTON + 1;

    public static int emptyButton() {
        return EMPTY_BUTTON;
    }

    /** Makes an inserter move, or robots bring, only this item. Air stands for anything. */
    public static int filterButton(Item item) {
        return FILTER_BUTTON + BuiltInRegistries.ITEM.getId(item);
    }

    /** Asks for this item, one stack of it if the chest did not ask for it before. Air clears the place. */
    public static int requestButton(int place, Item item) {
        return REQUEST_BUTTON + (place << ITEM_BITS) + BuiltInRegistries.ITEM.getId(item);
    }

    public static int amountButton(int place, int amount) {
        return AMOUNT_BUTTON + (place << AMOUNT_BITS) + amount;
    }

    /** @param rule 0 to take from buffer chests, 1 to have other things carried away */
    public static int ruleButton(int rule) {
        return RULE_BUTTON + rule;
    }

    /** One of the buttons of a logistic chest. */
    private boolean order(LogisticChest c, int button) {
        if (button == RULE_BUTTON) {
            c.setFromBuffers(!c.fromBuffers());
        } else if (button == RULE_BUTTON + 1) {
            c.setClears(!c.clears());
        } else if (button < AMOUNT_BUTTON) {
            int place = button - REQUEST_BUTTON >> ITEM_BITS, number = button & (1 << ITEM_BITS) - 1;
            if (place >= LogisticChest.REQUESTS || number >= BuiltInRegistries.ITEM.size()) return false;
            Item item = BuiltInRegistries.ITEM.byId(number);
            int id = Content.id(factory.catalog, item);
            if (id == 0 || id != c.wants(place)) c.request(place, id, item.getDefaultMaxStackSize());
        } else {
            int place = button - AMOUNT_BUTTON >> AMOUNT_BITS;
            if (button >= RULE_BUTTON || place >= LogisticChest.REQUESTS || c.wants(place) == 0) return false;
            c.request(place, c.wants(place), button & (1 << AMOUNT_BITS) - 1);
        }
        return true;
    }

    private boolean special(Player player, int button) {
        if (button >= REQUEST_BUTTON) return node instanceof LogisticChest c && c.role.asks() && order(c, button);
        if (button >= FILTER_BUTTON) {
            if (!(node instanceof Filtered i) || button - FILTER_BUTTON >= BuiltInRegistries.ITEM.size()) return false;
            i.setFilter(Content.id(factory.catalog, BuiltInRegistries.ITEM.byId(button - FILTER_BUTTON)));
            return true;
        }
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
    /** Actions of {@link ferroworks.mod.net.Packets.CircuitEdit}. */
    public static final int C_ON = 0, C_SLOT_SIGNAL = 1, C_SLOT_ADD = 2, C_LEFT = 3, C_RIGHT = 4, C_OUT = 5, C_OP = 6, C_RIGHT_CONST = 7,
            C_CONST_ADD = 8, C_COPY = 9, C_CONDITION = 10, C_COND_LEFT = 11, C_COND_RIGHT = 12, C_COND_CMP = 13, C_COND_ADD = 14, C_COND_CONST = 15,
            C_SLOT_SET = 16, C_CONST_SET = 17, C_COND_SET = 18;

    /** Changes a circuit setting of the machine whose window this is. */
    public void circuitEdit(Player player, ferroworks.mod.net.Packets.CircuitEdit e) {
        if (node == null || factory == null || e.pos() != node.pos || !stillValid(player)) return;
        Circuits circuits = factory.circuits;
        Circuits.Setup s = circuits.setup(node.pos);
        String signal = e.signal().length() > 200 ? "" : e.signal();
        int i = e.index();
        switch (e.action()) {
            case C_ON -> s.on = !s.on;
            case C_SLOT_SIGNAL -> { if (i >= 0 && i < Circuits.Setup.SLOTS) s.signals[i] = signal; }
            case C_SLOT_ADD -> { if (i >= 0 && i < Circuits.Setup.SLOTS) s.counts[i] += e.value(); }
            case C_SLOT_SET -> { if (i >= 0 && i < Circuits.Setup.SLOTS) s.counts[i] = e.value(); }
            case C_LEFT -> s.left = signal;
            case C_RIGHT -> {
                s.right = signal;
                s.rightConst = signal.isEmpty();
            }
            case C_OUT -> s.out = signal;
            case C_OP -> {
                int n = node instanceof Combinator c && c.kind().equals(Combinator.DECIDER) ? Circuits.Setup.CMPS.length : Circuits.Setup.OPS.length;
                s.op = Math.floorMod(s.op + e.value(), n);
            }
            case C_RIGHT_CONST -> s.rightConst = !s.rightConst;
            case C_CONST_ADD -> s.constant += e.value();
            case C_CONST_SET -> s.constant = e.value();
            case C_COPY -> s.copy = !s.copy;
            case C_CONDITION -> { if (Circuits.controlled(node)) s.condition = !s.condition; }
            case C_COND_LEFT -> { if (Circuits.controlled(node)) s.condLeft = signal; }
            case C_COND_RIGHT -> {
                if (!Circuits.controlled(node)) return;
                s.condRight = signal;
                s.condRightConst = signal.isEmpty();
            }
            case C_COND_CMP -> { if (Circuits.controlled(node)) s.cmp = Math.floorMod(s.cmp + e.value(), Circuits.Setup.CMPS.length); }
            case C_COND_ADD -> { if (Circuits.controlled(node)) s.condConstant += e.value(); }
            case C_COND_CONST -> s.condRightConst = !s.condRightConst;
            case C_COND_SET -> { if (Circuits.controlled(node)) s.condConstant = e.value(); }
            default -> {
                return;
            }
        }
        circuits.touch();
        node.changed();
    }

    /** The circuit state of this machine for its window. */
    public ferroworks.mod.net.Packets.CircuitState circuitState() {
        Circuits circuits = factory.circuits;
        Map<String, Integer> in = circuits.input(node.pos, Circuits.IN);
        Map<String, Integer> out = node instanceof Combinator c ? circuits.output(c) : Map.of();
        Circuits.Setup s = circuits.setting(node.pos);
        return new ferroworks.mod.net.Packets.CircuitState(node.pos, s == null ? "" : s.text(), circuits.colors(node.pos), circuits.enabled(node),
                List.copyOf(in.keySet()), in.values().stream().mapToInt(Integer::intValue).toArray(),
                List.copyOf(out.keySet()), out.values().stream().mapToInt(Integer::intValue).toArray());
    }

    public boolean showsCircuits() {
        return proto.kind() == Kind.COMBINATOR || proto.kind() == Kind.CHEST || proto.kind() == Kind.TANK || proto.kind() == Kind.BATTERY
                || proto.kind() == Kind.INSERTER || proto.kind() == Kind.PUMP || proto.kind() == Kind.MOVER || proto.kind() == Kind.CRAFTER
                || proto.kind() == Kind.FURNACE || proto.kind() == Kind.DRILL;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        // The silo buttons are above SIZE_BUTTON too, so they have to be handled before the size buttons.
        if (node instanceof ferroworks.core.node.RocketSilo s && (button == LAUNCH_BUTTON || button == AUTO_LAUNCH_BUTTON)) {
            if (button == LAUNCH_BUTTON) s.launch();
            else s.setAutoLaunch(!s.autoLaunch());
            return true;
        }
        if (button >= SIZE_BUTTON) return special(player, button);
        if (node instanceof ferroworks.core.node.RocketSilo s && (button == LAUNCH_BUTTON || button == AUTO_LAUNCH_BUTTON)) {
            if (button == LAUNCH_BUTTON) s.launch();
            else s.setAutoLaunch(!s.autoLaunch());
            return true;
        }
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
            if (proto.kind() == Kind.ROBOPORT) return slot < Roboport.ROBOTS ? s.getItem() instanceof RobotItem : s.is(Content.REPAIR_KIT);
            if (proto.kind() == Kind.LAB) return s.is(Content.PACKS.get(slot));
            if (proto.kind() == Kind.ROCKET_SILO) return slot < SILO_ITEMS.length && s.is(BuiltInRegistries.ITEM.get(ferroworks.mod.Ferroworks.id(SILO_ITEMS[slot])));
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
