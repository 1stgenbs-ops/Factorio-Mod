package ferroworks.mod.client;

import ferroworks.core.Research;
import ferroworks.core.Shape;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.block.MachineItem;
import ferroworks.mod.card.CardItem;
import ferroworks.mod.armor.GearItem;
import ferroworks.mod.armor.SuitItem;
import ferroworks.mod.combat.Arsenal;
import ferroworks.mod.combat.GunItem;
import ferroworks.mod.combat.ThrownItem;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.ResearchedRecipe;
import ferroworks.mod.research.Technology;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The recipes in the window of a machine: groups to choose from, those that can be made now, and those that wait for research. */
final class RecipeList {
    private static final int COLUMNS = NodeMenu.COLUMNS, CELL = NodeMenu.CELL, FOLD = NodeMenu.FOLD;
    private static final int X = 8, WIDTH = COLUMNS * CELL, TAB = 20;
    private static final int INK = 0xE4E8EC, FAINT = 0xA7B0B8, LINK = 0xFF8FB8FF;

    /** What a recipe is for. */
    private enum Group {
        ALL, TRANSPORT, MACHINES, POWER, PARTS, SCIENCE, COMBAT;

        ItemStack icon() {
            return switch (this) {
                case TRANSPORT -> Content.MACHINES.get("transport_belt").toStack();
                case POWER -> Content.MACHINES.get("steam_engine").toStack();
                case PARTS -> new ItemStack(BuiltInRegistries.ITEM.get(Ferroworks.id("iron_gear")));
                case SCIENCE -> Content.PACKS.get(0).toStack();
                case COMBAT -> Content.MACHINES.get("gun_turret").toStack();
                default -> Content.MACHINES.get("assembler").toStack();
            };
        }

        static Group of(Item made) {
            if (made instanceof CardItem || Content.PACKS.stream().anyMatch(p -> p.get() == made)) return SCIENCE;
            if (made instanceof SuitItem || made instanceof GearItem || made instanceof GunItem || made instanceof ThrownItem || Arsenal.ammo(made) != null) return COMBAT;
            if (!(made instanceof MachineItem m)) return PARTS;
            return switch (m.proto().kind()) {
                case BELT, UNDERGROUND, SPLITTER, INSERTER, CHEST, PIPE, TUNNEL, TANK, PUMP, MOVER, VAT -> TRANSPORT;
                case POLE, SOLAR, BATTERY, BOILER, ENGINE, TURBINE, REACTOR, COOLER, HEAT_PIPE, EXCHANGER, COUPLER -> POWER;
                case TURRET, WALL -> COMBAT;
                case CASING -> m.proto().isShield() || m.proto().name().equals("concrete_casing") ? POWER : MACHINES;
                case INNER -> switch (Shape.Cell.valueOf(m.proto().category())) {
                    case SHAFT, BLADE, FUEL, ROD, FIN, CELL, FIREBOX, TUBES, CRANK -> POWER;
                    default -> MACHINES;
                };
                default -> MACHINES;
            };
        }
    }

    /** What the player wants to see. It stays that way for the next machine. */
    private static Group group = Group.ALL;
    private static boolean unfolded;

    private final NodeMenu menu;
    private final Font font;
    /** Height of the line above the recipes. Big machines have no room for it. */
    private final int heading;
    private final List<Group> groups;
    /** Numbers of recipes in the order in which they are shown. */
    private final List<Integer> order = new ArrayList<>();
    private List<Integer> ready = List.of(), later = List.of();
    /** What was typed into the search field. */
    String words = "";
    /** How far the list has been moved up. */
    private int shift;
    private int left, top;

    RecipeList(NodeMenu menu, Font font) {
        this.menu = menu;
        this.font = font;
        heading = menu.listHeight < 48 ? 0 : NodeMenu.HEADING;
        groups = menu.recipes.stream().map(h -> Group.of(made(h.value()))).toList();
        for (int i = 0; i < menu.recipes.size(); i++) order.add(i);
        order.sort(Comparator.<Integer, Group>comparing(groups::get).thenComparing(i -> BuiltInRegistries.ITEM.getId(made(menu.recipes.get(i).value()))));
        update();
    }

    private static Item made(MachineRecipe r) {
        return r.results().isEmpty() ? Items.AIR : r.results().get(0).item();
    }

    void place(int left, int top) {
        this.left = left;
        this.top = top;
    }

    private Research.Tech needed(int recipe) {
        return ResearchedRecipe.needed(Minecraft.getInstance().level, menu.recipes.get(recipe));
    }

