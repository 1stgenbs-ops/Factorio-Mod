package ferroworks.mod.client;

import ferroworks.core.rail.Train;
import ferroworks.mod.menu.TrainMenu;
import ferroworks.mod.net.Packets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** Dark-steel window of a locomotive, wagon or train stop. */
public final class TrainScreen extends AbstractContainerScreen<TrainMenu> {
    private static final int PANEL = 0xFF2E343A, LIGHT = 0xFF6A747E, DARK = 0xFF0D0F11, SLOT = 0xFF1B1F23, INK = 0xE4E8EC;
    private EditBox text;
    /** Which schedule line the text field edits, or -1 for a new stop, or -2 for the name of a train stop. */
    private int editing = -1;

    public TrainScreen(TrainMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = menu.width;
        imageHeight = menu.top + 82;
    }

    public static Packets.TrainState state;

    @Override
    protected void init() {
        super.init();
        if (menu.kind == TrainMenu.LOCOMOTIVE || menu.kind == TrainMenu.STOP) {
            text = new EditBox(font, leftPos + (menu.kind == TrainMenu.STOP ? 8 : 40), topPos + (menu.kind == TrainMenu.STOP ? 22 : 128), 90, 14, Component.translatable("message.ferroworks.train.name"));
            text.setMaxLength(40);
            text.setHint(Component.translatable(menu.kind == TrainMenu.STOP ? "message.ferroworks.train.name" : "message.ferroworks.train.add_stop").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            addRenderableWidget(text);
            if (menu.kind == TrainMenu.STOP) editing = -2;
        }
    }

    private void send(int action, int index, int value, String text) {
        PacketDistributor.sendToServer(new Packets.TrainEdit(action, index, value, text));
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        g.fill(x, y, x + imageWidth, y + 1, LIGHT);
        g.fill(x, y, x + 1, y + imageHeight, LIGHT);
        g.fill(x, y + imageHeight - 1, x + imageWidth, y + imageHeight, DARK);
        g.fill(x + imageWidth - 1, y, x + imageWidth, y + imageHeight, DARK);
        int left = (imageWidth - 9 * 18) / 2 + 1;
        for (int i = 0; i < 27; i++) slot(g, x + left + i % 9 * 18, y + menu.top + i / 9 * 18);
        for (int i = 0; i < 9; i++) slot(g, x + left + i * 18, y + menu.top + 58);
        if (menu.kind == TrainMenu.CARGO) for (int i = 0; i < 40; i++) slot(g, x + 8 + i % 8 * 18, y + 18 + i / 8 * 18);
        if (menu.kind == TrainMenu.LOCOMOTIVE) {
            slot(g, x + 8, y + 20);
            // Fuel gauge.
            int fuel = menu.number(TrainMenu.FUEL);
            g.fill(x + 8, y + 42, x + 26, y + 46, DARK);
            g.fill(x + 8, y + 42, x + 8 + Math.min(18, fuel % 1000 * 18 / 999), y + 46, 0xFFE08A2E);
        }
        if (menu.kind == TrainMenu.FLUID) {
            int amount = menu.number(TrainMenu.AMOUNT), cap = Math.max(1, menu.number(TrainMenu.CAPACITY));
            g.fill(x + 70, y + 22, x + 106, y + 92, DARK);
            int h = Math.min(68, amount * 68 / cap);
            g.fill(x + 72, y + 90 - h, x + 104, y + 90, 0xFF3E7CB8);
        }
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, DARK);
        g.fill(x, y, x + 16, y + 16, SLOT);
    }

    private void button(GuiGraphics g, int x, int y, int w, String label, int mouseX, int mouseY) {
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 12;
        g.fill(x, y, x + w, y + 12, over ? 0xFF4A5560 : 0xFF3A424A);
        g.drawCenteredString(font, label, x + w / 2, y + 2, INK);
    }

