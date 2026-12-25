package ferroworks.mod.client;

import ferroworks.core.circuit.Circuits;
import ferroworks.core.circuit.Signals;
import ferroworks.core.node.Combinator;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.net.Packets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The circuit part of a machine window, on a dark steel plate to the right of it: what a combinator does, the circuit
 * condition of a machine, and the signals that come in and go out.
 */
final class CircuitPanel {
    static final int W = 176;
    private static final int ROW = 18;
    private final NodeMenu menu;
    private final Font font;
    private int x, y, h;
    /** Which signal is being chosen: 0 for none, 1 + slot for a constant slot, 10 left, 11 right, 12 out, 13 condition left, 14 condition right. */
    private int picking;
    private int scroll;
    private List<String> choices = List.of();
    /** All signals that can be chosen now, and what the player has typed to find one. */
    private List<String> all = List.of();
    private String search = "";

    CircuitPanel(NodeMenu menu, Font font) {
        this.menu = menu;
        this.font = font;
    }

    void place(int x, int y) {
        this.x = x;
        this.y = y;
    }

    Rect2i area() {
        return new Rect2i(x, y, W, height());
    }

    /** The strip with the title, unless a signal is being chosen there. */
    boolean titleAt(double mx, double my) {
        return picking == 0 && over(mx, my, x, y, W, 17);
    }

    /** Two small lamps for the tab: whether a red and a green wire are joined to this block. */
    void lamps(GuiGraphics g, int lx, int ly) {
        Packets.CircuitState st = state();
        int colors = st == null ? 0 : st.colors();
        if ((colors & 1) != 0) g.fill(lx, ly, lx + 4, ly + 4, 0xFFD93B3B);
        if ((colors & 2) != 0) g.fill(lx, ly + 6, lx + 4, ly + 10, 0xFF35B84B);
    }

    private Packets.CircuitState state() {
        Packets.CircuitState s = ClientFactory.INSTANCE.circuitState;
        return s != null && s.pos() == menu.pos.asLong() ? s : null;
    }

    private Circuits.Setup setup() {
        Packets.CircuitState s = state();
        return Circuits.Setup.parse(s == null ? "" : s.setup());
    }

    private boolean combinator() {
        return menu.proto.kind() == ferroworks.core.Proto.Kind.COMBINATOR;
    }

    private boolean constant() {
        return combinator() && menu.proto.category().isEmpty();
    }

    private boolean decider() {
        return combinator() && menu.proto.category().equals(Combinator.DECIDER);
    }

    private boolean controlled() {
        return !combinator() && switch (menu.proto.kind()) {
            case INSERTER, PUMP, MOVER, CRAFTER, FURNACE, DRILL -> true;
            default -> false;
        };
    }

    private void edit(int action, int index, int value, String signal) {
        PacketDistributor.sendToServer(new Packets.CircuitEdit(menu.pos.asLong(), action, index, value, signal));
    }

    // ---- Drawing ----

