package ferroworks.mod.client;

import ferroworks.core.Dir;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Research;
import ferroworks.core.Shape;
import ferroworks.core.node.Body;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.Reason;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.Technology;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The screen of any machine or chest, drawn from plain rectangles because its size depends on the machine: dark steel panels, recessed slots, a power gauge and a diagram of the sides. */
public final class NodeScreen extends AbstractContainerScreen<NodeMenu> {
    private static final int PANEL = 0xFF2E343A, LIGHT = 0xFF6A747E, DARK = 0xFF0D0F11, SLOT = 0xFF1B1F23;
    static final int INK = 0xE4E8EC;

    /** Width of the list of upgrades next to the window, and of the tab that opens it. */
    private static final int SIDE = 124, TAB = 22;
    static final int GOOD = 0xFF7DDC84, WAITS = 0xFFF0B030, BAD = 0xFFFF7A72, FAINT = 0xA7B0B8, PALE = 0x8A939B;

    /** Whether the player wants to see the upgrades. It stays that way for the next machine. */
    private static boolean open;

    /** Whether the player wants to see the circuit network. Only one of the two lists is open at a time, because both need the same room. */
    private static boolean wires;

    /** Only for machines with recipes to choose from. */
    private RecipeList list;
    /** Only for chests that robots use. */
    private RobotPanel robots;
    private CircuitPanel circuits;
    /** Only above long lists. */
    private EditBox search;

    NodeScreen(NodeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = menu.width;
        imageHeight = menu.top + 82;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        int gauge = gaugeAt(mouseX, mouseY);
        if (gauge >= 0) g.renderComponentTooltip(font, describeGauge(gauge), mouseX, mouseY);
        if (energyAt(mouseX, mouseY)) g.renderComponentTooltip(font, describeEnergy(), mouseX, mouseY);
        Dir face = faceAt(mouseX, mouseY);
        if (face != null) g.renderComponentTooltip(font, describeFace(face), mouseX, mouseY);
        List<Component> more = new ArrayList<>();
        describeSize(more, mouseX, mouseY);
        describeRods(more, mouseX, mouseY);
        describeCards(more, mouseX, mouseY);
        describeCircuits(more, mouseX, mouseY);
        describeState(more, mouseX, mouseY);
        if (list != null) list.describe(more, mouseX, mouseY);
        if (robots != null) robots.describe(more, mouseX, mouseY);
        describePort(more, mouseX, mouseY);
        describeSilo(more, mouseX, mouseY);
        if (wellAt(mouseX, mouseY)) {
            for (String line : new String[] {"help", "clear"}) more.add(Component.translatable("message.ferroworks.moves." + line).withStyle(ChatFormatting.GRAY));
        }
        if (!more.isEmpty()) g.renderComponentTooltip(font, more, mouseX, mouseY);
    }