    boolean unlocked(int recipe) {
        return ResearchedRecipe.unlocked(Minecraft.getInstance().level, menu.recipes.get(recipe));
    }

    /** Looks again what belongs in the list, after typing, choosing a group or research. */
    void update() {
        List<Integer> now = new ArrayList<>(), then = new ArrayList<>();
        for (int i : order) if (wanted(i)) (unlocked(i) ? now : then).add(i);
        ready = now;
        later = then;
        shift = Mth.clamp(shift, 0, hidden());
    }

    /** Whoever searches wants to find it in any group. */
    private boolean wanted(int recipe) {
        if (!menu.tabs) return true;
        if (words.isBlank()) return group == Group.ALL || groups.get(recipe) == group;
        MachineRecipe r = menu.recipes.get(recipe).value();
        String name = (r.results().isEmpty() ? r.fluidResults().get(0).title() : made(r).getDescription()).getString().toLowerCase(Locale.ROOT);
        for (String word : words.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!name.contains(word)) return false;
        return true;
    }

    // ---- Where things are ----

    private static int rows(List<Integer> list) {
        return (list.size() + COLUMNS - 1) / COLUMNS;
    }

    /** Where the line about research is, counted from the top of the list. */
    private int foldY() {
        return heading + rows(ready) * CELL + 1;
    }

    private int height() {
        return later.isEmpty() ? foldY() : foldY() + FOLD + (unfolded ? rows(later) * CELL : 0);
    }

    private int hidden() {
        return Math.max(0, height() - menu.listHeight);
    }

    private boolean inside(double mouseX, double mouseY) {
        double x = mouseX - left - X, y = mouseY - top - menu.listY;
        return x >= 0 && y >= 0 && x < WIDTH && y < menu.listHeight;
    }