    private boolean hit(int x, int y, int w, double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + 12;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, INK, false);
        g.drawString(font, playerInventoryTitle, 8, menu.top + 3, INK, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int x = leftPos, y = topPos;
        Packets.TrainState st = state;
        if (menu.kind == TrainMenu.LOCOMOTIVE) {
            boolean auto = menu.number(TrainMenu.AUTO) == 1;
            button(g, x + 40, y + 18, 60, Component.translatable(auto ? "message.ferroworks.train.automatic" : "message.ferroworks.train.manual").getString(), mouseX, mouseY);
            if (!auto) button(g, x + 104, y + 18, 64, Component.translatable("message.ferroworks.train.next").getString(), mouseX, mouseY);
            String status = st == null ? "" : st.status();
            g.drawString(font, status, x + 40, y + 34, 0xFFF0B030, false);
            g.drawString(font, Component.translatable("message.ferroworks.train.schedule"), x + 40, y + 46, INK, false);
            if (st != null) {
                for (int i = 0; i < st.stops().size() && i < 6; i++) {
                    int ly = y + 57 + i * 11;
                    boolean current = menu.number(TrainMenu.INDEX) == i;
                    String wait = Component.translatable("message.ferroworks.train.wait." + Train.Wait.values()[st.waits()[i]].name().toLowerCase()).getString();
                    if (Train.Wait.values()[st.waits()[i]] == Train.Wait.TIME || Train.Wait.values()[st.waits()[i]] == Train.Wait.INACTIVITY) wait += " " + st.seconds()[i] + "s";
                    g.drawString(font, (current ? "> " : "") + st.stops().get(i), x + 40, ly, current ? 0xFF7DDC84 : INK, false);
                    g.drawString(font, wait, x + 104, ly, 0xFFA7B0B8, false);
                    g.drawString(font, "x", x + 164, ly, 0xFFFF7A72, false);
                }
            }
            button(g, x + 134, y + 128, 34, "+", mouseX, mouseY);
        } else if (menu.kind == TrainMenu.STOP) {
            if (st != null && text != null && !text.isFocused() && !st.name().equals(text.getValue()) && editing == -2 && !typed) text.setValue(st.name());
            g.drawString(font, st == null ? "" : st.train(), x + 8, y + 44, INK, false);
            g.drawString(font, st == null ? "" : st.status(), x + 8, y + 58, 0xFFF0B030, false);
            button(g, x + 104, y + 23, 40, Component.translatable("message.ferroworks.train.set").getString(), mouseX, mouseY);
        } else if (menu.kind == TrainMenu.FLUID) {
            g.drawString(font, menu.number(TrainMenu.AMOUNT) + " / " + menu.number(TrainMenu.CAPACITY) + " B", x + 8, y + 40, INK, false);
            g.drawString(font, Component.translatable(menu.number(TrainMenu.PARKED) == 1 ? "message.ferroworks.train.parked" : "message.ferroworks.train.not_parked"), x + 8, y + 54, 0xFFA7B0B8, false);
        } else if (menu.kind == TrainMenu.CARGO) {
            g.drawString(font, Component.translatable(menu.number(TrainMenu.PARKED) == 1 ? "message.ferroworks.train.parked" : "message.ferroworks.train.not_parked"), x + 8, y + menu.top - 12, 0xFFA7B0B8, false);
        }
        renderTooltip(g, mouseX, mouseY);
    }

    private boolean typed;

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = leftPos, y = topPos;
        if (button == 0 && menu.kind == TrainMenu.LOCOMOTIVE) {
            if (hit(x + 40, y + 18, 60, mx, my)) {
                send(TrainMenu.A_AUTO, 0, 0, "");
                return true;
            }
            if (menu.number(TrainMenu.AUTO) == 0 && hit(x + 104, y + 18, 64, mx, my)) {
                send(TrainMenu.A_STEP, 0, 0, "");
                return true;
            }
            if (hit(x + 134, y + 128, 34, mx, my) && text != null) {
                send(TrainMenu.A_ADD, 0, 0, text.getValue());
                text.setValue("");
                return true;
            }
            Packets.TrainState st = state;
            if (st != null) for (int i = 0; i < st.stops().size() && i < 6; i++) {
                int ly = y + 57 + i * 11;
                if (my >= ly && my < ly + 10) {
                    if (mx >= x + 162 && mx < x + 172) {
                        send(TrainMenu.A_REMOVE, i, 0, "");
                        return true;
                    }
                    if (mx >= x + 104 && mx < x + 160) {
                        send(TrainMenu.A_WAIT, i, 0, "");
                        return true;
                    }
                    if (mx >= x + 40 && mx < x + 102 && text != null) {
                        editing = i;
                        text.setValue(st.stops().get(i));
                        return true;
                    }
                }
            }
        }
        if (button == 0 && menu.kind == TrainMenu.STOP && hit(x + 104, y + 23, 40, mx, my) && text != null) {
            send(TrainMenu.A_NAME, 0, 0, text.getValue());
            return true;
        }
        if (button == 1 && menu.kind == TrainMenu.LOCOMOTIVE && state != null) {
            for (int i = 0; i < state.stops().size() && i < 6; i++) {
                int ly = y + 57 + i * 11;
                if (my >= ly && my < ly + 10 && mx >= x + 104 && mx < x + 160) {
                    send(TrainMenu.A_SECONDS, i, hasShiftDown() ? -5 : 5, "");
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (text != null && text.isFocused()) {
            typed = true;
            if (key == 257 || key == 335) {
                if (menu.kind == TrainMenu.STOP) send(TrainMenu.A_NAME, 0, 0, text.getValue());
                else if (editing >= 0) {
                    send(TrainMenu.A_RENAME, editing, 0, text.getValue());
                    editing = -1;
                    text.setValue("");
                } else {
                    send(TrainMenu.A_ADD, 0, 0, text.getValue());
                    text.setValue("");
                }
                return true;
            }
            if (key != 256) {
                text.keyPressed(key, scan, mods);
                return true;
            }
        }
        return super.keyPressed(key, scan, mods);
    }
}