    @Override
    protected void init() {
        super.init();
        menu.cardsShown = (open || isBeacon()) && menu.proto.slots() > 0;
        if (menu.showsCircuits() && circuits == null) circuits = new CircuitPanel(menu, font);
        // What stands beside the window must fit on the screen, too.
        int beside = besideWidth();
        if (circuits != null) beside = circuitsShown() ? beside + 2 + CircuitPanel.W : Math.max(beside, TAB);
        if (beside > 0) leftPos = Math.max(2, Math.min(leftPos, width - imageWidth - beside - 4));
        // On a very narrow screen it lies over what else is there until it is closed again.
        if (circuits != null) circuits.place(Math.min(leftPos + imageWidth + besideWidth() + 2, width - CircuitPanel.W - 2), topPos + 2);
        if (menu.role() != null) {
            if (robots == null) robots = new RobotPanel(menu, font, this::press);
            EditBox amount = robots.place(leftPos + imageWidth, topPos + 2);
            if (amount != null) addRenderableWidget(amount);
        }
        if (menu.proto.kind() == Kind.CRAFTER) {
            if (list == null) list = new RecipeList(menu, font);
            list.place(leftPos, topPos);
        }
        if (menu.tabs) {
            search = new EditBox(font, leftPos + 151, topPos + menu.listY - 20, 55, 14, Component.translatable("message.ferroworks.recipes.search"));
            search.setHint(Component.translatable("message.ferroworks.recipes.search").withStyle(ChatFormatting.DARK_GRAY));
            search.setValue(list.words);
            search.setResponder(list::search);
            addRenderableWidget(search);
        }
        if (menu.proto.kind() != Kind.LAB) return;
        addRenderableWidget(Button.builder(Component.translatable("message.ferroworks.research.title"), b -> {
            onClose();
            minecraft.setScreen(new ResearchScreen());
        }).bounds(leftPos + LAB_X, topPos + 50, LAB_W, 18).build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        // Research may have ended.
        if (list != null) list.update();
        if (robots != null) robots.update();
    }

    @Override
    public void removed() {
        if (robots != null) robots.commit();
        super.removed();
    }

    /** Where a lab shows what is being researched. */
    private static final int LAB_X = 106, LAB_W = 86;

    /** A beacon is all about its cards, so they are always shown. */
    private boolean isBeacon() {
        return menu.proto.kind() == Kind.BEACON;
    }

    // ---- Fluids ----

    /** A large tank, which can be emptied here, or a single one. */
    private boolean isTank() {
        return menu.proto.shape() == Shape.TANK || menu.proto.kind() == Kind.TANK;
    }

    /** A single accumulator or a battery bank. */
    private boolean isBattery() {
        return menu.proto.kind() == Kind.BATTERY;
    }

    /** Machines that only turn one fluid into another or into power. They have a wide bar between two gauges. */
    private boolean isWide() {
        Shape s = menu.proto.shape();
        return s == Shape.TURBINE || s == Shape.COOLER || s == Shape.ENGINE || s == Shape.EXCHANGER;
    }

    /** Where the gauge of a fluid box is. Those for what goes in are left of the arrow, the others right of it. */
    private int gaugeX(int box) {
        int in = menu.gauges.in();
        if (isTank()) return 8;
        if (menu.proto.shape() == Shape.REACTOR) return 142 + 14 * box;
        if (isWide()) return box < in ? 44 : 156;
        if (menu.proto.kind() == Kind.BOILER) return box < in ? 8 : 156;
        if (box < in) return menu.barX - NodeMenu.GAUGE * (in - box);
        return menu.barX + NodeMenu.BAR + 4 + menu.layout.out() * 18 + 2 + NodeMenu.GAUGE * (box - in);
    }

    private int gaugeY() {
        return menu.proto.kind() == Kind.CRAFTER ? 18 : 19;
    }

    private int gaugeWidth() {
        return isTank() ? 160 : 12;
    }

    private int gaugeHeight() {
        if (menu.proto.kind() == Kind.BOILER) return 48;
        if (isTank()) return 29;
        return isWide() ? 34 : menu.proto.shape() == Shape.REACTOR ? 52 : 16;
    }

    private int gaugeAt(double mouseX, double mouseY) {
        for (int i = 0; i < menu.gauges.size(); i++) {
            double x = mouseX - leftPos - gaugeX(i), y = mouseY - topPos - gaugeY();
            if (x >= 0 && x < gaugeWidth() && y >= 0 && y < gaugeHeight()) return i;
        }
        return -1;
    }

    private List<Component> describeGauge(int box) {
        int fluid = menu.data.get(NodeMenu.FLUIDS + box * 2), in = menu.gauges.in();
        List<Component> lines = new ArrayList<>();
        lines.add(fluid == 0 ? isTank() || menu.proto.kind() == Kind.TURRET ? MachineRecipe.Fluid.title("none") : Component.translatable("message.ferroworks.gauge.unused")
                : Component.translatable("message.ferroworks.gauge", MachineRecipe.Fluid.title(Content.FLUIDS.get(fluid - 1)), menu.data.get(NodeMenu.FLUIDS + box * 2 + 1) / 10));
        if (menu.proto.shape() != null) {
            if (!isTank()) lines.add(Component.translatable("message.ferroworks.gauge." + (box < in ? "in" : "out") + "_block").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        if (menu.proto.kind() == Kind.BOILER) {
            lines.add(Component.translatable("message.ferroworks.gauge.boiler_" + (box < in ? "in" : "out")).withStyle(ChatFormatting.GRAY));
            return lines;
        }
        if (isTank() || menu.proto.kind() == Kind.TURRET) {
            lines.add(Component.translatable("message.ferroworks.gauge." + (isTank() ? "tank" : "oil")).withStyle(ChatFormatting.GRAY));
            return lines;
        }
        Dir side = box < in ? menu.proto.ports().in().get(box) : menu.proto.ports().out().get(box - in);
        lines.add(Component.translatable("message.ferroworks.gauge." + (box < in ? "in" : "out"),
                Component.translatable("message.ferroworks.side." + side.name().toLowerCase(Locale.ROOT))).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private void gauge(GuiGraphics g, int box) {
        int x = leftPos + gaugeX(box), y = topPos + gaugeY(), fluid = menu.data.get(NodeMenu.FLUIDS + box * 2), w = gaugeWidth(), high = gaugeHeight();
        g.fill(x, y, x + w, y + high, 0xFF0D0F11);
        g.fill(x + 1, y + 1, x + w - 1, y + high - 1, fluid == 0 && !isTank() ? 0xFF262B30 : SLOT);
        if (fluid != 0) {
            int amount = menu.data.get(NodeMenu.FLUIDS + box * 2 + 1), h = amount == 0 ? 0 : Mth.clamp(amount * (high - 2) / 1000, 1, high - 2);
            // The picture repeats in a large gauge.
            g.blit(FluidIcons.texture(Content.FLUIDS.get(fluid - 1), "fill"), x + 1, y + high - 1 - h, 0, 16 - h % 16, w - 2, h, 16, 16);
        }
        // Marks at every quarter, and a lit edge along the bottom and right.
        if (high >= 16) for (int q = 1; q < 4; q++) {
            int at = y + high - 1 - (high - 2) * q / 4;
            g.fill(x + w - 4, at, x + w - 1, at + 1, 0x90E4E8EC);
        }
        g.fill(x + 1, y + high - 1, x + w, y + high, 0xFF4C555E);
        g.fill(x + w - 1, y + 1, x + w, y + high, 0xFF4C555E);
    }

    // ---- Size of a big machine ----

    private int stripY() {
        return menu.top - (menu.proto.kind() == Kind.CRAFTER ? 0 : 12) - NodeMenu.STRIP;
    }

    /** Where the number of one direction is. A button is on each side of it when the player can choose it. */
    private static int axisX(int axis) {
        return 36 + axis * 46;
    }

    private static int number(Shape.Size s, int axis) {
        return axis == 0 ? s.width() : axis == 1 ? s.height() : s.depth();
    }

    private boolean canChoose(int axis) {
        Shape s = menu.proto.shape();
        // A turbine is round, so its height follows its width.
        return number(s.least, axis) != number(s.most, axis) && !(s == Shape.TURBINE && axis == 1) && !(s.square() && axis == 2);
    }

    /** The button of a size under the mouse: twice the direction, and one more for the larger size. -1 for none. */
    private int sizeAt(double mouseX, double mouseY) {
        if (menu.proto.shape() == null) return -1;
        double x = mouseX - leftPos, y = mouseY - topPos - stripY();
        if (y < 0 || y >= 11) return -1;
        for (int axis = 0; axis < 3; axis++) {
            if (!canChoose(axis)) continue;
            if (x >= axisX(axis) && x < axisX(axis) + 11) return axis * 2;
            if (x >= axisX(axis) + 27 && x < axisX(axis) + 38) return axis * 2 + 1;
        }
        return -1;
    }

    private void describeSize(List<Component> to, double mouseX, double mouseY) {
        int at = sizeAt(mouseX, mouseY);
        if (at >= 0) {
            Shape s = menu.proto.shape();
            to.add(Component.translatable("message.ferroworks.size." + "width height depth".split(" ")[at / 2], number(s.least, at / 2), number(s.most, at / 2)));
            to.add(Component.translatable("message.ferroworks.size.fast").withStyle(ChatFormatting.GRAY));
        }
        double x = mouseX - leftPos, y = mouseY - topPos;
        if (menu.proto.shape() != null && menu.fault() != Body.Fault.NONE && x >= 8 && x < imageWidth - 8 && y >= stripY() + 14 && y < menu.top - 1) {
            Map<Item, Integer> needed = Blueprint.needed(minecraft.level, menu.pos);
            if (!needed.isEmpty()) to.add(Component.translatable("message.ferroworks.big.needed"));
            needed.forEach((item, n) -> to.add(Component.literal(n + " × ").append(item.getDescription()).withStyle(ChatFormatting.GRAY)));
            if (!needed.isEmpty()) to.add(Component.translatable("message.ferroworks.big.blueprint").withStyle(ChatFormatting.BLUE));
        }
        if (emptyAt(mouseX, mouseY)) to.add(Component.translatable("message.ferroworks.pour.help"));
    }

    static void button(GuiGraphics g, int x, int y, int w, int h, boolean lit) {
        g.fill(x, y, x + w, y + h, 0xFF0D0F11);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, lit ? 0xFF6E7A86 : 0xFF454E57);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, lit ? 0xFF8E9AA6 : 0xFF5A646E);
    }

    private static void sign(GuiGraphics g, int x, int y, boolean plus, int color) {
        g.fill(x + 3, y + 5, x + 8, y + 6, color);
        if (plus) g.fill(x + 5, y + 3, x + 6, y + 8, color);
    }

    private void sizeButtons(GuiGraphics g, int mouseX, int mouseY) {
        int under = sizeAt(mouseX, mouseY), y = topPos + stripY();
        for (int axis = 0; axis < 3; axis++) {
            if (!canChoose(axis)) continue;
            for (int i = 0; i < 2; i++) {
                int x = leftPos + axisX(axis) + 27 * i;
                button(g, x, y, 11, 11, under == axis * 2 + i);
                sign(g, x, y, i == 1, 0xFFE4E8EC);
            }
        }
    }

    /** What the machine is worth and needs, or what keeps it from working. */
    private void sizeText(GuiGraphics g) {
        Shape shape = menu.proto.shape();
        Shape.Size size = menu.size();
        int y = stripY();
        g.drawString(font, Component.translatable("message.ferroworks.size"), 8, y + 2, INK, false);
        for (int axis = 0; axis < 3; axis++) {
            String n = String.valueOf(number(size, axis));
            g.drawString(font, n, axisX(axis) + 19 - font.width(n) / 2, y + 2, INK, false);
            if (axis > 0) g.drawString(font, "×", axisX(axis) - 7, y + 2, INK, false);
        }
        int units = menu.data.get(NodeMenu.UNITS);
        List<Component> lines = new ArrayList<>();
        if (menu.fault() != Body.Fault.NONE) {
            lines.add(menu.faultText().copy().withColor(BAD & 0xFFFFFF));
        } else {
            // The next line says the same for these two.
            if (shape != Shape.REACTOR && shape != Shape.COOLER) lines.add(Bodies.worth(menu.proto, hotSteam() ? units * 97 / 30 : units));
            long watts = menu.proto.watts() * (long) units;
            if (shape == Shape.REACTOR) lines.add(Component.translatable("message.ferroworks.power.heat", power(menu.largeNumber() * 1000L), power(watts)));
            else if (shape == Shape.COOLER) lines.add(Component.translatable("message.ferroworks.cools", String.format(Locale.ROOT, "%,d", menu.largeNumber()),
                    String.format(Locale.ROOT, "%,d", units * menu.proto.speed())));
            else if (shape == Shape.EXCHANGER) lines.add(Component.translatable("message.ferroworks.power.passes", power(watts)));
            else if (shape == Shape.TURBINE || shape == Shape.ENGINE) lines.add(Component.translatable("message.ferroworks.power.makes", power(menu.largeNumber() * 1000L), power(hotSteam() ? watts * 97 / 30 : watts)));
            else if (shape == Shape.BANK) lines.add(flow());
            else if (shape == Shape.BOILER || shape == Shape.STUDY) lines.add(Component.translatable("message.ferroworks.power.uses", power(menu.number(NodeMenu.USES) * 100L)));
            // Those with recipes show it with a lamp, see stateArea.
            if (list == null) lines.add(menu.status().copy().withColor(color(menu.reason()) & 0xFFFFFF));
        }
        y += 14;
        for (Component line : lines) {
            for (FormattedCharSequence part : font.split(line, imageWidth - 14)) {
                if (y + 9 > menu.top - 1) return;
                g.drawString(font, part, 8, y, INK, false);
                y += 10;
            }
        }
    }

    /** What goes into or out of batteries, and how much could. */
    private Component flow() {
        long watts = menu.proto.watts() * (long) menu.data.get(NodeMenu.UNITS);
        int now = menu.data.get(NodeMenu.CURRENT);
        String key = now > 0 ? "power.charges" : now < 0 ? "power.gives" : "power.rests";
        return Component.translatable("message.ferroworks." + key, power(watts * Math.abs(now) / 1000), power(watts));
    }

    private static String energy(long kilojoules) {
        return String.format(Locale.ROOT, "%,.1f", kilojoules / 1000.0);
    }

    static String power(long watts) {
        return watts >= 1_000_000 ? String.format(Locale.ROOT, "%.1f MW", watts / 1e6) : String.format(Locale.ROOT, "%d kW", watts / 1000);
    }

    // ---- What it does ----

    private static int color(Reason why) {
        return switch (why.mood) {
            case GOOD -> GOOD;
            case WAITS -> WAITS;
            case STUCK -> BAD;
        };
    }

    /**
     * Where the state is written: at the top right of machines with recipes, or below their size if they are big, otherwise
     * above the inventory. Null for chests and tanks, which do nothing, and for big machines that tell it with their size.
     */
    private Rect2i stateArea() {
        if (list != null && menu.proto.shape() != null) {
            // What is missing takes this place.
            return menu.fault() == Body.Fault.NONE ? new Rect2i(8, stripY() + 21, imageWidth - 16, 21) : null;
        }
        if (list != null) {
            int from = 8 + font.width(title) + 10;
            return new Rect2i(from, 4, imageWidth - 8 - from, 11);
        }
        return menu.proto.shape() != null || menu.proto.kind() == Kind.CHEST || isTank() ? null : new Rect2i(8, menu.top - 24, imageWidth - 16, 22);
    }

    private void describeState(List<Component> to, double mouseX, double mouseY) {
        Rect2i at = stateArea();
        if (at == null || !at.contains((int) mouseX - leftPos, (int) mouseY - topPos)) return;
        to.add(menu.status().copy().withStyle(menu.reason().mood.color));
        Component help = isPort() && trouble() != null ? trouble() : menu.reason().help();
        if (help != null) to.add(help.copy().withStyle(ChatFormatting.GRAY));
    }

    private String fit(Component text, int room) {
        String s = text.getString();
        return font.width(s) <= room ? s : font.plainSubstrByWidth(s, room - font.width("…")) + "…";
    }

    /** A lamp, the state and what to do about it. */
    private void state(GuiGraphics g) {
        Rect2i at = stateArea();
        if (at == null) return;
        int color = color(menu.reason()), x = at.getX(), y = at.getY() + 2;
        boolean besideTitle = list != null && menu.proto.shape() == null;
        String text = fit(menu.status(), at.getWidth() - 10);
        if (besideTitle) x = at.getX() + at.getWidth() - font.width(text) - 10;
        int lamp = menu.reason().mood == Reason.Mood.GOOD ? 0xFF55D05A : menu.reason().mood == Reason.Mood.WAITS ? 0xFFF0B030 : 0xFFE53935;
        g.fill(x - 1, y - 1, x + 8, y + 8, 0x50000000 | lamp & 0xFFFFFF);
        g.fill(x, y, x + 7, y + 7, 0xFF0D0F11);
        g.fill(x + 1, y + 1, x + 6, y + 6, lamp);
        g.fill(x + 2, y + 2, x + 3, y + 3, 0xC0FFFFFF);
        g.drawString(font, text, x + 10, y, color, false);
        Component help = isPort() && trouble() != null ? trouble() : menu.reason().help();
        if (!besideTitle && help != null) g.drawString(font, fit(help, at.getWidth()), x, y + 11, FAINT, false);
    }

    /** Tenths of an item per minute in words, such as 7.5 or 1,200. */
    static String amount(long tenths) {
        return tenths >= 1000 || tenths % 10 == 0 ? String.format(Locale.ROOT, "%,d", Math.round(tenths / 10.0)) : String.format(Locale.ROOT, "%.1f", tenths / 10.0);
    }

    private Component rate(int room) {
        String n = amount(menu.number(NodeMenu.RATE));
        Component full = Component.translatable("message.ferroworks.per_minute", n);
        return font.width(full) <= room ? full : Component.translatable("message.ferroworks.per_minute.short", n);
    }

    private Component uses() {
        return Component.translatable("message.ferroworks.uses", power(menu.number(NodeMenu.USES) * 100L));
    }

    /** How much a machine makes and uses, and how much of each ingredient it needs. */
    private void numbers(GuiGraphics g) {
        boolean makes = menu.number(NodeMenu.RATE) > 0;
        if (menu.proto.shape() != null && list == null && menu.proto.kind() != Kind.FURNACE) return;
        if (menu.proto.kind() == Kind.TURRET) {
            g.drawString(font, Component.translatable("message.ferroworks.reaches", menu.proto.reach()), menu.sideX, 27, FAINT, false);
            return;
        }
        if (list == null) {
            int y = menu.layout.out() > 0 ? 40 : 32, x = menu.proto.kind() == Kind.LAB ? 8 : menu.sideX;
            if (menu.proto.kind() == Kind.LAB) y = 54;
            if (makes) g.drawString(font, rate(imageWidth - x - 8), x, y, INK, false);
            if (menu.number(NodeMenu.USES) > 0) g.drawString(font, uses(), x, y + (menu.layout.out() > 0 ? 10 : 0), FAINT, false);
            return;
        }
        int room = imageWidth - 6 - menu.sideX;
        if (makes) g.drawString(font, rate(room), menu.sideX, 19, INK, false);
        if (menu.number(NodeMenu.USES) > 0) {
            Component uses = uses();
            g.drawString(font, font.width(uses) <= room ? uses : Component.literal(power(menu.number(NodeMenu.USES) * 100L)), menu.sideX, 29, FAINT, false);
        }
        MachineRecipe r = menu.recipe();
        if (r == null) return;
        int n = Math.min(menu.layout.in(), r.ingredients().size());
        for (int i = 0; i < n; i++) {
            int count = r.ingredients().get(i).count();
            boolean lacks = menu.slots.get(i).getItem().getCount() < count && menu.reason() != Reason.WORKING && menu.reason() != Reason.LOW_POWER;
            Component text = n == 1 ? Component.translatable("message.ferroworks.needs_each", count) : Component.literal("×" + count);
            g.drawString(font, text, n == 1 ? 8 : 16 + i * 18 - font.width(text) / 2, 38, lacks ? BAD & 0xFFFFFF : FAINT, false);
        }
    }

    /** Seconds in words. */
    static String duration(long seconds) {
        long minutes = seconds / 60, hours = minutes / 60;
        return seconds < 60 ? seconds + " s" : hours == 0 ? minutes + " min" : hours < 100 ? hours + " h " + minutes % 60 + " min" : String.format(Locale.ROOT, "%,d h", hours);
    }

    // ---- Machines that tell about one item ----

    /** The large slot that shows the ore below a drill or the filter of an inserter. */
    private static final int WELL_X = 8, WELL_Y = 21, WELL = 36, TELL_X = 50;

    private boolean wellAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - WELL_X, y = mouseY - topPos - WELL_Y;
        return menu.proto.kind() == Kind.INSERTER && x >= 0 && y >= 0 && x < WELL && y < WELL;
    }

    /** The place where an item becomes the filter of an inserter, or null for other machines. */
    public Rect2i filterArea() {
        return menu.proto.kind() == Kind.INSERTER ? new Rect2i(leftPos + WELL_X, topPos + WELL_Y, WELL, WELL) : null;
    }

    /** Lets an inserter move only this item, or anything if it is air. */
    public void setFilter(Item item) {
        press(NodeMenu.filterButton(item));
    }

    /** Where items can be put in to ask for them, or to store only them. Empty for anything but logistic chests. */
    public List<Rect2i> places() {
        return robots == null ? List.of() : robots.places();
    }

    public void put(int place, Item item) {
        robots.put(place, item);
    }

    // ---- Roboports ----

    private static final int BATTERY_Y = 59, CREW_Y = 67;

    private boolean isPort() {
        return menu.proto.kind() == Kind.ROBOPORT;
    }

    /** What keeps the robots around from doing their work, or null. */
    private Component trouble() {
        if (menu.data.get(NodeMenu.JOBS) > 0 && menu.data.get(NodeMenu.BUILDERS) == 0) return Component.translatable("message.ferroworks.robots.no_builders");
        int lacks = menu.data.get(NodeMenu.LACKS) & 0xFFFF;
        if (lacks != 0) return Component.translatable("message.ferroworks.robots.lacks", BuiltInRegistries.ITEM.byId(lacks).getDescription());
        return menu.data.get(NodeMenu.CROWDED) == 1 ? Component.translatable("message.ferroworks.robots.crowded") : null;
    }

    /** Below the slots of a roboport: its battery and who works around it. */
    private void port(GuiGraphics g) {
        g.drawString(font, Component.translatable("message.ferroworks.robots.robots"), 7, NodeMenu.ROBOTS_Y + 4, INK, false);
        g.drawString(font, Component.translatable("message.ferroworks.robots.kits"), 7, NodeMenu.ROBOTS_Y + 24, INK, false);
        int y = CREW_Y;
        for (String line : new String[] {"carriers", "builders", "jobs"}) {
            g.drawString(font, Component.translatable("message.ferroworks.robots." + line), 8, y, INK, false);
            int free = menu.data.get(line.equals("carriers") ? NodeMenu.CARRIERS_FREE : NodeMenu.BUILDERS_FREE), all = menu.data.get(line.equals("carriers") ? NodeMenu.CARRIERS : NodeMenu.BUILDERS);
            Component n = line.equals("jobs") ? Component.literal(String.format(Locale.ROOT, "%,d", menu.data.get(NodeMenu.JOBS))) : Component.translatable("message.ferroworks.robots.free", free, all);
            g.drawString(font, n, imageWidth - 8 - font.width(n), y, FAINT, false);
            y += 9;
        }
    }

    private void describePort(List<Component> to, double mouseX, double mouseY) {
        double x = mouseX - leftPos, y = mouseY - topPos;
        if (!isPort() || x < 8 || x >= imageWidth - 8 || y < BATTERY_Y || y >= CREW_Y + 27) return;
        if (y < CREW_Y) {
            to.add(Component.translatable("message.ferroworks.robots.battery", menu.data.get(NodeMenu.STORED) / 10));
            to.add(Component.translatable("message.ferroworks.robots.charging", menu.data.get(NodeMenu.CHARGES), menu.data.get(NodeMenu.QUEUE)).withStyle(ChatFormatting.GRAY));
        } else {
            to.add(Component.translatable("message.ferroworks.robots.network", menu.data.get(NodeMenu.PORTS), menu.data.get(NodeMenu.CHESTS)));
        }
    }

    private void showItem(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftPos + WELL_X, y = topPos + WELL_Y;
        g.fill(x, y, x + WELL, y + WELL, 0xFF121518);
        g.fill(x + 1, y + 1, x + WELL, y + WELL, 0xFF4C555E);
        g.fill(x + 1, y + 1, x + WELL - 1, y + WELL - 1, wellAt(mouseX, mouseY) ? 0xFF2C333A : SLOT);
        g.pose().pushPose();
        g.pose().translate(x + 2, y + 2, 0);
        g.pose().scale(2, 2, 1);
        if (menu.proto.kind() == Kind.PUMPJACK) g.blit(FluidIcons.texture("crude_oil", "drop"), 0, 0, 0, 0, 16, 16, 16, 16);
        else if (isBeacon()) g.renderItem(Content.MACHINES.get(menu.proto.name()).toStack(), 0, 0);
        else if (menu.what() != Items.AIR) g.renderItem(new ItemStack(menu.what()), 0, 0);
        g.pose().popPose();
    }

    private void tell(GuiGraphics g) {
        List<Component> lines = new ArrayList<>();
        long left = menu.number(NodeMenu.LEFT), rate = menu.number(NodeMenu.RATE);
        int room = (menu.layout.fuel() >= 0 ? 146 : imageWidth - 8) - TELL_X;
        Item what = menu.what();
        switch (menu.proto.kind()) {
            case DRILL -> {
                if (what == Items.AIR) break;
                lines.add(what.getDescription());
                lines.add(Component.translatable("message.ferroworks.left", String.format(Locale.ROOT, "%,d", left)));
                if (rate > 0) lines.add(Component.translatable("message.ferroworks.lasts", duration(left * 600 / rate)));
            }
            case PUMPJACK -> {
                lines.add(MachineRecipe.Fluid.title("crude_oil"));
                lines.add(Component.translatable("message.ferroworks.yield", left));
            }
            case BEACON -> {
                lines.add(shares(menu.data.get(NodeMenu.BEACONS)));
                lines.add(Component.translatable("message.ferroworks.reaches", menu.proto.reach()));
            }
            default -> {
                lines.add(Component.translatable("message.ferroworks.moves." + (what == Items.AIR ? "all" : "only")));
                if (what != Items.AIR) lines.add(what.getDescription());
            }
        }
        int y = 20;
        for (Component line : lines) {
            g.drawString(font, fit(line, room), TELL_X, y, y == 20 ? INK : FAINT, false);
            y += 10;
        }
        y = Math.max(y, 40);
        if (rate > 0) g.drawString(font, rate(room), TELL_X, y, INK, false);
        g.drawString(font, uses(), TELL_X, y + (rate > 0 ? 10 : 0), FAINT, false);
    }

    private static Component shares(int machines) {
        return machines == 1 ? Component.translatable("message.ferroworks.beacon.shares.one") : Component.translatable("message.ferroworks.beacon.shares", machines);
    }

    // ---- Chests ----

    // ---- Rocket silo ----

    private boolean isSilo() {
        return menu.proto.kind() == Kind.ROCKET_SILO;
    }

    /** Flags of a rocket silo, see NodeMenu.LIMIT. */
    private static final int SILO_AUTO = 1, SILO_READY = 2, SILO_LAUNCHING = 4, SILO_SATELLITE = 8, SILO_INPUT = 16, SILO_OUTPUT = 32, SILO_FULL = 64;
    /** Rows of the rocket silo window, from its top. */
    private static final int SILO_LABEL_Y = 20, SILO_TEXT_Y = 53, SILO_BAR_Y = 64, SILO_BUTTON_Y = 74, SILO_BUTTON_H = 14, SILO_GUIDE_Y = 94;
    private static final int SILO_LAUNCH_X = 12, SILO_LAUNCH_W = 52, SILO_AUTO_X = 68, SILO_AUTO_W = 100, SILO_HOLO_W = 56;
    /** The button that shows or hides the hologram. Client side only. */
    private static final int HOLOGRAM_BUTTON = -2;

    private int siloHoloX() {
        return imageWidth - 12 - SILO_HOLO_W;
    }

    private boolean siloFormed() {
        return menu.fault() == Body.Fault.NONE;
    }

    /** The button of a rocket silo under the mouse, or -1. */
    private int siloAt(double mouseX, double mouseY) {
        if (!isSilo()) return -1;
        double x = mouseX - leftPos, y = mouseY - topPos - SILO_BUTTON_Y;
        if (y < 0 || y >= SILO_BUTTON_H) return -1;
        if (x >= SILO_LAUNCH_X && x < SILO_LAUNCH_X + SILO_LAUNCH_W) return NodeMenu.LAUNCH_BUTTON;
        if (x >= SILO_AUTO_X && x < SILO_AUTO_X + SILO_AUTO_W) return NodeMenu.AUTO_LAUNCH_BUTTON;
        if (x >= siloHoloX() && x < siloHoloX() + SILO_HOLO_W) return HOLOGRAM_BUTTON;
        return -1;
    }

    private void siloButton(GuiGraphics g, int x, int y, int w, Component text, boolean lit, int color) {
        button(g, leftPos + x, topPos + y, w, SILO_BUTTON_H, lit);
        g.drawString(font, text, leftPos + x + (w - font.width(text)) / 2, topPos + y + 3, color, false);
    }

    /** A small lamp and a line of the build checklist. */
    private void siloCheck(GuiGraphics g, int y, boolean ok, Component text) {
        int x = leftPos + 12;
        g.fill(x, topPos + y, x + 7, topPos + y + 7, 0xFF0D0F11);
        g.fill(x + 1, topPos + y + 1, x + 6, topPos + y + 6, ok ? 0xFF55D05A : 0xFFE53935);
        // A tick or a cross drawn from pixels, so that it does not depend on the font.
        int mark = ok ? 0xFFB9FFB0 : 0xFFFFC9C4, my = topPos + y;
        if (ok) {
            g.fill(x + 2, my + 3, x + 3, my + 5, mark);
            g.fill(x + 3, my + 4, x + 4, my + 6, mark);
            g.fill(x + 4, my + 2, x + 5, my + 5, mark);
            g.fill(x + 5, my + 1, x + 6, my + 3, mark);
        } else {
            for (int i = 0; i < 4; i++) {
                g.fill(x + 2 + i, my + 2 + i, x + 3 + i, my + 3 + i, mark);
                g.fill(x + 5 - i, my + 2 + i, x + 6 - i, my + 3 + i, mark);
            }
        }
        g.drawString(font, fit(text, imageWidth - 32), x + 12, topPos + y, ok ? INK : 0xFFFFC9C4, false);
    }

    private static Component blockName(String block) {
        return Component.translatable("block.ferroworks." + block);
    }

    /** How many input and output blocks stand in the walls of this silo, counted in the world of this client. */
    private int[] siloPorts() {
        int[] found = new int[2];
        Body body = Bodies.at(minecraft.level, menu.pos);
        if (body == null) {
            int flags = menu.data.get(NodeMenu.LIMIT);
            return new int[] {(flags & SILO_INPUT) != 0 ? 1 : 0, (flags & SILO_OUTPUT) != 0 ? 1 : 0};
        }
        Shape.Size size = body.size();
        for (int y = 0; y < size.height(); y++) for (int z = 0; z < size.depth(); z++) for (int x = 0; x < size.width(); x++) {
            Shape.Cell cell = body.shape.cell(size, x, y, z);
            if (cell != Shape.Cell.WALL && cell != Shape.Cell.EDGE) continue;
            if (minecraft.level.getBlockState(BlockPos.of(body.at(x, y, z))).getBlock() instanceof ferroworks.mod.block.MachineBlock m && m.proto.kind() == Kind.PORT) {
                found[m.proto.name().equals("output_block") ? 1 : 0]++;
            }
        }
        return found;
    }

    /** The badge at the top right: formed, or not yet. */
    private void siloHeader(GuiGraphics g) {
        boolean formed = siloFormed();
        Component badge = Component.translatable(formed ? "message.ferroworks.silo.formed" : "message.ferroworks.silo.incomplete");
        int w = font.width(badge) + 14, x = imageWidth - 8 - w, y = 4;
        int color = formed ? 0xFF55D05A : 0xFFF0B030;
        g.fill(x, y, x + w, y + 12, 0xFF0D0F11);
        g.fill(x + 1, y + 1, x + w - 1, y + 11, 0xFF23282D);
        g.fill(x + 4, y + 3, x + 10, y + 9, color);
        g.drawString(font, badge, x + 12, y + 2, formed ? GOOD : WAITS, false);
    }

    private void silo(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, flags = menu.data.get(NodeMenu.LIMIT);
        boolean auto = (flags & SILO_AUTO) != 0, ready = (flags & SILO_READY) != 0, launching = (flags & SILO_LAUNCHING) != 0, formed = siloFormed();
        int under = siloAt(mouseX, mouseY);
        // Labels above the slots, each centred on its own slot.
        String[] labels = {"silo.structures", "silo.fuel", "silo.units", "silo.payload", "silo.science"};
        for (int i = 0; i < labels.length; i++) {
            Component label = Component.translatable("message.ferroworks." + labels[i]);
            int middle = NodeMenu.siloSlotX(i) + 8;
            g.drawString(font, label, x + middle - font.width(label) / 2, y + SILO_LABEL_Y, i == 4 ? 0xFFB9C8F0 : FAINT, false);
        }
        // The assembly row: how many parts, and how many rockets have gone.
        int progress = menu.data.get(NodeMenu.PROGRESS);
        int parts = Math.min(ferroworks.core.node.RocketSilo.PARTS, progress * ferroworks.core.node.RocketSilo.PARTS / 1000);
        Component built = launching ? Component.translatable("message.ferroworks.silo.launching")
                : Component.translatable("message.ferroworks.silo.parts_short", parts, ferroworks.core.node.RocketSilo.PARTS, progress / 10);
        g.drawString(font, built, x + 12, y + SILO_TEXT_Y, ready && !launching ? GOOD : INK, false);
        Component launched = Component.translatable("message.ferroworks.silo.launched_short", menu.largeNumber());
        g.drawString(font, launched, x + imageWidth - 12 - font.width(launched), y + SILO_TEXT_Y, FAINT, false);
        bar(g, x + 12, y + SILO_BAR_Y, imageWidth - 24, progress, launching ? 0xFFFF9800 : ready ? 0xFF7CFC6A : 0xFF4CAF50);
        // Buttons.
        boolean canLaunch = formed && ready && !launching;
        siloButton(g, SILO_LAUNCH_X, SILO_BUTTON_Y, SILO_LAUNCH_W, Component.translatable("message.ferroworks.silo.launch"), under == NodeMenu.LAUNCH_BUTTON || canLaunch,
                canLaunch ? 0xFFB9FFB0 : 0xFF7A848E);
        if (canLaunch) {
            g.fill(x + SILO_LAUNCH_X + 1, y + SILO_BUTTON_Y + SILO_BUTTON_H - 2, x + SILO_LAUNCH_X + SILO_LAUNCH_W - 1, y + SILO_BUTTON_Y + SILO_BUTTON_H - 1, 0xFF55D05A);
        }
        siloButton(g, SILO_AUTO_X, SILO_BUTTON_Y, SILO_AUTO_W, Component.translatable(auto ? "message.ferroworks.silo.auto_on" : "message.ferroworks.silo.auto_off"),
                under == NodeMenu.AUTO_LAUNCH_BUTTON || auto, auto ? 0xFF7CFC6A : 0xFFE4E8EC);
        boolean shown = Hologram.shown(menu.pos.asLong());
        siloButton(g, siloHoloX(), SILO_BUTTON_Y, SILO_HOLO_W, Component.translatable(shown ? "message.ferroworks.silo.hologram_hide" : "message.ferroworks.silo.hologram_show"),
                under == HOLOGRAM_BUTTON || shown, shown ? 0xFF7FE3FF : 0xFFE4E8EC);
        // Below the buttons: the build guide while the silo is not formed, otherwise how to use it.
        int gy = SILO_GUIDE_Y;
        g.fill(x + 8, y + gy - 4, x + imageWidth - 8, y + gy - 3, 0xFF1B1F23);
        if (!formed) {
            for (FormattedCharSequence line : font.split(Component.translatable("message.ferroworks.silo.guide.shape", blockName("steel_casing")), imageWidth - 24)) {
                g.drawString(font, line, x + 12, y + gy, FAINT, false);
                gy += 10;
            }
            int missing = menu.data.get(NodeMenu.MISSING);
            Body.Fault fault = menu.fault();
            boolean shellOk = fault != Body.Fault.MISSING && fault != Body.Fault.WRONG && fault != Body.Fault.SHARED;
            Component shell = shellOk ? Component.translatable("message.ferroworks.silo.guide.shell_ok")
                    : fault == Body.Fault.MISSING ? Component.translatable("message.ferroworks.silo.guide.shell_missing", missing)
                    : menu.faultText();
            siloCheck(g, gy, shellOk, shell);
            gy += 10;
            int[] ports = siloPorts();
            siloCheck(g, gy, ports[0] > 0, Component.translatable(ports[0] > 0 ? "message.ferroworks.silo.guide.input_ok" : "message.ferroworks.silo.guide.input_missing", blockName("input_block")));
            gy += 10;
            siloCheck(g, gy, ports[1] > 0, Component.translatable(ports[1] > 0 ? "message.ferroworks.silo.guide.output_ok" : "message.ferroworks.silo.guide.output_missing", blockName("output_block")));
        } else {
            int[] ports = siloPorts();
            g.drawString(font, Component.translatable("message.ferroworks.silo.formed.title"), x + 12, y + gy, GOOD, false);
            gy += 11;
            for (FormattedCharSequence line : font.split(Component.translatable("message.ferroworks.silo.formed.how"), imageWidth - 24)) {
                g.drawString(font, line, x + 12, y + gy, FAINT, false);
                gy += 10;
            }
            gy += 1;
            siloCheck(g, gy, ports[0] > 0, Component.translatable(ports[0] > 0 ? "message.ferroworks.silo.guide.input_ok" : "message.ferroworks.silo.guide.input_missing", blockName("input_block")));
            gy += 10;
            siloCheck(g, gy, ports[1] > 0, Component.translatable(ports[1] > 0 ? "message.ferroworks.silo.guide.output_ok" : "message.ferroworks.silo.guide.output_missing", blockName("output_block")));
        }
    }

    /** Tooltips of the rocket silo: its slots, its buttons and its status badge. */
    private void describeSilo(List<Component> to, double mouseX, double mouseY) {
        if (!isSilo()) return;
        int flags = menu.data.get(NodeMenu.LIMIT);
        String[] tips = {"light_structure", "rocket_fuel", "rocket_control_unit", "satellite", "space_science_pack"};
        String[] notes = {"silo.tip.structures", "silo.tip.fuel", "silo.tip.units", "silo.tip.payload", "silo.tip.science"};
        double mx = mouseX - leftPos, my = mouseY - topPos;
        for (int i = 0; i < tips.length; i++) {
            int sx = NodeMenu.siloSlotX(i);
            boolean overSlot = mx >= sx - 1 && mx < sx + 17 && my >= NodeMenu.SILO_SLOT_Y - 1 && my < NodeMenu.SILO_SLOT_Y + 17;
            boolean overLabel = my >= SILO_LABEL_Y - 1 && my < SILO_LABEL_Y + 9 && Math.abs(mx - (sx + 8)) <= 20;
            if (!overSlot && !overLabel) continue;
            if (overSlot && hoveredSlot != null && hoveredSlot.hasItem()) return;
            to.add(Component.translatable(i == 4 ? "item.ferroworks." + tips[i] : "item.ferroworks." + tips[i]));
            to.add(Component.translatable("message.ferroworks." + notes[i]).withStyle(ChatFormatting.GRAY));
            return;
        }
        int button = siloAt(mouseX, mouseY);
        if (button == NodeMenu.LAUNCH_BUTTON) {
            boolean formed = siloFormed(), ready = (flags & SILO_READY) != 0, launching = (flags & SILO_LAUNCHING) != 0;
            String why = !formed ? "silo.why.incomplete" : launching ? "silo.why.launching" : !ready ? "silo.why.not_ready"
                    : (flags & SILO_SATELLITE) != 0 && (flags & SILO_FULL) != 0 ? "silo.why.full" : null;
            to.add(Component.translatable(why == null ? "message.ferroworks.silo.why.ready" : "message.ferroworks." + why).withStyle(why == null ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        } else if (button == NodeMenu.AUTO_LAUNCH_BUTTON) {
            to.add(Component.translatable("message.ferroworks.silo.auto_help").withStyle(ChatFormatting.GRAY));
        } else if (button == HOLOGRAM_BUTTON) {
            to.add(Component.translatable("message.ferroworks.silo.hologram_help").withStyle(ChatFormatting.GRAY));
        }
    }

    /** The buttons for the slots that automation may fill: 0 for one less, 1 for one more, -1 for neither. */
    private int limitAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - imageWidth + 32, y = mouseY - topPos - menu.top + 14;
        if (menu.proto.kind() != Kind.CHEST || y < 0 || y >= 11 || x < 0 || x >= 24) return -1;
        return x < 11 ? 0 : x >= 13 ? 1 : -1;
    }

    private void limitButtons(GuiGraphics g, int mouseX, int mouseY) {
        int y = topPos + menu.top - 14, under = limitAt(mouseX, mouseY);
        for (int i = 0; i < 2; i++) {
            int x = leftPos + imageWidth - 32 + i * 13;
            button(g, x, y, 11, 11, under == i);
            sign(g, x, y, i == 1, 0xFFE4E8EC);
        }
    }

    private void changeLimit(int by) {
        int now = menu.data.get(NodeMenu.LIMIT), next = Mth.clamp(now + by, 0, menu.layout.in());
        if (next != now) press(next);
    }

    private boolean emptyAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - 118, y = mouseY - topPos - 51;
        return menu.proto.shape() == Shape.TANK && x >= 0 && y >= 0 && x < 50 && y < 13;
    }

    // ---- Reactors ----

    /** Where the bars for the temperature and the rods are, and the buttons beside the latter. */
    private static final int CORE_X = 31, HEAT_Y = 30, RODS_Y = 49, CORE_W = 104, ROD_W = 47, LESS_X = 81, MORE_X = 94, AUTO_X = 107, AUTO_W = 28;
    private static final int MOST_DEGREES = 1200;

    private boolean hotSteam() {
        if (menu.gauges.size() == 0) return false;
        int fluid = menu.data.get(NodeMenu.FLUIDS);
        return fluid > 0 && Content.FLUIDS.get(fluid - 1).equals("hot_steam");
    }

    /** The button for the rods under the mouse, or -1. */
    private int rodsAt(double mouseX, double mouseY, boolean fast) {
        if (menu.proto.shape() != Shape.REACTOR) return -1;
        double x = mouseX - leftPos, y = mouseY - topPos - RODS_Y + 3;
        if (y < 0 || y >= 11) return -1;
        if (menu.data.get(NodeMenu.TRIPPED) == 1) return x >= CORE_X && x < CORE_X + CORE_W ? NodeMenu.RESTART_BUTTON : -1;
        if (x >= AUTO_X && x < AUTO_X + AUTO_W) return NodeMenu.AUTO_BUTTON;
        if (x >= CORE_X && x < CORE_X + ROD_W) return NodeMenu.ROD_BUTTON + (int) Math.round((x - CORE_X) * 100 / (ROD_W - 1));
        int mode = menu.data.get(NodeMenu.MODE), now = Math.round((mode < 0 ? menu.data.get(NodeMenu.RODS) : mode) / 10F), step = fast ? 1 : 5;
        if (x >= LESS_X && x < LESS_X + 11) return NodeMenu.ROD_BUTTON + Math.max(0, now - step);
        return x >= MORE_X && x < MORE_X + 11 ? NodeMenu.ROD_BUTTON + Math.min(100, now + step) : -1;
    }

    private void describeRods(List<Component> to, double mouseX, double mouseY) {
        if (menu.proto.shape() != Shape.REACTOR) return;
        double x = mouseX - leftPos, y = mouseY - topPos;
        if (x >= CORE_X && x < CORE_X + CORE_W && y >= 19 && y < HEAT_Y + 6) {
            for (String line : new String[] {"boils", "stops"}) to.add(Component.translatable("message.ferroworks.temperature." + line).withStyle(ChatFormatting.GRAY));
        }
        int at = rodsAt(mouseX, mouseY, false);
        if (at < 0) return;
        String what = at == NodeMenu.RESTART_BUTTON ? "restart" : at == NodeMenu.AUTO_BUTTON ? "auto" : "hold";
        to.add(Component.translatable("message.ferroworks.rods.help." + what));
        if (what.equals("hold")) to.add(Component.translatable("message.ferroworks.rods.help.fine").withStyle(ChatFormatting.GRAY));
    }

    /** The bars and buttons of a reactor. */
    private void core(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, degrees = menu.data.get(NodeMenu.DEGREES), under = rodsAt(mouseX, mouseY, false);
        bar(g, x + 7, y + 39, 18, menu.data.get(NodeMenu.BURNING), 0xFF7CE04A);
        bar(g, x + CORE_X, y + HEAT_Y, CORE_W, degrees * 1000 / MOST_DEGREES, degrees >= 950 ? 0xFFE53935 : degrees >= 500 ? 0xFFFF9800 : 0xFF4FA3E0);
        // Steam comes from the first mark on, and the reactor stops at the second.
        for (int mark : new int[] {500, 1000}) {
            int at = x + CORE_X + 1 + (CORE_W - 2) * mark / MOST_DEGREES;
            g.fill(at, y + HEAT_Y - 1, at + 1, y + HEAT_Y + 6, mark == 500 ? 0xFFE0E0E0 : 0xFFFF6A60);
        }
        if (menu.data.get(NodeMenu.TRIPPED) == 1) {
            button(g, x + CORE_X, y + RODS_Y - 3, CORE_W, 11, under >= 0);
            return;
        }
        bar(g, x + CORE_X, y + RODS_Y, ROD_W, menu.data.get(NodeMenu.RODS), 0xFF62C8F0);
        for (int i = 0; i < 2; i++) {
            int bx = x + (i == 0 ? LESS_X : MORE_X);
            button(g, bx, y + RODS_Y - 3, 11, 11, mouseX >= bx && mouseX < bx + 11 && under >= 0);
            sign(g, bx, y + RODS_Y - 3, i == 1, 0xFFE4E8EC);
        }
        button(g, x + AUTO_X, y + RODS_Y - 3, AUTO_W, 11, under == NodeMenu.AUTO_BUTTON);
        if (menu.data.get(NodeMenu.MODE) < 0) g.fill(x + AUTO_X + 1, y + RODS_Y + 6, x + AUTO_X + AUTO_W - 1, y + RODS_Y + 7, GOOD);
    }

    private void coreText(GuiGraphics g) {
        int degrees = menu.data.get(NodeMenu.DEGREES), mode = menu.data.get(NodeMenu.MODE);
        g.drawString(font, Component.translatable("message.ferroworks.temperature", degrees), CORE_X, 20, degrees >= 950 ? BAD & 0xFFFFFF : INK, false);
        if (menu.data.get(NodeMenu.TRIPPED) == 1) {
            Component restart = Component.translatable("message.ferroworks.rods.restart");
            g.drawString(font, Component.translatable("message.ferroworks.rods.tripped"), CORE_X, 37, BAD & 0xFFFFFF, false);
            g.drawString(font, restart, CORE_X + (CORE_W - font.width(restart)) / 2, RODS_Y - 1, INK, false);
            return;
        }
        g.drawString(font, Component.translatable("message.ferroworks.rods." + (mode < 0 ? "auto" : "held"), menu.data.get(NodeMenu.RODS) / 10), CORE_X, 37, INK, false);
        Component auto = Component.translatable("message.ferroworks.rods.button");
        g.drawString(font, auto, AUTO_X + (AUTO_W - font.width(auto)) / 2, RODS_Y - 1, INK, false);
    }

    // ---- Circuit network ----

    /** How much room the upgrades or the orders to robots take on the right of the window. */
    private int besideWidth() {
        if (menu.role() != null || menu.cardsShown) return SIDE;
        return menu.proto.slots() > 0 ? TAB : 0;
    }

    /** A combinator is all about its signals, so they are always shown. */
    private boolean circuitsShown() {
        return circuits != null && (wires || menu.proto.kind() == Kind.COMBINATOR);
    }

    /** The tab that opens the circuit network, under whatever else is on the right of the window. */
    private Rect2i circuitTab() {
        int y = robots != null ? robots.area().getY() + robots.area().getHeight() + 2
                : menu.cardsShown ? topPos + 2 + sideHeight() + 2 : menu.proto.slots() > 0 ? topPos + 4 + TAB + 2 : topPos + 4;
        return new Rect2i(leftPos + imageWidth, y, TAB, TAB);
    }

    private void circuits(GuiGraphics g, int mouseX, int mouseY) {
        if (circuits == null) return;
        if (circuitsShown()) {
            circuits.render(g, mouseX, mouseY);
            return;
        }
        Rect2i tab = circuitTab();
        panel(g, tab.getX() - 2, tab.getY(), TAB + 2, TAB);
        g.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(Ferroworks.id("red_wire"))), tab.getX() + 1, tab.getY() + 3);
        circuits.lamps(g, tab.getX() + TAB - 7, tab.getY() + 4);
    }