    /** The recipe under the mouse, or -1. */
    int at(double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY)) return -1;
        int column = (int) (mouseX - left - X) / CELL;
        double y = mouseY - top - menu.listY + shift;
        int i = Mth.floor((y - heading) / CELL) * COLUMNS + column;
        if (y >= heading && i < ready.size()) return ready.get(i);
        i = Mth.floor((y - foldY() - FOLD) / CELL) * COLUMNS + column;
        return unfolded && y >= foldY() + FOLD && i < later.size() ? later.get(i) : -1;
    }

    private boolean foldAt(double mouseX, double mouseY) {
        double y = mouseY - top - menu.listY + shift - foldY();
        return !later.isEmpty() && inside(mouseX, mouseY) && y >= 0 && y < FOLD - 1;
    }

    private Group tabAt(double mouseX, double mouseY) {
        double x = mouseX - left - X, y = mouseY - top - menu.listY + 22;
        return menu.tabs && x >= 0 && y >= 0 && y < TAB - 1 && x < Group.values().length * TAB ? Group.values()[(int) x / TAB] : null;
    }

    // ---- Drawing ----

    void render(GuiGraphics g, int mouseX, int mouseY) {
        if (menu.tabs) tabs(g, mouseX, mouseY);
        int x = left + X, y = top + menu.listY;
        g.enableScissor(x, y, x + WIDTH, y + menu.listHeight);
        int at = y - shift, under = at(mouseX, mouseY);
        String title = !ready.isEmpty() ? "ready" : words.isBlank() ? "none" : "no_match";
        if (heading > 0) g.drawString(font, Component.translatable("message.ferroworks.recipes." + title), x, at + 1, FAINT, false);
        cells(g, ready, x, at + heading, under, false);
        if (!later.isEmpty()) {
            int fy = at + foldY();
            g.fill(x, fy, x + WIDTH, fy + FOLD - 1, foldAt(mouseX, mouseY) ? 0xFF4A545E : 0xFF3A424A);
            Component show = Component.translatable("message.ferroworks.recipes." + (unfolded ? "hide" : "show"));
            g.drawString(font, Component.translatable("message.ferroworks.recipes.later", later.size()), x + 4, fy + 3, FAINT, false);
            g.drawString(font, show, x + WIDTH - 5 - font.width(show), fy + 3, LINK, false);
            if (unfolded) cells(g, later, x, fy + FOLD, under, true);
        }
        g.disableScissor();
        if (hidden() == 0) return;
        int h = menu.listHeight, bx = x + WIDTH + 1;
        g.fill(bx, y, bx + 3, y + h, 0xFF1B1F23);
        g.fill(bx, y + h * shift / height(), bx + 3, y + h * (shift + h) / height(), 0xFF8A949E);
    }

    private void cells(GuiGraphics g, List<Integer> list, int x, int y, int under, boolean locked) {
        int chosen = menu.data.get(NodeMenu.RECIPE) - 1, from = top + menu.listY;
        for (int k = 0; k < list.size(); k++) {
            int i = list.get(k), cx = x + k % COLUMNS * CELL, cy = y + k / COLUMNS * CELL;
            if (cy + CELL <= from || cy >= from + menu.listHeight) continue;
            g.fill(cx, cy, cx + 17, cy + 17, i == chosen ? 0xFF4CAF50 : i == under ? 0xFF5C6771 : 0xFF3A424A);
            FluidIcons.recipe(g, menu.recipes.get(i).value(), cx, cy);
            // In front of the item and the drop in its corner.
            if (locked) g.fill(cx, cy, cx + 17, cy + 17, 400, 0xB0606060);
        }
    }

    private void tabs(GuiGraphics g, int mouseX, int mouseY) {
        Group under = tabAt(mouseX, mouseY);
        int y = top + menu.listY - 22;
        for (Group t : Group.values()) {
            int x = left + X + t.ordinal() * TAB;
            g.fill(x, y, x + TAB - 1, y + TAB - 1, 0xFF373737);
            g.fill(x + 1, y + 1, x + TAB - 2, y + TAB - 2, t == group && words.isBlank() ? 0xFF5C6771 : t == under ? 0xFF4A545E : 0xFF343B42);
            if (t == Group.ALL) {
                Component all = Component.translatable("message.ferroworks.recipes.all");
                g.drawString(font, all, x + (TAB - font.width(all)) / 2, y + 6, INK, false);
            } else {
                g.renderItem(t.icon(), x + 1, y + 1);
            }
        }
    }

    void describe(List<Component> to, double mouseX, double mouseY) {
        Group tab = tabAt(mouseX, mouseY);
        if (tab != null) to.add(Component.translatable("message.ferroworks.recipes.group." + tab.name().toLowerCase(Locale.ROOT)));
        int i = at(mouseX, mouseY);
        if (i < 0) return;
        MachineRecipe r = menu.recipes.get(i).value();
        for (MachineRecipe.Part p : r.results()) to.add(line(p));
        for (MachineRecipe.Fluid p : r.fluidResults()) to.add(line(p));
        int strength = menu.number(NodeMenu.STRENGTH), each = r.results().isEmpty() ? r.fluidResults().get(0).amount() : r.results().get(0).count();
        if (strength > 0) to.add(Component.translatable("message.ferroworks.recipes.here", NodeScreen.amount(Math.round(600.0 * strength / 1000 / r.seconds() * each))).withStyle(ChatFormatting.BLUE));
        else to.add(Component.translatable("message.ferroworks.recipe", String.format(Locale.ROOT, "%.1f", r.seconds())));
        for (MachineRecipe.Part p : r.ingredients()) to.add(line(p).copy().withStyle(ChatFormatting.GRAY));
        for (MachineRecipe.Fluid p : r.fluids()) to.add(line(p).copy().withStyle(ChatFormatting.GRAY));
        Research.Tech t = unlocked(i) ? null : needed(i);
        if (t != null) to.add(Component.translatable("message.ferroworks.recipes.needs", Technology.title(t.name())).withStyle(ChatFormatting.RED));
    }

    private static Component line(MachineRecipe.Part p) {
        Component c = Component.literal(p.count() + " × ").append(p.stack().getHoverName());
        return p.percent().isEmpty() ? c : Component.translatable("message.ferroworks.chance", c, p.percent());
    }

    private static Component line(MachineRecipe.Fluid p) {
        return Component.literal(p.amount() + " × ").append(p.title());
    }

    // ---- Input ----

    /** Returns true when the click was for the list itself. Clicks on recipes are up to the screen. */
    boolean click(double mouseX, double mouseY) {
        Group tab = tabAt(mouseX, mouseY);
        boolean fold = foldAt(mouseX, mouseY);
        if (tab != null) {
            group = tab;
            words = "";
            shift = 0;
        } else if (fold) {
            unfolded = !unfolded;
        }
        if (tab != null || fold) update();
        return tab != null || fold;
    }

    void search(String text) {
        words = text;
        shift = 0;
        update();
    }

    boolean scroll(double mouseX, double mouseY, double by) {
        if (hidden() == 0 || !inside(mouseX, mouseY)) return false;
        shift = Mth.clamp(shift - (int) Math.signum(by) * CELL, 0, hidden());
        return true;
    }
}