    void render(GuiGraphics g, int mouseX, int mouseY) {
        Circuits.Setup s = setup();
        h = height();
        NodeScreen.panel(g, x, y, W, h);
        g.drawString(font, Component.translatable("message.ferroworks.circuit.title"), x + 8, y + 6, 0xFFE0E6EA, false);
        Packets.CircuitState st = state();
        int colors = st == null ? 0 : st.colors();
        g.fill(x + W - 26, y + 6, x + W - 18, y + 14, (colors & 1) != 0 ? 0xFFD93B3B : 0xFF4A2020);
        g.fill(x + W - 15, y + 6, x + W - 7, y + 14, (colors & 2) != 0 ? 0xFF35B84B : 0xFF1E4024);
        int top = y + 22;
        if (constant()) {
            button(g, x + 8, top, 60, 14, s.on ? "circuit.on" : "circuit.off", s.on ? 0xFF7CFC8A : 0xFFFF8A80, mouseX, mouseY);
            top += ROW;
            for (int i = 0; i < Circuits.Setup.SLOTS; i++) {
                signalButton(g, x + 8, top, 70, s.signals[i], mouseX, mouseY);
                NodeScreen.button(g, x + 82, top, 12, 14, over(mouseX, mouseY, x + 82, top, 12, 14));
                g.drawString(font, "-", x + 86, top + 3, 0xFFE0E6EA, false);
                String v = Integer.toString(s.counts[i]);
                g.drawString(font, v, x + 128 - font.width(v) / 2, top + 3, 0xFFFFD54F, false);
                NodeScreen.button(g, x + 156, top, 12, 14, over(mouseX, mouseY, x + 156, top, 12, 14));
                g.drawString(font, "+", x + 159, top + 3, 0xFFE0E6EA, false);
                top += ROW;
            }
        } else if (combinator()) {
            g.drawString(font, Component.translatable("message.ferroworks.circuit.input"), x + 8, top + 3, 0xFFB0BEC5, false);
            signalButton(g, x + 50, top, 70, s.left, mouseX, mouseY);
            NodeScreen.button(g, x + 124, top, 44, 14, over(mouseX, mouseY, x + 124, top, 44, 14));
            String op = decider() ? Circuits.Setup.CMPS[Math.floorMod(s.op, Circuits.Setup.CMPS.length)] : Circuits.Setup.OPS[Math.floorMod(s.op, Circuits.Setup.OPS.length)];
            g.drawString(font, op, x + 146 - font.width(op) / 2, top + 3, 0xFFFFD54F, false);
            top += ROW;
            if (s.rightConst) {
                NodeScreen.button(g, x + 50, top, 12, 14, over(mouseX, mouseY, x + 50, top, 12, 14));
                g.drawString(font, "-", x + 54, top + 3, 0xFFE0E6EA, false);
                String v = Integer.toString(s.constant);
                g.drawString(font, v, x + 86 - font.width(v) / 2, top + 3, 0xFFFFD54F, false);
                NodeScreen.button(g, x + 108, top, 12, 14, over(mouseX, mouseY, x + 108, top, 12, 14));
                g.drawString(font, "+", x + 111, top + 3, 0xFFE0E6EA, false);
            } else {
                signalButton(g, x + 50, top, 70, s.right, mouseX, mouseY);
            }
            button(g, x + 124, top, 44, 14, s.rightConst ? "circuit.number" : "circuit.signal", 0xFFE0E6EA, mouseX, mouseY);
            top += ROW;
            g.drawString(font, Component.translatable("message.ferroworks.circuit.output"), x + 8, top + 3, 0xFFB0BEC5, false);
            signalButton(g, x + 50, top, 70, s.out, mouseX, mouseY);
            if (decider()) button(g, x + 124, top, 44, 14, s.copy ? "circuit.count" : "circuit.one", 0xFFE0E6EA, mouseX, mouseY);
            top += ROW + 2;
        }
        if (controlled()) {
            button(g, x + 8, top, 160, 14, s.condition ? "circuit.condition.on" : "circuit.condition.off", s.condition ? 0xFF7CFC8A : 0xFFB0BEC5, mouseX, mouseY);
            top += ROW;
            if (s.condition) {
                signalButton(g, x + 8, top, 64, s.condLeft, mouseX, mouseY);
                NodeScreen.button(g, x + 76, top, 30, 14, over(mouseX, mouseY, x + 76, top, 30, 14));
                String cmp = Circuits.Setup.CMPS[Math.floorMod(s.cmp, Circuits.Setup.CMPS.length)];
                g.drawString(font, cmp, x + 91 - font.width(cmp) / 2, top + 3, 0xFFFFD54F, false);
                if (s.condRightConst) {
                    String v = Integer.toString(s.condConstant);
                    g.drawString(font, v, x + 132 - font.width(v) / 2, top + 3, 0xFFFFD54F, false);
                } else {
                    signalButton(g, x + 110, top, 58, s.condRight, mouseX, mouseY);
                }
                top += ROW;
                NodeScreen.button(g, x + 8, top, 12, 14, over(mouseX, mouseY, x + 8, top, 12, 14));
                g.drawString(font, "-", x + 12, top + 3, 0xFFE0E6EA, false);
                NodeScreen.button(g, x + 24, top, 12, 14, over(mouseX, mouseY, x + 24, top, 12, 14));
                g.drawString(font, "+", x + 27, top + 3, 0xFFE0E6EA, false);
                button(g, x + 110, top, 58, 14, s.condRightConst ? "circuit.number" : "circuit.signal", 0xFFE0E6EA, mouseX, mouseY);
                top += ROW;
                boolean enabled = st == null || st.enabled();
                g.drawString(font, Component.translatable(enabled ? "message.ferroworks.circuit.enabled" : "message.ferroworks.circuit.disabled"),
                        x + 8, top + 2, enabled ? 0xFF7CFC8A : 0xFFFF8A80, false);
                top += 12;
            }
        }
        top = signals(g, top, "circuit.signals.in", st == null ? List.of() : st.inNames(), st == null ? new int[0] : st.inValues());
        if (combinator()) signals(g, top, "circuit.signals.out", st == null ? List.of() : st.outNames(), st == null ? new int[0] : st.outValues());
        if (picking != 0) picker(g, mouseX, mouseY);
    }

