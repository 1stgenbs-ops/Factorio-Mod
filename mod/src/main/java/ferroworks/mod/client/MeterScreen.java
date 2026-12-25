package ferroworks.mod.client;

import ferroworks.core.swarm.Cell;
import ferroworks.mod.net.Packets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A map of the pollution around the player, with what its colours mean beside it. North is up. */
final class MeterScreen extends Screen {
    private static final int CELL = 7, SIDE = 92, TOP = 18, BOTTOM = 8;
    /** Units at which a cell is drawn in the strongest colour. */
    private static final int FULL = 150;
    private static final int CLEAN = 0xFF2E3A34, TEXT = 0xFFFFFF, FAINT = 0xC0C6CC;
    /** Cells along the line that shows the scale. */
    private static final int RULER = 5;

    private final Packets.Meter data;

    MeterScreen(Packets.Meter data) {
        super(Component.translatable("item.ferroworks.pollution_meter"));
        this.data = data;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int side() {
        return data.size() * CELL;
    }

    private int left() {
        return (width - side() - SIDE - 8) / 2;
    }

    private int top() {
        return (height - side() - TOP - BOTTOM) / 2 + TOP;
    }

    private static Component text(String key, Object... with) {
        return Component.translatable("message.ferroworks.meter." + key, with);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        int side = side(), x = left(), y = top();
        g.fill(x - 8, y - TOP, x + side + SIDE + 8, y + side + BOTTOM, 0xF0202428);
        g.fill(x - 1, y - 1, x + side + 1, y + side + 1, 0xFF50565C);
        for (int i = 0; i < data.air().length; i++) {
            int cx = x + i % data.size() * CELL, cy = y + i / data.size() * CELL, air = data.air()[i];
            g.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, air == 0 ? CLEAN : color(Math.min(1, (float) air / FULL)));
            if (data.nests()[i] > 0) nest(g, cx, cy);
        }
        // The player is in the middle, and a dot shows where they look.
        int m = data.size() / 2 * CELL;
        g.renderOutline(x + m - 1, y + m - 1, CELL + 1, CELL + 1, 0xFFFFFFFF);
        double angle = Math.toRadians(minecraft.player.getYRot());
        int dx = (int) Math.round(-Math.sin(angle) * 7), dy = (int) Math.round(Math.cos(angle) * 7);
        g.fill(x + m + 2 + dx, y + m + 2 + dy, x + m + 4 + dx, y + m + 4 + dy, 0xFFFFFFFF);
        north(g, x + side / 2, y - 5);
        g.drawString(font, title, x, y - 12, TEXT);
        legend(g, x + side + 10, y);
    }

    private static void nest(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + CELL - 1, y + CELL - 1, 0xFF000000);
        g.fill(x + 1, y + 1, x + CELL - 2, y + CELL - 2, 0xFFF06AE0);
    }

    /** An arrow above the map with its letter beside it. */
    private void north(GuiGraphics g, int x, int y) {
        for (int i = 0; i < 4; i++) g.fill(x - i, y - 4 + i, x + i + 1, y - 3 + i, 0xFFE05A4E);
        g.drawString(font, text("north"), x + 6, y - 6, TEXT);
    }

    private void legend(GuiGraphics g, int x, int y) {
        int w = SIDE - 12;
        g.drawString(font, text("pollution"), x, y, TEXT);
        g.fill(x, y + 11, x + 8, y + 19, CLEAN);
        for (int i = 0; i < w - 10; i++) g.fill(x + 10 + i, y + 11, x + 11 + i, y + 19, color((float) i / (w - 11)));
        g.drawString(font, "0", x + 1, y + 22, FAINT);
        String most = FULL + "+";
        g.drawString(font, most, x + w - font.width(most), y + 22, FAINT);
        g.drawString(font, text("here", data.air()[data.air().length / 2]), x, y + 34, FAINT);

        nest(g, x, y + 52);
        int after = lines(g, text("nest"), x + 12, y + 51, w - 12);
        g.renderOutline(x - 1, after + 3, CELL + 1, CELL + 1, 0xFFFFFFFF);
        g.drawString(font, text("you"), x + 12, after + 3, FAINT);

        int line = RULER * CELL, at = after + 26;
        g.fill(x, at, x + line, at + 1, 0xFFFFFFFF);
        g.fill(x, at - 2, x + 1, at + 3, 0xFFFFFFFF);
        g.fill(x + line - 1, at - 2, x + line, at + 3, 0xFFFFFFFF);
        g.drawString(font, text("scale", RULER << Cell.SHIFT), x, at + 5, FAINT);

        Component evolution = text("evolution", String.format(Locale.ROOT, "%.1f", data.evolution() / 10.0));
        int below = lines(g, evolution, x, at + 24, w);
        lines(g, text("about"), x, below + 6, w);
    }

    /** Text in as many lines as it needs. Returns where the next one would be. */
    private int lines(GuiGraphics g, Component text, int x, int y, int room) {
        for (var line : font.split(text, room)) {
            g.drawString(font, line, x, y, FAINT);
            y += 10;
        }
        return y;
    }

    private static int color(float t) {
        return 0xFF000000 | (int) Mth.lerp(t, 92, 226) << 16 | (int) Mth.lerp(t, 88, 58) << 8 | (int) Mth.lerp(t, 48, 38);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int x = mouseX - left(), y = mouseY - top();
        if (x < 0 || y < 0 || x >= side() || y >= side()) return;
        int i = y / CELL * data.size() + x / CELL;
        List<Component> lines = new ArrayList<>();
        lines.add(text("air", data.air()[i]));
        if (data.nests()[i] > 0) lines.add(text("nests", data.nests()[i]));
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }
}
