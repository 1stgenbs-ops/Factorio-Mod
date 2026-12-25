package ferroworks.mod.client;

import ferroworks.core.robot.LogisticChest;
import ferroworks.core.robot.LogisticChest.Role;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Beside the window of a logistic chest: what it asks for, what robots may do with it, and whether they come here at all. */
final class RobotPanel {
    static final int WIDTH = 124;
    private static final int COLUMNS = 6, CELL = 19, TOP = 20, ROWS = LogisticChest.REQUESTS / COLUMNS, AMOUNT_Y = TOP + ROWS * CELL + 4, RULE = 13;

    private final NodeMenu menu;
    private final Font font;
    private final Role role;
    /** Sends the number of a button to the server. */
    private final IntConsumer press;
    private int x, y;
    /** The request whose amount can be typed, or -1. */
    private int chosen = -1;
    private EditBox amount;

    RobotPanel(NodeMenu menu, Font font, IntConsumer press) {
        this.menu = menu;
        this.font = font;
        this.press = press;
        role = menu.role();
    }

    /** Returns the field for the amount, or null for chests that ask for nothing. */
    EditBox place(int left, int top) {
        x = left;
        y = top;
        if (!role.asks()) return null;
        amount = new EditBox(font, x + 66, y + AMOUNT_Y + 1, 50, 12, text("amount"));
        amount.setFilter(s -> s.length() <= 4 && s.chars().allMatch(Character::isDigit));
        update();
        return amount;
    }

    private static Component text(String key, Object... with) {
        return Component.translatable("message.ferroworks.robots." + key, with);
    }

    private List<Integer> rules() {
        return role == Role.REQUESTER ? List.of(0, 1) : role == Role.BUFFER ? List.of(1) : List.of();
    }

    private int stateY() {
        return role.asks() ? AMOUNT_Y + 19 + rules().size() * RULE : role == Role.STORAGE ? TOP + 24 : TOP;
    }

    private boolean served() {
        return menu.data.get(NodeMenu.SERVED) == 1;
    }

    private List<FormattedCharSequence> state() {
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (!role.asks() && role != Role.STORAGE) lines.addAll(font.split(text("chest." + role.category()), WIDTH - 12));
        lines.addAll(font.split(text(served() ? "served" : "no_port"), WIDTH - 12));
        return lines;
    }

    Rect2i area() {
        return new Rect2i(x, y, WIDTH, stateY() + state().size() * 10 + 6);
    }

    /** The places that items can be put into: requests, or the filter of a storage chest. */
    List<Rect2i> places() {
        List<Rect2i> to = new ArrayList<>();
        if (role.asks()) for (int i = 0; i < LogisticChest.REQUESTS; i++) to.add(new Rect2i(x + 5 + i % COLUMNS * CELL, y + TOP + i / COLUMNS * CELL, 18, 18));
        else if (role == Role.STORAGE) to.add(new Rect2i(x + 5, y + TOP, 18, 18));
        return to;
    }

    private int placeAt(double mouseX, double mouseY) {
        List<Rect2i> all = places();
        for (int i = 0; i < all.size(); i++) if (all.get(i).contains(Mth.floor(mouseX), Mth.floor(mouseY))) return i;
        return -1;
    }

    private int ruleAt(double mouseX, double mouseY) {
        int i = Mth.floor((mouseY - y - AMOUNT_Y - 18) / RULE);
        return mouseX >= x + 5 && mouseX < x + WIDTH - 5 && i >= 0 && i < rules().size() ? rules().get(i) : -1;
    }

    /** Puts an item into one of the places. Air clears it. */
    void put(int place, Item item) {
        if (role == Role.STORAGE) {
            press.accept(NodeMenu.filterButton(item));
            return;
        }
        commit();
        chosen = item == Items.AIR ? -1 : place;
        press.accept(NodeMenu.requestButton(place, item));
    }

    private int asked(int place) {
        return menu.data.get(NodeMenu.AMOUNTS + place);
    }

    private void change(int place, int to) {
        to = Mth.clamp(to, 1, LogisticChest.MOST);
        if (to == asked(place)) return;
        // Shown at once, so that turning the wheel quickly counts every step.
        menu.data.set(NodeMenu.AMOUNTS + place, to);
        press.accept(NodeMenu.amountButton(place, to));
    }

    // ---- Drawing ----

    /** An amount in at most three letters. */
    private static String shortened(int n) {
        return n < 1000 ? String.valueOf(n) : n % 1000 < 100 ? n / 1000 + "k" : String.format(Locale.ROOT, "%.1fk", Math.floor(n / 100.0) / 10);
    }

    /** Long numbers are written smaller, so that neighbours do not run together. */
    private void amount(GuiGraphics g, String n, int right, int bottom) {
        float size = n.length() < 3 ? 1 : 0.75F;
        g.pose().pushPose();
        g.pose().translate(right - font.width(n) * size + 1, bottom - 9 * size, 200);
        g.pose().scale(size, size, 1);
        g.drawString(font, n, 0, 0, 0xFFFFFF, true);
        g.pose().popPose();
    }