    private int signals(GuiGraphics g, int top, String title, List<String> names, int[] values) {
        g.drawString(font, Component.translatable("message.ferroworks." + title), x + 8, top + 2, 0xFFB0BEC5, false);
        top += 12;
        if (names.isEmpty()) {
            g.drawString(font, Component.translatable("message.ferroworks.circuit.signals.none"), x + 12, top, 0xFF78848E, false);
            return top + 11;
        }
        for (int i = 0; i < names.size() && i < 6; i++) {
            icon(g, names.get(i), x + 10, top - 4);
            String name = label(names.get(i)).getString();
            if (font.width(name) > 110) name = font.plainSubstrByWidth(name, 104) + "…";
            g.drawString(font, name, x + 28, top, 0xFFE0E6EA, false);
            String v = Integer.toString(values[i]);
            g.drawString(font, v, x + W - 8 - font.width(v), top, 0xFFFFD54F, false);
            top += 11;
        }
        if (names.size() > 6) {
            g.drawString(font, Component.translatable("message.ferroworks.circuit.signals.more", names.size() - 6), x + 12, top, 0xFF78848E, false);
            top += 11;
        }
        return top;
    }

    private int height() {
        Packets.CircuitState st = state();
        Circuits.Setup s = setup();
        int h = 22;
        if (constant()) h += ROW * (1 + Circuits.Setup.SLOTS);
        else if (combinator()) h += ROW * 3 + 2;
        if (controlled()) h += ROW + (s.condition ? ROW * 2 + 12 : 0);
        h += listHeight(st == null ? 0 : st.inNames().size());
        if (combinator()) h += listHeight(st == null ? 0 : st.outNames().size());
        return Math.max(h + 6, picking != 0 ? 22 + 9 * ROW : 0);
    }

    private static int listHeight(int n) {
        return 12 + (n == 0 ? 11 : Math.min(n, 6) * 11 + (n > 6 ? 11 : 0));
    }

    private void button(GuiGraphics g, int bx, int by, int w, int h, String key, int color, int mouseX, int mouseY) {
        NodeScreen.button(g, bx, by, w, h, over(mouseX, mouseY, bx, by, w, h));
        Component text = Component.translatable("message.ferroworks." + key);
        g.drawString(font, text, bx + (w - font.width(text)) / 2, by + 3, color, false);
    }

    private void signalButton(GuiGraphics g, int bx, int by, int w, String signal, int mouseX, int mouseY) {
        NodeScreen.button(g, bx, by, w, 14, over(mouseX, mouseY, bx, by, w, 14));
        if (signal.isEmpty()) {
            Component none = Component.translatable("message.ferroworks.circuit.choose");
            g.drawString(font, none, bx + (w - font.width(none)) / 2, by + 3, 0xFF78848E, false);
            return;
        }
        icon(g, signal, bx + 1, by - 1);
        String name = label(signal).getString();
        if (font.width(name) > w - 20) name = font.plainSubstrByWidth(name, w - 24) + "…";
        g.drawString(font, name, bx + 19, by + 3, 0xFFE0E6EA, false);
    }

    private void icon(GuiGraphics g, String signal, int ix, int iy) {
        ItemStack stack = stack(signal);
        if (!stack.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(ix, iy, 0);
            g.pose().scale(0.9F, 0.9F, 1);
            g.renderItem(stack, 0, 0);
            g.pose().popPose();
        } else {
            int color = Signals.isFluid(signal) ? Content.FLUID_COLORS.getOrDefault(Signals.plain(signal), 0xFF3F76E4) : 0xFF90A4AE;
            g.fill(ix + 3, iy + 3, ix + 14, iy + 14, color | 0xFF000000);
        }
    }

