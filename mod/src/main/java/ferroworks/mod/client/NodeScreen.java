package ferroworks.mod.client;

import ferroworks.core.Dir;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Research;
import ferroworks.core.Shape;
import ferroworks.core.node.Body;
import ferroworks.core.node.Node;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.ResearchedRecipe;
import ferroworks.mod.research.Technology;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The screen of any machine or chest. It is drawn from plain rectangles, because its size depends on the machine. */
public final class NodeScreen extends AbstractContainerScreen<NodeMenu> {
    private static final int GRID_X = 7, GRID_Y = 43, COLUMNS = 9, CELL = 18;
    private static final int PANEL = 0xFFC6C6C6, LIGHT = 0xFFFFFFFF, DARK = 0xFF555555, SLOT = 0xFF8B8B8B, INK = 0x404040;

    /** Width of the list of upgrades next to the window, and of the tab that opens it. */
    private static final int SIDE = 124, TAB = 22;
    private static final int GOOD = 0xFF2E7D32, BAD = 0xFFB71C1C;

    /** Whether the player wants to see the upgrades. It stays that way for the next machine. */
    private static boolean open;

    /** The first row of recipes that is shown. */
    private int row;

    NodeScreen(NodeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageHeight = menu.top + 82;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        int gauge = gaugeAt(mouseX, mouseY);
        if (gauge >= 0) g.renderComponentTooltip(font, describeGauge(gauge), mouseX, mouseY);
        List<Component> more = new ArrayList<>();
        describeSize(more, mouseX, mouseY);
        describeRods(more, mouseX, mouseY);
        describeCards(more, mouseX, mouseY);
        if (!more.isEmpty()) g.renderComponentTooltip(font, more, mouseX, mouseY);
        int r = recipeAt(mouseX, mouseY);
        if (r >= 0) {
            List<Component> lines = describe(menu.recipes.get(r).value());
            if (!unlocked(r)) lines.add(Component.translatable("message.ferroworks.research.locked").withStyle(ChatFormatting.RED));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private boolean unlocked(int recipe) {
        return ResearchedRecipe.unlocked(minecraft.level, menu.recipes.get(recipe));
    }

    @Override
    protected void init() {
        super.init();
        menu.cardsShown = open && menu.proto.slots() > 0;
        // The list of upgrades must fit on the screen, too.
        if (menu.cardsShown) leftPos = Math.max(2, Math.min(leftPos, width - imageWidth - SIDE - 4));
        if (menu.proto.kind() != Kind.LAB) return;
        addRenderableWidget(Button.builder(Component.translatable("message.ferroworks.research.title"), b -> {
            onClose();
            minecraft.setScreen(new ResearchScreen());
        }).bounds(leftPos + 98, topPos + 50, 70, 18).build());
    }

    private static List<Component> describe(MachineRecipe r) {
        List<Component> lines = new ArrayList<>();
        for (MachineRecipe.Part p : r.results()) lines.add(line(p));
        for (MachineRecipe.Fluid p : r.fluidResults()) lines.add(line(p));
        lines.add(Component.translatable("message.ferroworks.recipe", String.format(Locale.ROOT, "%.1f", r.seconds())));
        for (MachineRecipe.Part p : r.ingredients()) lines.add(line(p).copy().withStyle(ChatFormatting.GRAY));
        for (MachineRecipe.Fluid p : r.fluids()) lines.add(line(p).copy().withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private static Component line(MachineRecipe.Part p) {
        Component c = Component.literal(p.count() + " × ").append(p.stack().getHoverName());
        return p.percent().isEmpty() ? c : Component.translatable("message.ferroworks.chance", c, p.percent());
    }

    private static Component line(MachineRecipe.Fluid p) {
        return Component.literal(p.amount() + " × ").append(p.title());
    }

    // ---- Fluids ----

    private boolean isTank() {
        return menu.proto.shape() == Shape.TANK;
    }

    /** Where the gauge of a fluid box is. Those for what goes in are left of the arrow, the others right of it. */
    private int gaugeX(int box) {
        int in = menu.gauges.in();
        if (isTank()) return 8;
        if (menu.proto.shape() == Shape.REACTOR) return 142 + 14 * box;
        if (menu.proto.shape() == Shape.TURBINE || menu.proto.shape() == Shape.COOLER) return box < in ? 44 : 156;
        if (slots()) return 82;
        if (box < in) return 80 - 14 * (in - box) - 2;
        return (menu.layout.out() > 0 ? 146 : 124) + 14 * (box - in);
    }

    /** Four slots leave room for only one gauge, close to the arrow. */
    private boolean slots() {
        return menu.layout.in() == 4 && menu.gauges.size() > 0;
    }

    private int gaugeWidth() {
        return isTank() ? 160 : 12;
    }

    private int gaugeHeight() {
        if (menu.proto.shape() == null) return 18;
        return switch (menu.proto.shape()) {
            case TANK -> 29;
            case TURBINE, COOLER -> 34;
            case REACTOR -> 52;
            default -> 18;
        };
    }

    private int gaugeAt(double mouseX, double mouseY) {
        for (int i = 0; i < menu.gauges.size(); i++) {
            double x = mouseX - leftPos - gaugeX(i), y = mouseY - topPos - 19;
            if (x >= 0 && x < gaugeWidth() && y >= 0 && y < gaugeHeight()) return i;
        }
        return -1;
    }

    private List<Component> describeGauge(int box) {
        int fluid = menu.data.get(NodeMenu.FLUIDS + box * 2), in = menu.gauges.in();
        List<Component> lines = new ArrayList<>();
        lines.add(fluid == 0 ? isTank() ? MachineRecipe.Fluid.title("none") : Component.translatable("message.ferroworks.gauge.unused")
                : Component.translatable("message.ferroworks.gauge", MachineRecipe.Fluid.title(Content.FLUIDS.get(fluid - 1)), menu.data.get(NodeMenu.FLUIDS + box * 2 + 1) / 10));
        if (menu.proto.shape() != null) {
            if (!isTank()) lines.add(Component.translatable("message.ferroworks.gauge." + (box < in ? "in" : "out") + "_block").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        Dir side = box < in ? menu.proto.ports().in().get(box) : menu.proto.ports().out().get(box - in);
        lines.add(Component.translatable("message.ferroworks.gauge." + (box < in ? "in" : "out"),
                Component.translatable("message.ferroworks.side." + side.name().toLowerCase(Locale.ROOT))).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private void gauge(GuiGraphics g, int box) {
        int x = leftPos + gaugeX(box), y = topPos + 19, fluid = menu.data.get(NodeMenu.FLUIDS + box * 2), w = gaugeWidth(), high = gaugeHeight();
        g.fill(x, y, x + w, y + high, 0xFF373737);
        g.fill(x + 1, y + 1, x + w - 1, y + high - 1, fluid == 0 && !isTank() ? 0xFF6E6E6E : SLOT);
        if (fluid == 0) return;
        int amount = menu.data.get(NodeMenu.FLUIDS + box * 2 + 1), h = amount == 0 ? 0 : Mth.clamp(amount * (high - 2) / 1000, 1, high - 2);
        // The picture repeats in a large gauge.
        g.blit(FluidIcons.texture(Content.FLUIDS.get(fluid - 1), "fill"), x + 1, y + high - 1 - h, 0, 16 - h % 16, w - 2, h, 16, 16);
    }

    // ---- Size of a big machine ----

    private int stripY() {
        return menu.top - 12 - NodeMenu.STRIP;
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

    private static void button(GuiGraphics g, int x, int y, int w, int h, boolean lit) {
        g.fill(x, y, x + w, y + h, 0xFF373737);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, lit ? 0xFFE8E8E8 : 0xFFA8A8A8);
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
                sign(g, x, y, i == 1, 0xFF202020);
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
            if (shape != Shape.REACTOR && shape != Shape.COOLER) lines.add(Bodies.worth(shape, hotSteam() ? units * 97 / 30 : units, menu.proto.supply()));
            long watts = menu.proto.watts() * (long) units;
            if (shape == Shape.REACTOR) lines.add(Component.translatable("message.ferroworks.power.heat", power(menu.largeNumber() * 1000L), power(watts)));
            else if (shape == Shape.COOLER) lines.add(Component.translatable("message.ferroworks.cools", String.format(Locale.ROOT, "%,d", menu.largeNumber()),
                    String.format(Locale.ROOT, "%,d", units * menu.proto.speed())));
            else if (shape == Shape.TURBINE) lines.add(Component.translatable("message.ferroworks.power.makes", power(menu.largeNumber() * 1000L), power(hotSteam() ? watts * 97 / 30 : watts)));
            else if (shape == Shape.BANK) {
                int now = menu.data.get(NodeMenu.CURRENT);
                String key = now > 0 ? "power.charges" : now < 0 ? "power.gives" : "power.rests";
                lines.add(Component.translatable("message.ferroworks." + key, power(watts * Math.abs(now) / 1000), power(watts)));
            } else if (shape != Shape.TANK) lines.add(Component.translatable("message.ferroworks.power.uses", power(watts * menu.data.get(NodeMenu.POWER) / 1000)));
            lines.add(status());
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

    private static String energy(long kilojoules) {
        return String.format(Locale.ROOT, "%,.1f", kilojoules / 1000.0);
    }

    static String power(long watts) {
        return watts >= 1_000_000 ? String.format(Locale.ROOT, "%.1f MW", watts / 1e6) : String.format(Locale.ROOT, "%d kW", watts / 1000);
    }

    private Component status() {
        return Component.translatable("status.ferroworks." + Node.Status.values()[menu.data.get(NodeMenu.STATUS)].name().toLowerCase(Locale.ROOT));
    }

    private boolean emptyAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - 118, y = mouseY - topPos - 51;
        return isTank() && x >= 0 && y >= 0 && x < 50 && y < 13;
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
            sign(g, bx, y + RODS_Y - 3, i == 1, 0xFF202020);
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

    // ---- Upgrades ----

    private boolean tabAt(double mouseX, double mouseY) {
        double x = mouseX - leftPos - imageWidth, y = mouseY - topPos - 4;
        return menu.proto.slots() > 0 && x >= 0 && y >= 0 && (menu.cardsShown ? x < SIDE && y < 13 : x < TAB && y < TAB);
    }

    /** The kinds of cards that are inside, in the order in which they are listed. */
    private List<Integer> kinds() {
        List<Integer> kinds = new ArrayList<>();
        for (int i = 0; i < Content.CARDS.size(); i++) if (menu.data.get(NodeMenu.CARDS + i) > 0) kinds.add(i);
        return kinds;
    }

    private static final int CARD_ROW = 19, LIST_Y = 42;

    private int sideHeight() {
        return LIST_Y + Math.max(1, kinds().size()) * CARD_ROW + 48;
    }

    /** What lies outside of the window, for other mods that draw there. */
    public List<Rect2i> sides() {
        if (menu.proto.slots() == 0) return List.of();
        return List.of(menu.cardsShown ? new Rect2i(leftPos + imageWidth, topPos + 2, SIDE, sideHeight()) : new Rect2i(leftPos + imageWidth, topPos + 4, TAB, TAB));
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

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, DARK);
        g.fill(x, y, x + w - 2, y + h - 2, LIGHT);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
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
        well(g, leftPos + NodeMenu.CARD_X - 1, y + NodeMenu.CARD_Y - 1);
        g.drawString(font, Component.translatable("message.ferroworks.upgrades.put"), leftPos + NodeMenu.CARD_X + 21, y + NodeMenu.CARD_Y + 4, 0x707070, false);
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
        if (kinds.isEmpty()) g.drawString(font, Component.translatable("message.ferroworks.upgrades.none"), x + 6, y + LIST_Y + 4, 0x707070, false);
        int ey = y + LIST_Y + Math.max(1, kinds.size()) * CARD_ROW;
        g.fill(x + 6, ey, x + SIDE - 7, ey + 1, 0xFF8B8B8B);
        effect(g, "speed", menu.data.get(NodeMenu.SPEED) - 1000, true, x, ey + 4);
        effect(g, "power", menu.data.get(NodeMenu.POWER) - 1000, false, x, ey + 14);
        effect(g, "pollution", menu.data.get(NodeMenu.POLLUTION) - 1000, false, x, ey + 24);
        effect(g, "extra", menu.data.get(NodeMenu.EXTRA), true, x, ey + 34);
    }

    private void effect(GuiGraphics g, String what, int thousandths, boolean moreIsGood, int x, int y) {
        // Only as many digits as needed.
        String text = (thousandths > 0 ? "+" : "") + (thousandths % 10 == 0 ? String.valueOf(thousandths / 10) : String.format(Locale.ROOT, "%.1f", thousandths / 10.0)) + "%";
        g.drawString(font, Component.translatable("message.ferroworks.card." + what), x + 6, y, INK, false);
        g.drawString(font, text, x + SIDE - 7 - font.width(text), y, thousandths == 0 ? 0x707070 : thousandths > 0 == moreIsGood ? GOOD : BAD, false);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        for (Rect2i r : sides()) if (r.contains((int) mouseX, (int) mouseY)) return false;
        return super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    // ---- Background ----

    /** Where a machine that makes things shows how far it is, or null for others. */
    public Rect2i progressBar() {
        if (menu.layout.out() == 0 && menu.gauges.out() == 0) return null;
        if (menu.proto.shape() == Shape.REACTOR || menu.proto.shape() == Shape.COOLER || menu.proto.shape() == Shape.TURBINE) return null;
        if (slots()) return new Rect2i(98, 26, 21, 5);
        return menu.proto.kind() == Kind.CRAFTER ? new Rect2i(84, 26, 34, 5) : new Rect2i(72, 37, 44, 5);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        cards(g, mouseX, mouseY);
        panel(g, x, y, imageWidth, imageHeight);
        for (Slot s : menu.slots) if (s.x < imageWidth) well(g, x + s.x - 1, y + s.y - 1);
        for (int i = 0; i < menu.gauges.size(); i++) gauge(g, i);
        if (menu.proto.shape() != null) sizeButtons(g, mouseX, mouseY);
        if (menu.proto.shape() == Shape.TURBINE) {
            // More than three times as much with superheated steam.
            double most = menu.proto.watts() / 1000.0 * menu.data.get(NodeMenu.UNITS) * (hotSteam() ? 97 / 30.0 : 1);
            bar(g, x + 62, y + 33, 88, most == 0 ? 0 : (int) (menu.largeNumber() * 1000L / most), 0xFFFFC107);
        }
        if (menu.proto.shape() == Shape.BANK) bar(g, x + 8, y + 33, 160, menu.data.get(NodeMenu.PROGRESS), 0xFF59D8F0);
        if (menu.proto.shape() == Shape.COOLER) bar(g, x + 62, y + 33, 88, menu.data.get(NodeMenu.PROGRESS), 0xFFB8D8F0);
        if (menu.proto.shape() == Shape.REACTOR) core(g, mouseX, mouseY);
        if (isTank()) button(g, x + 118, y + 51, 50, 13, emptyAt(mouseX, mouseY));
        Rect2i work = progressBar();
        if (work != null) bar(g, x + work.getX(), y + work.getY(), work.getWidth(), menu.data.get(NodeMenu.PROGRESS), 0xFF4CAF50);
        Research.Tech tech = ClientFactory.INSTANCE.research.current();
        if (menu.proto.kind() == Kind.LAB) {
            bar(g, x + 43, y + 42, 36, menu.data.get(NodeMenu.PROGRESS), 0xFF7FB8E8);
            if (tech != null) bar(g, x + 98, y + 36, 70, (int) (ClientFactory.INSTANCE.research.progress().getOrDefault(tech.name(), 0L) * 1000 / tech.total()), 0xFF4CAF50);
        }
        if (menu.layout.fuel() >= 0) {
            Slot s = menu.slots.get(menu.layout.fuel());
            bar(g, x + s.x, y + s.y + (menu.proto.kind() == Kind.CRAFTER ? 17 : -6), 16, menu.data.get(NodeMenu.FUEL), 0xFFFF8F00);
        }
        if (menu.proto.kind() != Kind.CRAFTER) return;
        int chosen = menu.data.get(NodeMenu.RECIPE) - 1, under = recipeAt(mouseX, mouseY);
        for (int i = row * COLUMNS; i < Math.min(menu.recipes.size(), (row + NodeMenu.ROWS) * COLUMNS); i++) {
            int cx = x + GRID_X + i % COLUMNS * CELL, cy = y + GRID_Y + (i / COLUMNS - row) * CELL;
            g.fill(cx, cy, cx + 17, cy + 17, i == chosen ? 0xFF4CAF50 : i == under ? 0xFFE8E8E8 : 0xFFA8A8A8);
            FluidIcons.recipe(g, menu.recipes.get(i).value(), cx, cy);
            // In front of the item and the drop in its corner.
            if (!unlocked(i)) g.fill(cx, cy, cx + 17, cy + 17, 400, 0xB0606060);
        }
        if (hiddenRows() > 0) {
            int h = NodeMenu.ROWS * CELL, all = hiddenRows() + NodeMenu.ROWS, bx = x + GRID_X + COLUMNS * CELL;
            g.fill(bx, y + GRID_Y, bx + 3, y + GRID_Y + h - 1, 0xFF8B8B8B);
            g.fill(bx, y + GRID_Y + h * row / all, bx + 3, y + GRID_Y + h * (row + NodeMenu.ROWS) / all - 1, DARK);
        }
        MachineRecipe r = menu.recipe();
        for (int i = 0; r != null && i < menu.layout.in() && i < r.ingredients().size(); i++) {
            Slot s = menu.slots.get(i);
            if (s.hasItem()) continue;
            // A faint picture of what belongs in the empty slot.
            ItemStack wanted = r.ingredients().get(i).stack();
            g.renderFakeItem(wanted, x + s.x, y + s.y);
            g.fill(net.minecraft.client.renderer.RenderType.guiGhostRecipeOverlay(), x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, 0xA08B8B8B);
        }
    }

    private static void well(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFFE0E0E0);
        g.fill(x, y, x + 17, y + 17, 0xFF373737);
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT);
    }

    /** @param thousandths how full the bar is */
    private static void bar(GuiGraphics g, int x, int y, int w, int thousandths, int color) {
        g.fill(x, y, x + w, y + 5, 0xFF373737);
        g.fill(x + 1, y + 1, x + 1 + (w - 2) * Mth.clamp(thousandths, 0, 1000) / 1000, y + 4, color);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, INK, false);
        Research.Tech tech = ClientFactory.INSTANCE.research.current();
        if (menu.proto.kind() == Kind.LAB && tech != null) {
            // The name may need two lines above its progress.
            var lines = font.split(Technology.title(tech.name()), 72);
            for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawString(font, lines.get(i), 98, 34 - 9 * (Math.min(2, lines.size()) - i), INK, false);
        }
        if (isTank()) {
            Component pour = Component.translatable("message.ferroworks.pour");
            g.drawString(font, pour, 143 - font.width(pour) / 2, 54, INK, false);
            int fluid = menu.data.get(NodeMenu.FLUIDS);
            if (fluid > 0) {
                g.drawString(font, MachineRecipe.Fluid.title(Content.FLUIDS.get(fluid - 1)), 8, 50, INK, false);
                g.drawString(font, String.format(Locale.ROOT, "%,d", menu.largeNumber()), 8, 60, INK, false);
            }
        }
        if (menu.proto.shape() == Shape.REACTOR) coreText(g);
        if (menu.proto.shape() == Shape.BANK) {
            long all = menu.data.get(NodeMenu.UNITS) * (long) menu.proto.supply();
            g.drawString(font, Component.translatable("message.ferroworks.battery", energy(menu.largeNumber()), energy(all)), 8, 21, INK, false);
        }
        if (menu.proto.shape() != null) {
            sizeText(g);
            return;
        }
        Component text = menu.proto.kind() == Kind.CHEST
                ? Component.translatable("message.ferroworks.limit", menu.data.get(NodeMenu.LIMIT), menu.layout.in()) : status();
        g.drawString(font, text, 8, menu.top - 11, INK, false);
    }

    // ---- Input ----

    private int recipeAt(double mouseX, double mouseY) {
        if (menu.proto.kind() != Kind.CRAFTER) return -1;
        int x = (int) mouseX - leftPos - GRID_X, y = (int) mouseY - topPos - GRID_Y;
        if (x < 0 || y < 0 || x >= COLUMNS * CELL || y >= NodeMenu.ROWS * CELL) return -1;
        int i = (y / CELL + row) * COLUMNS + x / CELL;
        return i < menu.recipes.size() ? i : -1;
    }

    private int hiddenRows() {
        return menu.proto.kind() == Kind.CRAFTER ? Math.max(0, (menu.recipes.size() + COLUMNS - 1) / COLUMNS - NodeMenu.ROWS) : 0;
    }

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tabAt(mouseX, mouseY)) {
            open = !open;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            rebuildWidgets();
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
        int r = recipeAt(mouseX, mouseY);
        if (r >= 0 && !unlocked(r)) return true;
        if (r < 0) return super.mouseClicked(mouseX, mouseY, button);
        press(r);
        return true;
    }

    /** Scrolling moves the list of recipes. Over a chest it changes how many of its slots automation may fill. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (hiddenRows() > 0 && dy != 0) {
            row = Mth.clamp(row + (dy > 0 ? -1 : 1), 0, hiddenRows());
            return true;
        }
        if (menu.proto.kind() != Kind.CHEST || dy == 0) return super.mouseScrolled(mouseX, mouseY, dx, dy);
        int now = menu.data.get(NodeMenu.LIMIT), next = Mth.clamp(now + (dy > 0 ? 1 : -1), 0, menu.layout.in());
        if (next != now) press(next);
        return true;
    }
}