    void render(GuiGraphics g, int mouseX, int mouseY) {
        Rect2i area = area();
        NodeScreen.panel(g, x, y, WIDTH, area.getHeight());
        g.drawString(font, text(role.asks() ? "asks" : role == Role.STORAGE ? "only" : "title"), x + 6, y + 7, NodeScreen.INK, false);
        List<Rect2i> places = places();
        int under = placeAt(mouseX, mouseY);
        for (int i = 0; i < places.size(); i++) {
            Rect2i p = places.get(i);
            Item item = role == Role.STORAGE ? menu.what() : menu.wants(i);
            NodeScreen.well(g, p.getX(), p.getY());
            if (i == chosen) g.renderOutline(p.getX(), p.getY(), 18, 18, 0xFFF0B030);
            if (item != Items.AIR) {
                ItemStack s = new ItemStack(item);
                g.renderItem(s, p.getX() + 1, p.getY() + 1);
                if (role.asks()) amount(g, shortened(asked(i)), p.getX() + 17, p.getY() + 18);
            }
            if (i == under) g.fill(p.getX() + 1, p.getY() + 1, p.getX() + 17, p.getY() + 17, 300, 0x60FFFFFF);
        }
        if (role == Role.STORAGE) {
            List<FormattedCharSequence> what = font.split(menu.what() == Items.AIR ? text("anything") : menu.what().getDescription(), WIDTH - 34);
            for (int i = 0; i < Math.min(2, what.size()); i++) g.drawString(font, what.get(i), x + 28, y + TOP + (what.size() == 1 ? 5 : i * 9), NodeScreen.FAINT, false);
        }
        if (role.asks()) g.drawString(font, text("amount"), x + 6, y + AMOUNT_Y + 3, chosen >= 0 ? NodeScreen.INK : NodeScreen.PALE, false);
        List<Integer> rules = rules();
        for (int i = 0; i < rules.size(); i++) {
            int ry = y + AMOUNT_Y + 18 + i * RULE;
            NodeScreen.button(g, x + 5, ry, 11, 11, ruleAt(mouseX, mouseY) == rules.get(i));
            if ((menu.data.get(NodeMenu.RULES) >> rules.get(i) & 1) != 0) g.fill(x + 8, ry + 3, x + 13, ry + 8, NodeScreen.GOOD);
            g.drawString(font, text("rule." + rules.get(i)), x + 20, ry + 2, NodeScreen.INK, false);
        }
        List<FormattedCharSequence> state = state();
        for (int i = 0; i < state.size(); i++) g.drawString(font, state.get(i), x + 6, y + stateY() + i * 10, served() ? NodeScreen.FAINT : NodeScreen.BAD, false);
    }

    void describe(List<Component> to, double mouseX, double mouseY) {
        int place = placeAt(mouseX, mouseY), rule = ruleAt(mouseX, mouseY);
        if (rule >= 0) to.add(text("rule." + rule + ".help"));
        if (place < 0) return;
        Item item = role == Role.STORAGE ? menu.what() : menu.wants(place);
        if (item != Items.AIR) to.add(role.asks() ? text("wants", item.getDescription(), String.format(Locale.ROOT, "%,d", asked(place))) : item.getDescription());
        for (String line : item == Items.AIR ? List.of("put") : role.asks() ? List.of("wheel", "clear") : List.of("clear")) to.add(text("help." + line).copy().withStyle(ChatFormatting.GRAY));
    }

    // ---- Input ----

    /** The amount in the field follows what the chest asks for, unless somebody is typing. */
    void update() {
        if (amount == null) return;
        if (chosen >= 0 && !amount.isFocused() && menu.wants(chosen) == Items.AIR && asked(chosen) == 0 && !amount.getValue().isEmpty()) chosen = -1;
        amount.setEditable(chosen >= 0);
        amount.active = chosen >= 0;
        if (amount.isFocused()) return;
        String now = chosen < 0 || asked(chosen) == 0 ? "" : String.valueOf(asked(chosen));
        if (!amount.getValue().equals(now)) amount.setValue(now);
    }

    /** Uses the number that was typed. */
    void commit() {
        if (amount == null || !amount.isFocused()) return;
        if (chosen >= 0 && !amount.getValue().isEmpty() && menu.wants(chosen) != Items.AIR) change(chosen, Integer.parseInt(amount.getValue()));
        amount.setFocused(false);
        update();
    }

    /** Returns false when nothing here was clicked. */
    boolean click(double mouseX, double mouseY, int button) {
        int place = placeAt(mouseX, mouseY), rule = ruleAt(mouseX, mouseY);
        if (rule >= 0) press.accept(NodeMenu.ruleButton(rule));
        if (place < 0) return rule >= 0;
        ItemStack held = menu.getCarried();
        boolean filled = (role == Role.STORAGE ? menu.what() : menu.wants(place)) != Items.AIR;
        if (!held.isEmpty()) {
            put(place, held.getItem());
        } else if (filled && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            put(place, Items.AIR);
        } else if (filled && role.asks()) {
            commit();
            chosen = place;
            update();
        }
        return true;
    }

    boolean scroll(double mouseX, double mouseY, double by) {
        int place = placeAt(mouseX, mouseY);
        if (place < 0 || !role.asks() || by == 0 || menu.wants(place) == Items.AIR) return area().contains((int) mouseX, (int) mouseY);
        int step = Screen.hasControlDown() ? menu.wants(place).getDefaultMaxStackSize() : Screen.hasShiftDown() ? 10 : 1, now = asked(place);
        // From 1 to 10 and not to 11.
        change(place, by > 0 ? (step > 1 && now == 1 ? step : now + step) : now - step);
        return true;
    }

    /** While somebody types an amount, keys such as that of the inventory do nothing else. */
    boolean key(int key, int scan, int modifiers) {
        if (amount == null || !amount.isFocused() || key == GLFW.GLFW_KEY_ESCAPE) return false;
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) commit();
        else amount.keyPressed(key, scan, modifiers);
        return true;
    }
}