    static ItemStack stack(String signal) {
        if (signal.isEmpty() || Signals.isFluid(signal)) return ItemStack.EMPTY;
        if (Signals.isVirtual(signal)) {
            String plain = Signals.plain(signal);
            ResourceLocation id = ResourceLocation.tryParse("ferroworks:" + plain + "_wire");
            return ItemStack.EMPTY;
        }
        ResourceLocation id = ResourceLocation.tryParse(signal);
        if (id == null) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(id);
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    static Component label(String signal) {
        if (signal.isEmpty()) return Component.translatable("message.ferroworks.circuit.choose");
        if (Signals.isVirtual(signal)) return Component.translatableWithFallback("message.ferroworks.signal." + Signals.plain(signal), "Signal " + Signals.plain(signal).toUpperCase(Locale.ROOT));
        if (Signals.isFluid(signal)) {
            String plain = Signals.plain(signal);
            return Component.translatableWithFallback("fluid.ferroworks." + plain, Component.translatableWithFallback("fluid.minecraft." + plain, plain).getString());
        }
        ItemStack s = stack(signal);
        return s.isEmpty() ? Component.literal(signal) : s.getHoverName();
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---- Picking a signal ----

    private List<String> allSignals(boolean special) {
        List<String> list = new ArrayList<>();
        for (String v : Signals.VIRTUALS) if (special || !Signals.isSpecial(v)) list.add(v);
        for (String f : Content.FLUIDS) list.add(Signals.fluid(f));
        // What a factory works with comes before the items of the game and of other mods.
        for (boolean own : new boolean[] {true, false}) for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (item != Items.AIR && id.getNamespace().equals(Ferroworks.ID) == own) list.add(id.toString());
        }
        return list;
    }

    private void picker(GuiGraphics g, int mouseX, int mouseY) {
        // Above the item pictures of what lies behind it.
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        NodeScreen.panel(g, x, y, W, 22 + 9 * ROW);
        if (search.isEmpty()) g.drawString(font, Component.translatable("message.ferroworks.circuit.search"), x + 8, y + 6, 0xFF78848E, false);
        else g.drawString(font, font.plainSubstrByWidth(search, W - 28 - clearWidth(), true) + "_", x + 8, y + 6, 0xFFE0E6EA, false);
        g.drawString(font, Component.translatable("message.ferroworks.circuit.clear").withStyle(ChatFormatting.GRAY), x + W - 8 - clearWidth(), y + 6, 0xFFB0BEC5, false);
        for (int i = 0; i < 9; i++) {
            int at = scroll + i;
            if (at >= choices.size()) break;
            int ry = y + 20 + i * ROW;
            boolean hover = over(mouseX, mouseY, x + 6, ry, W - 12, ROW - 1);
            if (hover) g.fill(x + 6, ry, x + W - 6, ry + ROW - 1, 0x40FFFFFF);
            icon(g, choices.get(at), x + 8, ry);
            String name = label(choices.get(at)).getString();
            if (font.width(name) > W - 36) name = font.plainSubstrByWidth(name, W - 40) + "…";
            g.drawString(font, name, x + 28, ry + 4, 0xFFE0E6EA, false);
        }
        g.pose().popPose();
    }

    private int clearWidth() {
        return font.width(Component.translatable("message.ferroworks.circuit.clear"));
    }

    /** Shows only signals with all of the typed words in their name or id. */
    private void find(String text) {
        search = text;
        scroll = 0;
        String[] words = text.toLowerCase(Locale.ROOT).strip().split("\\s+");
        choices = text.isBlank() ? all : all.stream().filter(s -> {
            String name = label(s).getString().toLowerCase(Locale.ROOT) + " " + s;
            for (String w : words) if (!name.contains(w)) return false;
            return true;
        }).toList();
    }

    /** A typed letter. Returns true while a signal is being chosen. */
    boolean typed(char c) {
        if (picking == 0) return false;
        if (StringUtil.isAllowedChatCharacter(c) && search.length() < 40) find(search + c);
        return true;
    }

    /** A pressed key. While a signal is being chosen, all keys belong to the search. */
    boolean key(int key) {
        if (picking == 0) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE) picking = 0;
        else if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) find(search.substring(0, search.length() - 1));
        else if (key == GLFW.GLFW_KEY_ENTER && !search.isBlank() && !choices.isEmpty()) choose(choices.get(0));
        return true;
    }

    boolean scroll(double mx, double my, double dy) {
        if (picking == 0 || !over(mx, my, x, y, W, 22 + 9 * ROW)) return false;
        scroll = Math.max(0, Math.min(Math.max(0, choices.size() - 9), scroll - (int) Math.signum(dy) * (Screen.hasShiftDown() ? 9 : 1)));
        return true;
    }

    private void pick(int what, boolean special) {
        picking = what;
        all = allSignals(special);
        find("");
    }

    /** Returns true when the click was for this panel. */
    boolean click(double mx, double my, int button) {
        if (picking != 0) {
            if (!over(mx, my, x, y, W, 22 + 9 * ROW)) {
                picking = 0;
                return false;
            }
            if (my < y + 18) {
                if (mx >= x + W - 12 - clearWidth()) choose("");
                return true;
            }
            int i = (int) ((my - (y + 20)) / ROW);
            if (my >= y + 20 && i >= 0 && i < 9 && scroll + i < choices.size()) choose(choices.get(scroll + i));
            return true;
        }
        if (!over(mx, my, x, y, W, height())) return false;
        Circuits.Setup s = setup();
        int step = button == 1 ? -1 : 1;
        int big = Screen.hasShiftDown() ? 10 : 1;
        int top = y + 22;
        if (constant()) {
            if (over(mx, my, x + 8, top, 60, 14)) edit(NodeMenu.C_ON, 0, 0, "");
            top += ROW;
            for (int i = 0; i < Circuits.Setup.SLOTS; i++) {
                if (over(mx, my, x + 8, top, 70, 14)) pick(1 + i, false);
                if (over(mx, my, x + 82, top, 12, 14)) edit(NodeMenu.C_SLOT_ADD, i, -step * big, "");
                if (over(mx, my, x + 156, top, 12, 14)) edit(NodeMenu.C_SLOT_ADD, i, step * big, "");
                top += ROW;
            }
            return true;
        }
        if (combinator()) {
            if (over(mx, my, x + 50, top, 70, 14)) pick(10, true);
            if (over(mx, my, x + 124, top, 44, 14)) edit(NodeMenu.C_OP, 0, step, "");
            top += ROW;
            if (s.rightConst) {
                if (over(mx, my, x + 50, top, 12, 14)) edit(NodeMenu.C_CONST_ADD, 0, -step * big, "");
                if (over(mx, my, x + 108, top, 12, 14)) edit(NodeMenu.C_CONST_ADD, 0, step * big, "");
            } else if (over(mx, my, x + 50, top, 70, 14)) pick(11, true);
            if (over(mx, my, x + 124, top, 44, 14)) edit(NodeMenu.C_RIGHT_CONST, 0, 0, "");
            top += ROW;
            if (over(mx, my, x + 50, top, 70, 14)) pick(12, !decider());
            if (decider() && over(mx, my, x + 124, top, 44, 14)) edit(NodeMenu.C_COPY, 0, 0, "");
            top += ROW + 2;
        }
        if (controlled()) {
            if (over(mx, my, x + 8, top, 160, 14)) edit(NodeMenu.C_CONDITION, 0, 0, "");
            top += ROW;
            if (s.condition) {
                if (over(mx, my, x + 8, top, 64, 14)) pick(13, true);
                if (over(mx, my, x + 76, top, 30, 14)) edit(NodeMenu.C_COND_CMP, 0, step, "");
                if (!s.condRightConst && over(mx, my, x + 110, top, 58, 14)) pick(14, false);
                top += ROW;
                if (over(mx, my, x + 8, top, 12, 14)) edit(NodeMenu.C_COND_ADD, 0, -big, "");
                if (over(mx, my, x + 24, top, 12, 14)) edit(NodeMenu.C_COND_ADD, 0, big, "");
                if (over(mx, my, x + 110, top, 58, 14)) edit(NodeMenu.C_COND_CONST, 0, 0, "");
            }
        }
        return true;
    }

    private void choose(String signal) {
        switch (picking) {
            case 10 -> edit(NodeMenu.C_LEFT, 0, 0, signal);
            case 11 -> edit(NodeMenu.C_RIGHT, 0, 0, signal);
            case 12 -> edit(NodeMenu.C_OUT, 0, 0, signal);
            case 13 -> edit(NodeMenu.C_COND_LEFT, 0, 0, signal);
            case 14 -> edit(NodeMenu.C_COND_RIGHT, 0, 0, signal);
            default -> {
                if (picking >= 1 && picking <= Circuits.Setup.SLOTS) edit(NodeMenu.C_SLOT_SIGNAL, picking - 1, 0, signal);
            }
        }
        picking = 0;
    }
}