    /** Whether a click here opens or closes the circuit network. */
    private boolean circuitToggleAt(double mouseX, double mouseY) {
        if (circuits == null || menu.proto.kind() == Kind.COMBINATOR) return false;
        return circuitsShown() ? circuits.titleAt(mouseX, mouseY) : circuitTab().contains(Mth.floor(mouseX), Mth.floor(mouseY));
    }

    private void describeCircuits(List<Component> to, double mouseX, double mouseY) {
        if (!circuitToggleAt(mouseX, mouseY)) return;
        to.add(Component.translatable("message.ferroworks.circuit.title"));
        to.add(Component.translatable("message.ferroworks.upgrades." + (circuitsShown() ? "close" : "open")).withStyle(ChatFormatting.GRAY));
    }

    // ---- Upgrades ----

    private boolean tabAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - imageWidth, y = mouseY - topPos - 4;
        return menu.proto.slots() > 0 && !isBeacon() && x >= 0 && y >= 0 && (menu.cardsShown ? x < SIDE && y < 13 : x < TAB && y < TAB);
    }

    /** The kinds of cards that are inside, in the order in which they are listed. */
    private List<Integer> kinds() {
        List<Integer> kinds = new ArrayList<>();
        for (int i = 0; i < Content.CARDS.size(); i++) if (menu.data.get(NodeMenu.CARDS + i) > 0) kinds.add(i);
        return kinds;
    }

    private static final int CARD_ROW = 19, LIST_Y = 42;

    private int sideHeight() {
        return LIST_Y + Math.max(1, kinds().size()) * CARD_ROW + (!isBeacon() && menu.data.get(NodeMenu.BEACONS) > 0 ? 58 : 48);
    }

    /** What lies outside of the window, for other mods that draw there. */
    public List<Rect2i> sides() {
        List<Rect2i> sides = new ArrayList<>();
        Rect2i ports = portsPanel();
        if (ports != null) sides.add(ports);
        if (robots != null) sides.add(robots.area());
        else if (menu.proto.slots() > 0) sides.add(menu.cardsShown ? new Rect2i(leftPos + imageWidth, topPos + 2, SIDE, sideHeight()) : new Rect2i(leftPos + imageWidth, topPos + 4, TAB, TAB));
        if (circuits != null) sides.add(circuitsShown() ? circuits.area() : circuitTab());
        return sides;
    }

    /** The place in {@link #kinds} whose button to take cards out is under the mouse, or -1. */
    private int takeAt(double mouseX, double mouseY) {
        if (!menu.cardsShown) return -1;
        double x = mouseX - leftPos - imageWidth - SIDE + 18, y = mouseY - topPos - LIST_Y - 3;
        int i = Mth.floor(y / CARD_ROW);
        return x >= 0 && x < 11 && y >= 0 && y - i * CARD_ROW < 11 && i < kinds().size() ? i : -1;
    }

    private void describeCards(List<Component> to, double mouseX, double mouseY) {
        if (tabAt(mouseX, mouseY)) {
            to.add(Component.translatable("message.ferroworks.upgrades", menu.cards(), menu.data.get(NodeMenu.CARD_SLOTS)));
            to.add(Component.translatable("message.ferroworks.upgrades." + (menu.cardsShown ? "close" : "open")).withStyle(ChatFormatting.GRAY));
        }
        if (takeAt(mouseX, mouseY) >= 0) to.add(Component.translatable("message.ferroworks.upgrades.take"));
    }

    /** A dark steel plate with a lit upper edge, a shaded lower edge and a header strip behind the title. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF3C444C);
        g.fill(x + 1, y + 1, x + w - 2, y + 2, LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 2, LIGHT);
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF1A1E22);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF1A1E22);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, PANEL);
        if (h > 24) {
            g.fill(x + 3, y + 3, x + w - 3, y + 16, 0xFF242A30);
            g.fill(x + 3, y + 16, x + w - 3, y + 17, 0xFF4A545E);
            g.fill(x + 3, y + 17, x + w - 3, y + 18, 0xFF1A1E22);
        }
    }

    private void cards(GuiGraphics g, int mouseX, int mouseY) {
        if (menu.proto.slots() == 0) return;
        int x = leftPos + imageWidth, y = topPos;
        String count = menu.cards() + "/" + menu.data.get(NodeMenu.CARD_SLOTS);
        if (!menu.cardsShown) {
            panel(g, x - 2, y + 4, TAB + 2, TAB);
            g.renderItem(new ItemStack(NodeMenu.card(0)), x + 1, y + 7);
            if (menu.cards() > 0) g.renderItemDecorations(font, new ItemStack(NodeMenu.card(0)), x + 1, y + 7, String.valueOf(menu.cards()));
            return;
        }
        panel(g, x, y + 2, SIDE, sideHeight());
        g.drawString(font, Component.translatable("message.ferroworks.upgrades.title"), x + 6, y + 8, INK, false);
        g.drawString(font, count, x + SIDE - 7 - font.width(count), y + 8, INK, false);
        well(g, leftPos + imageWidth + 5, y + NodeMenu.CARD_Y - 1);
        g.drawString(font, Component.translatable("message.ferroworks.upgrades.put"), leftPos + imageWidth + 27, y + NodeMenu.CARD_Y + 4, PALE, false);
        List<Integer> kinds = kinds();
        int under = takeAt(mouseX, mouseY);
        for (int i = 0; i < kinds.size(); i++) {
            int cy = y + LIST_Y + i * CARD_ROW;
            ItemStack card = new ItemStack(NodeMenu.card(kinds.get(i)));
            g.renderItem(card, x + 6, cy);
            g.renderItemDecorations(font, card, x + 6, cy, String.valueOf(menu.data.get(NodeMenu.CARDS + kinds.get(i))));
            g.drawString(font, Component.translatable("message.ferroworks.card.short." + BuiltInRegistries.ITEM.getKey(card.getItem()).getPath()), x + 26, cy + 5, INK, false);
            button(g, x + SIDE - 18, cy + 3, 11, 11, under == i);
            sign(g, x + SIDE - 18, cy + 3, false, BAD);
        }
        if (kinds.isEmpty()) g.drawString(font, Component.translatable("message.ferroworks.upgrades.none"), x + 6, y + LIST_Y + 4, PALE, false);
        int ey = y + LIST_Y + Math.max(1, kinds.size()) * CARD_ROW;
        g.fill(x + 6, ey, x + SIDE - 7, ey + 1, 0xFF4A545E);
        if (isBeacon()) {
            g.drawString(font, Component.translatable("message.ferroworks.upgrades.gives"), x + 6, ey + 4, FAINT, false);
            ey += 12;
        }
        effect(g, "speed", menu.data.get(NodeMenu.SPEED) - 1000, true, x, ey + 4);
        effect(g, "power", menu.data.get(NodeMenu.POWER) - 1000, false, x, ey + 14);
        if (isBeacon()) return;
        effect(g, "pollution", menu.data.get(NodeMenu.POLLUTION) - 1000, false, x, ey + 24);
        effect(g, "extra", menu.data.get(NodeMenu.EXTRA), true, x, ey + 34);
        int beacons = menu.data.get(NodeMenu.BEACONS);
        if (beacons == 0) return;
        String n = String.valueOf(beacons);
        g.drawString(font, Component.translatable("message.ferroworks.beacon.felt"), x + 6, ey + 44, INK, false);
        g.drawString(font, n, x + SIDE - 7 - font.width(n), ey + 44, INK, false);
    }

    private void effect(GuiGraphics g, String what, int thousandths, boolean moreIsGood, int x, int y) {
        // Only as many digits as needed.
        String text = (thousandths > 0 ? "+" : "") + (thousandths % 10 == 0 ? String.valueOf(thousandths / 10) : String.format(Locale.ROOT, "%.1f", thousandths / 10.0)) + "%";
        g.drawString(font, Component.translatable("message.ferroworks.card." + what), x + 6, y, INK, false);
        g.drawString(font, text, x + SIDE - 7 - font.width(text), y, thousandths == 0 ? PALE : thousandths > 0 == moreIsGood ? GOOD : BAD, false);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        for (Rect2i r : sides()) if (r.contains((int) mouseX, (int) mouseY)) return false;
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }


    // ---- Power gauge ----

    private static final int ENERGY_X = 2, ENERGY_Y = 20, ENERGY_W = 4;

    /** How much of its demand the grid meets, in thousandths, or -1 for machines without a grid. */
    private int grid() {
        return menu.data.get(menu.gridIndex());
    }

    private int energyHeight() {
        return Math.max(12, Math.min(50, menu.top - ENERGY_Y - 4));
    }

    private boolean energyAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - ENERGY_X, y = mouseY - topPos - ENERGY_Y;
        return grid() >= 0 && x >= -1 && x < ENERGY_W + 1 && y >= -1 && y < energyHeight() + 1;
    }

    private List<Component> describeEnergy() {
        int grid = grid();
        List<Component> lines = new ArrayList<>();
        lines.add(grid == 0 && menu.reason() == Reason.NO_POLE ? Component.translatable("message.ferroworks.energy.none")
                : Component.translatable("message.ferroworks.energy", grid / 10));
        lines.add(Component.translatable("message.ferroworks.uses", power(menu.number(NodeMenu.USES) * 100L)).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** A vertical gauge on the left edge: green when the grid meets the demand, amber when it meets part, red when none. */
    private void energy(GuiGraphics g) {
        int grid = grid();
        if (grid < 0) return;
        int x = leftPos + ENERGY_X, y = topPos + ENERGY_Y, h = energyHeight();
        g.fill(x, y, x + ENERGY_W, y + h, 0xFF0D0F11);
        g.fill(x + 1, y + 1, x + ENERGY_W - 1, y + h - 1, 0xFF1B1F23);
        int fill = (h - 2) * Mth.clamp(grid, 0, 1000) / 1000;
        int color = grid >= 1000 ? 0xFF4CD964 : grid > 0 ? 0xFFF0B030 : 0xFFE53935;
        for (int i = 0; i < fill; i++) {
            int shade = i > fill - 2 ? 0xFFFFFFFF : color;
            g.fill(x + 1, y + h - 1 - i, x + ENERGY_W - 1, y + h - i, i > fill - 2 ? 0x80FFFFFF | color & 0xFFFFFF : shade);
        }
        for (int q = 1; q < 4; q++) {
            int at = y + h - 1 - (h - 2) * q / 4;
            g.fill(x + 1, at, x + ENERGY_W - 1, at + 1, 0x70000000);
        }
    }

    // ---- Sides of refineries, chemical plants and assemblers with a fluid ----

    private static final int PORTS_W = 72, PORTS_H = 66, FACE = 14;

    private boolean hasSidePorts() {
        return menu.proto.shape() == null && menu.proto.ports().size() > 0;
    }

    /** Beside the window on the left, or on the right when there is no room and nothing else is there. Null when it has to go inside. */
    private Rect2i portsPanel() {
        if (!hasSidePorts()) return null;
        if (leftPos >= PORTS_W + 4) return new Rect2i(leftPos - PORTS_W - 2, topPos + 18, PORTS_W, PORTS_H);
        boolean rightUsed = robots != null || circuits != null || menu.proto.slots() > 0;
        if (!rightUsed && width - leftPos - imageWidth >= PORTS_W + 4) return new Rect2i(leftPos + imageWidth + 2, topPos + 18, PORTS_W, PORTS_H);
        return null;
    }

    /** Where the square of a face is, in screen coordinates. */
    private int[] facePos(Dir face) {
        Rect2i panel = portsPanel();
        int col = switch (face) { case EAST -> 0; case NORTH, UP, DOWN -> 1; case WEST -> 2; default -> 3; };
        int row = switch (face) { case UP -> 0; case DOWN -> 2; default -> 1; };
        if (panel != null) return new int[] {panel.getX() + 7 + col * (FACE + 1), panel.getY() + 17 + row * (FACE + 1)};
        // Inside, in one row under the slots: front, back, left, right, top, bottom.
        int i = switch (face) { case NORTH -> 0; case SOUTH -> 1; case EAST -> 2; case WEST -> 3; case UP -> 4; default -> 5; };
        return new int[] {leftPos + imageWidth - 8 - 6 * 11 + i * 11, topPos + 37};
    }

    private Dir faceAt(double mouseX, double mouseY) {
        if (!hasSidePorts()) return null;
        int size = portsPanel() != null ? FACE : 10;
        for (Dir d : Dir.values()) {
            int[] at = facePos(d);
            if (mouseX >= at[0] && mouseX < at[0] + size && mouseY >= at[1] && mouseY < at[1] + size) return d;
        }
        return null;
    }

    /** The gauge of the fluid that goes in or comes out on this side, or -1. */
    private int gaugeOf(Dir face) {
        int in = menu.proto.ports().in().indexOf(face);
        if (in >= 0) return in;
        int out = menu.proto.ports().out().indexOf(face);
        return out < 0 ? -1 : menu.gauges.in() + out;
    }

    private List<Component> describeFace(Dir face) {
        List<Component> lines = new ArrayList<>();
        Component side = Component.translatable("message.ferroworks.side." + face.name().toLowerCase(Locale.ROOT));
        lines.add(Component.translatable("message.ferroworks.face." + faceName(face)).append(": ").append(Component.translatable("message.ferroworks.gauge." + (menu.proto.ports().in().contains(face) ? "in" : "out"), side)));
        int gauge = gaugeOf(face);
        if (gauge < 0) {
            lines.set(0, Component.translatable("message.ferroworks.face." + faceName(face)).append(": ").append(Component.translatable("message.ferroworks.ports.none")));
        } else {
            int fluid = menu.data.get(NodeMenu.FLUIDS + gauge * 2);
            if (fluid != 0) lines.add(Component.translatable("message.ferroworks.gauge", MachineRecipe.Fluid.title(Content.FLUIDS.get(fluid - 1)),
                    menu.data.get(NodeMenu.FLUIDS + gauge * 2 + 1) / 10).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("message.ferroworks.ports.help").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    private static String faceName(Dir face) {
        return switch (face) { case NORTH -> "front"; case SOUTH -> "back"; case EAST -> "left"; case WEST -> "right"; case UP -> "top"; default -> "bottom"; };
    }

    private void ports(GuiGraphics g, int mouseX, int mouseY) {
        if (!hasSidePorts()) return;
        Rect2i panel = portsPanel();
        if (panel != null) {
            panel(g, panel.getX(), panel.getY(), panel.getWidth(), panel.getHeight());
            Component title = Component.translatable("message.ferroworks.ports.title");
            g.drawString(font, title, panel.getX() + (panel.getWidth() - font.width(title)) / 2, panel.getY() + 5, INK, false);
        }
        Dir under = faceAt(mouseX, mouseY);
        int size = panel != null ? FACE : 10;
        for (Dir d : Dir.values()) {
            int[] at = facePos(d);
            int gauge = gaugeOf(d);
            boolean in = menu.proto.ports().in().contains(d);
            int fluid = gauge < 0 ? 0 : menu.data.get(NodeMenu.FLUIDS + gauge * 2);
            g.fill(at[0], at[1], at[0] + size, at[1] + size, d == under ? 0xFFE4E8EC : 0xFF0D0F11);
            int back = gauge < 0 ? 0xFF23282D : in ? 0xFF1F4E79 : 0xFF8A4B12;
            g.fill(at[0] + 1, at[1] + 1, at[0] + size - 1, at[1] + size - 1, back);
            if (fluid != 0 && size >= 14) {
                g.blit(FluidIcons.texture(Content.FLUIDS.get(fluid - 1), "drop"), at[0] + size - 9, at[1] + size - 9, 0, 0, 8, 8, 16, 16);
            }
            String letter = faceName(d).substring(0, 1).toUpperCase(Locale.ROOT);
            g.drawString(font, letter, at[0] + 2, at[1] + (size - 8) / 2 + 1, gauge < 0 ? PALE : 0xFFFFFFFF, false);
        }
    }

    // ---- Background ----

    /** Where a machine that makes things shows how far it is, or null for others. */
    public Rect2i progressBar() {
        if (menu.layout.out() == 0 && menu.gauges.out() == 0) return null;
        if (menu.proto.shape() == Shape.REACTOR || isWide() || menu.proto.kind() == Kind.BOILER || isSilo()) return null;
        if (list != null) return new Rect2i(menu.barX, 24, NodeMenu.BAR, 5);
        return new Rect2i(66, 28, 52, 5);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        cards(g, mouseX, mouseY);
        if (robots != null) robots.render(g, mouseX, mouseY);
        circuits(g, mouseX, mouseY);
        panel(g, x, y, imageWidth, imageHeight);
        energy(g);
        ports(g, mouseX, mouseY);
        for (Slot s : menu.slots) if (s.x < imageWidth) well(g, x + s.x - 1, y + s.y - 1);
        for (int i = 0; i < menu.gauges.size(); i++) gauge(g, i);
        if (menu.proto.shape() != null) sizeButtons(g, mouseX, mouseY);
        if (menu.proto.shape() == Shape.TURBINE || menu.proto.shape() == Shape.ENGINE) {
            // More than three times as much with superheated steam.
            double most = menu.proto.watts() / 1000.0 * menu.data.get(NodeMenu.UNITS) * (hotSteam() ? 97 / 30.0 : 1);
            bar(g, x + 62, y + 33, 88, most == 0 ? 0 : (int) (menu.largeNumber() * 1000L / most), 0xFFFFC107);
        }
        if (isBattery()) bar(g, x + 8, y + 33, 160, menu.data.get(NodeMenu.PROGRESS), 0xFF59D8F0);
        if (menu.proto.shape() == Shape.COOLER) bar(g, x + 62, y + 33, 88, menu.data.get(NodeMenu.PROGRESS), 0xFFB8D8F0);
        if (menu.proto.shape() == Shape.EXCHANGER) bar(g, x + 62, y + 33, 88, menu.data.get(NodeMenu.DEGREES) * 1000 / MOST_DEGREES, menu.data.get(NodeMenu.DEGREES) >= 500 ? 0xFFFF9800 : 0xFF4FA3E0);
        if (menu.proto.shape() == Shape.REACTOR) core(g, mouseX, mouseY);
        if (isSilo()) silo(g, mouseX, mouseY);
        if (NodeMenu.tells(menu.proto)) showItem(g, mouseX, mouseY);
        if (menu.proto.kind() == Kind.CHEST) limitButtons(g, mouseX, mouseY);
        if (isPort()) bar(g, x + 8, y + BATTERY_Y, 160, menu.data.get(NodeMenu.STORED), 0xFF59D8F0);
        if (menu.proto.shape() == Shape.TANK) button(g, x + 118, y + 51, 50, 13, emptyAt(mouseX, mouseY));
        Rect2i work = progressBar();
        if (work != null) bar(g, x + work.getX(), y + work.getY(), work.getWidth(), menu.data.get(NodeMenu.PROGRESS), 0xFF4CAF50);
        Research.Tech tech = ClientFactory.INSTANCE.research.current();
        if (menu.proto.kind() == Kind.LAB) {
            bar(g, x + 7, y + 42, 90, menu.data.get(NodeMenu.PROGRESS), 0xFF7FB8E8);
            if (tech != null) bar(g, x + LAB_X, y + 36, LAB_W, (int) (ClientFactory.INSTANCE.research.progress().getOrDefault(tech.name(), 0L) * 1000 / ClientFactory.INSTANCE.research.total(tech)), 0xFF4CAF50);
        }
        if (menu.layout.fuel() >= 0) {
            Slot s = menu.slots.get(menu.layout.fuel());
            bar(g, x + s.x, y + s.y + (menu.proto.kind() == Kind.CRAFTER ? 17 : -6), 16, menu.data.get(NodeMenu.FUEL), 0xFFFF8F00);
        }
        if (list == null) return;
        list.render(g, mouseX, mouseY);
        MachineRecipe r = menu.recipe();
        for (int i = 0; r != null && i < menu.layout.in() && i < r.ingredients().size(); i++) {
            Slot s = menu.slots.get(i);
            if (s.hasItem()) continue;
            // A faint picture of what belongs in the empty slot.
            ItemStack wanted = r.ingredients().get(i).stack();
            g.renderFakeItem(wanted, x + s.x, y + s.y);
            g.fill(RenderType.guiGhostRecipeOverlay(), x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, 0xA08B8B8B);
        }
    }

    /** A slot cut into the plate: dark inside, shaded at the top left and lit at the bottom right. */
    static void well(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF121518);
        g.fill(x + 1, y + 1, x + 18, y + 18, 0xFF4C555E);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT);
    }

    /** @param thousandths how full the bar is */
    private static void bar(GuiGraphics g, int x, int y, int w, int thousandths, int color) {
        int fill = (w - 2) * Mth.clamp(thousandths, 0, 1000) / 1000;
        g.fill(x, y, x + w, y + 5, 0xFF0D0F11);
        g.fill(x + 1, y + 1, x + w - 1, y + 4, 0xFF1B1F23);
        g.fill(x + 1, y + 1, x + 1 + fill, y + 4, color);
        if (fill > 0) g.fill(x + 1, y + 1, x + 1 + fill, y + 2, 0x60FFFFFF);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, INK, false);
        state(g);
        if (isPort()) port(g);
        else if (NodeMenu.tells(menu.proto)) tell(g);
        else numbers(g);
        Research.Tech tech = ClientFactory.INSTANCE.research.current();
        if (menu.proto.kind() == Kind.LAB && tech != null) {
            // The name may need two lines above its progress.
            var lines = font.split(Technology.title(ClientFactory.INSTANCE.research, tech), LAB_W + 2);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), LAB_X, 34 - 9 * (Math.min(2, lines.size()) - i), INK, false);
        }
        if (menu.proto.kind() == Kind.TANK) {
            int fluid = menu.data.get(NodeMenu.FLUIDS);
            g.drawString(font, MachineRecipe.Fluid.title(fluid == 0 ? "none" : Content.FLUIDS.get(fluid - 1)), 8, 53, INK, false);
            g.drawString(font, Component.translatable("message.ferroworks.tank", String.format(Locale.ROOT, "%,d", menu.largeNumber()),
                    String.format(Locale.ROOT, "%,d", menu.number(NodeMenu.LEFT))), 8, 64, FAINT, false);
        }
        if (menu.proto.shape() == Shape.TANK) {
            Component pour = Component.translatable("message.ferroworks.pour");
            g.drawString(font, pour, 143 - font.width(pour) / 2, 54, INK, false);
            int fluid = menu.data.get(NodeMenu.FLUIDS);
            if (fluid > 0) {
                g.drawString(font, MachineRecipe.Fluid.title(Content.FLUIDS.get(fluid - 1)), 8, 50, INK, false);
                g.drawString(font, String.format(Locale.ROOT, "%,d", menu.largeNumber()), 8, 60, INK, false);
            }
        }
        if (menu.proto.shape() == Shape.EXCHANGER) g.drawString(font, Component.translatable("message.ferroworks.temperature", menu.data.get(NodeMenu.DEGREES)), 62, 21, INK, false);
        if (menu.proto.shape() == Shape.REACTOR) coreText(g);
        if (isBattery()) {
            long all = menu.data.get(NodeMenu.UNITS) * (long) menu.proto.supply();
            g.drawString(font, Component.translatable("message.ferroworks.battery", energy(menu.largeNumber()), energy(all)), 8, 21, INK, false);
        }
        if (isBattery() && menu.proto.shape() == null) {
            int y = 43;
            for (FormattedCharSequence part : font.split(flow(), imageWidth - 16)) {
                g.drawString(font, part, 8, y, FAINT, false);
                y += 10;
            }
        }
        if (isSilo()) {
            siloHeader(g);
            return;
        }
        if (menu.proto.shape() != null) {
            sizeText(g);
            return;
        }
        if (menu.proto.kind() == Kind.CHEST) {
            g.drawString(font, Component.translatable("message.ferroworks.limit", menu.data.get(NodeMenu.LIMIT), menu.layout.in()), 8, menu.top - 12, INK, false);
        }
    }

    // ---- Input ----

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        click();
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (search != null && !search.isMouseOver(mouseX, mouseY)) setFocused(null);
        if (circuitToggleAt(mouseX, mouseY)) {
            wires = !wires;
            if (wires) open = false;
            click();
            rebuildWidgets();
            return true;
        }
        if (circuitsShown() && circuits.click(mouseX, mouseY, button)) return true;
        if (robots != null) {
            if (super.getChildAt(mouseX, mouseY).isEmpty()) {
                robots.commit();
                setFocused(null);
            }
            if (robots.click(mouseX, mouseY, button)) return true;
        }
        if (tabAt(mouseX, mouseY)) {
            open = !open;
            if (open) wires = false;
            click();
            rebuildWidgets();
            return true;
        }
        int siloButton = siloAt(mouseX, mouseY);
        if (siloButton == HOLOGRAM_BUTTON) {
            Hologram.toggle(menu.pos.asLong());
            click();
            return true;
        }
        if (siloButton >= 0) {
            press(siloButton);
            return true;
        }
        int rods = rodsAt(mouseX, mouseY, hasShiftDown());
        if (rods >= 0) {
            press(rods);
            return true;
        }
        int size = sizeAt(mouseX, mouseY), take = takeAt(mouseX, mouseY);
        if (size >= 0) press(NodeMenu.sizeButton(size / 2, size % 2 == 1, hasShiftDown()));
        else if (take >= 0) press(NodeMenu.cardButton(kinds().get(take), hasShiftDown()));
        else if (emptyAt(mouseX, mouseY) && hasShiftDown()) press(NodeMenu.emptyButton());
        if (size >= 0 || take >= 0 || emptyAt(mouseX, mouseY)) return true;
        if (wellAt(mouseX, mouseY)) {
            setFilter(menu.getCarried().getItem());
            return true;
        }
        int limit = limitAt(mouseX, mouseY);
        if (limit >= 0) {
            changeLimit((limit == 0 ? -1 : 1) * (hasShiftDown() ? 9 : 1));
            return true;
        }
        if (list != null && list.click(mouseX, mouseY)) {
            if (search != null && !search.getValue().equals(list.words)) search.setValue(list.words);
            click();
            return true;
        }
        int r = list == null ? -1 : list.at(mouseX, mouseY);
        if (r < 0) return super.mouseClicked(mouseX, mouseY, button);
        if (list.unlocked(r)) press(r);
        return true;
    }

    /** Scrolling moves the list of recipes. Over a chest it changes how many of its slots automation may fill. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (list != null && list.scroll(mouseX, mouseY, dy) || robots != null && robots.scroll(mouseX, mouseY, dy)) return true;
        if (circuitsShown() && circuits.scroll(mouseX, mouseY, dy)) return true;
        if (menu.proto.kind() != Kind.CHEST || dy == 0) return super.mouseScrolled(mouseX, mouseY, dx, dy);
        changeLimit(dy > 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return circuitsShown() && circuits.typed(c) || super.charTyped(c, modifiers);
    }

    /** While something is typed, keys such as that of the inventory are only letters. */
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (search != null && search.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        if (circuitsShown() && circuits.key(key)) return true;
        if (robots != null && robots.key(key, scan, modifiers)) return true;
        return super.keyPressed(key, scan, modifiers);
    }
}
