package ferroworks.mod.client;

import ferroworks.mod.net.Packets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A map of the pollution around the player. North is up. */
final class MeterScreen extends Screen {
    private static final int CELL = 7;
    /** Units at which a cell is drawn in the strongest colour. */
    private static final int FULL = 150;

    private final Packets.Meter data;

    MeterScreen(Packets.Meter data) {
        super(Component.translatable("item.ferroworks.pollution_meter"));
        this.data = data;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        int side = data.size() * CELL, x = (width - side) / 2, y = (height - side) / 2;
        g.fill(x - 8, y - 20, x + side + 8, y + side + 20, 0xF0202428);
        g.fill(x - 1, y - 1, x + side + 1, y + side + 1, 0xFF50565C);
        for (int i = 0; i < data.air().length; i++) {
            int cx = x + i % data.size() * CELL, cy = y + i / data.size() * CELL, air = data.air()[i];
            g.fill(cx, cy, cx + CELL - 1, cy + CELL - 1, air == 0 ? 0xFF2E3A34 : color(Math.min(1, (float) air / FULL)));
            if (data.nests()[i] > 0) {
                g.fill(cx + 1, cy + 1, cx + CELL - 2, cy + CELL - 2, 0xFF000000);
                g.fill(cx + 2, cy + 2, cx + CELL - 3, cy + CELL - 3, 0xFFF06AE0);
            }
        }
        // The player is in the middle.
        int m = data.size() / 2 * CELL;
        g.renderOutline(x + m - 1, y + m - 1, CELL + 1, CELL + 1, 0xFFFFFFFF);
        g.drawString(font, title, x, y - 14, 0xFFFFFF);
        g.drawString(font, Component.translatable("message.ferroworks.meter.evolution", String.format(Locale.ROOT, "%.1f", data.evolution() / 10.0)), x, y + side + 6, 0xC0C6CC);
    }

    private static int color(float t) {
        return 0xFF000000 | (int) Mth.lerp(t, 92, 226) << 16 | (int) Mth.lerp(t, 88, 58) << 8 | (int) Mth.lerp(t, 48, 38);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int side = data.size() * CELL, x = mouseX - (width - side) / 2, y = mouseY - (height - side) / 2;
        if (x < 0 || y < 0 || x >= side || y >= side) return;
        int i = y / CELL * data.size() + x / CELL;
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("message.ferroworks.meter.air", data.air()[i]));
        if (data.nests()[i] > 0) lines.add(Component.translatable("message.ferroworks.meter.nests", data.nests()[i]));
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }
}
