package ferroworks.mod.client;

import ferroworks.mod.Ferroworks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The Ferroworks Field Manual: a dark-steel book with chapter tabs on the left, one illustrated diagram per page
 * and a few short bullet captions under it.
 */
public final class ManualScreen extends Screen {
    private record Page(String diagram, int lines) {}

    private record Chapter(String name, int first) {}

    private static final List<Page> PAGES = List.of(
            new Page("getting_started", 3),
            new Page("multiblocks", 3),
            new Page("reactor_core", 4),
            new Page("steam_turbines", 4),
            new Page("safety", 3),
            new Page("oil", 3),
            new Page("trains", 3),
            new Page("dimensions", 3));

    private static final List<Chapter> CHAPTERS = List.of(
            new Chapter("start", 0),
            new Chapter("multiblocks", 1),
            new Chapter("nuclear", 2),
            new Chapter("oil", 5),
            new Chapter("trains", 6),
            new Chapter("worlds", 7));

    private static final int WIN_W = 356, WIN_H = 206;
    private static final int SIDE = 96, PAD = 6;
    private static final int DIAGRAM_W = 180, DIAGRAM_H = 104;
    private static final int TAB_H = 20, TAB_TOP = 24;

    private static final int FRAME = 0xFF0E1013, STEEL = 0xFF2B313A, STEEL_L = 0xFF4A5360, STEEL_D = 0xFF1B1F25;
    private static final int SIDE_BG = 0xFF20252C, TAB = 0xFF2E353F, TAB_HOVER = 0xFF3C4552, TAB_ON = 0xFF4A4330;
    private static final int HAZARD = 0xFFE8B824, INK = 0xFFECEFF2, DIM = 0xFFA8B2BC, BULLET = 0xFFF0C040;

    /** The page last read, so opening the manual again returns there. */
    private static int remembered;

    private int page = remembered;

    public ManualScreen() {
        super(Component.translatable("item.ferroworks.field_manual"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private float scale() {
        return Math.max(0.5F, Math.min(1F, Math.min((width - 4F) / WIN_W, (height - 4F) / WIN_H)));
    }

    private int left() {
        return Math.round((width / scale() - WIN_W) / 2);
    }

    private int top() {
        return Math.round((height / scale() - WIN_H) / 2);
    }

    private void turn(int to) {
        page = Math.max(0, Math.min(PAGES.size() - 1, to));
        remembered = page;
    }

    private int chapter() {
        int c = 0;
        for (int i = 0; i < CHAPTERS.size(); i++) if (CHAPTERS.get(i).first() <= page) c = i;
        return c;
    }

    private static Component text(String key) {
        return Component.translatable("manual.ferroworks." + key);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        float s = scale();
        double mx = mouseX / s, my = mouseY / s;
        g.pose().pushPose();
        g.pose().scale(s, s, 1);
        int x = left(), y = top();
        // Frame and steel panels.
        g.fill(x - 2, y - 2, x + WIN_W + 2, y + WIN_H + 2, FRAME);
        g.fill(x, y, x + WIN_W, y + WIN_H, STEEL);
        g.fill(x, y, x + WIN_W, y + 1, STEEL_L);
        g.fill(x, y, x + 1, y + WIN_H, STEEL_L);
        g.fill(x + 1, y + WIN_H - 1, x + WIN_W, y + WIN_H, STEEL_D);
        // Hazard stripe under the title.
        for (int i = 0; i < WIN_W - 2; i++) g.fill(x + 1 + i, y + 17, x + 2 + i, y + 20, (i / 4) % 2 == 0 ? HAZARD : 0xFF181A1D);
        g.drawString(font, title, x + PAD, y + 5, HAZARD, false);
        String count = (page + 1) + " / " + PAGES.size();
        g.drawString(font, count, x + WIN_W - PAD - font.width(count), y + 5, DIM, false);

        // Sidebar with chapter tabs.
        g.fill(x + 1, y + 21, x + SIDE, y + WIN_H - 1, SIDE_BG);
        g.fill(x + SIDE, y + 21, x + SIDE + 1, y + WIN_H - 1, STEEL_D);
        int current = chapter();
        for (int i = 0; i < CHAPTERS.size(); i++) {
            int ty = y + TAB_TOP + i * TAB_H;
            boolean hover = mx >= x + 3 && mx < x + SIDE - 2 && my >= ty && my < ty + TAB_H - 2;
            g.fill(x + 3, ty, x + SIDE - 2, ty + TAB_H - 2, i == current ? TAB_ON : hover ? TAB_HOVER : TAB);
            if (i == current) g.fill(x + 3, ty, x + 5, ty + TAB_H - 2, HAZARD);
            List<FormattedCharSequence> lines = font.split(text("chapter." + CHAPTERS.get(i).name()), SIDE - 14);
            int ly = ty + (TAB_H - 2 - lines.size() * 9) / 2;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, x + 9, ly, i == current ? HAZARD : INK, false);
                ly += 9;
            }
        }

        // Diagram and captions.
        Page p = PAGES.get(page);
        int cx = x + SIDE + (WIN_W - SIDE - DIAGRAM_W) / 2;
        int dy = y + 25;
        g.fill(cx - 1, dy - 1, cx + DIAGRAM_W + 1, dy + DIAGRAM_H + 1, FRAME);
        ResourceLocation diagram = Ferroworks.id("textures/gui/manual/" + p.diagram() + ".png");
        g.blit(diagram, cx, dy, 0, 0, DIAGRAM_W, DIAGRAM_H, DIAGRAM_W, DIAGRAM_H);
        int ty = dy + DIAGRAM_H + 5;
        int room = WIN_W - SIDE - 2 * PAD - 8;
        for (int i = 1; i <= p.lines(); i++) {
            List<FormattedCharSequence> lines = font.split(text(p.diagram() + "." + i), room);
            g.fill(cx + 1, ty + 3, cx + 3, ty + 5, BULLET);
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, cx + 7, ty, INK, false);
                ty += 10;
            }
        }

        // Previous and next buttons at the bottom of the sidebar.
        button(g, x + 6, y + WIN_H - 18, "<", page > 0, mx, my);
        button(g, x + SIDE - 24, y + WIN_H - 18, ">", page < PAGES.size() - 1, mx, my);
        g.pose().popPose();
    }

    private void button(GuiGraphics g, int x, int y, String label, boolean enabled, double mx, double my) {
        boolean hover = enabled && mx >= x && mx < x + 18 && my >= y && my < y + 13;
        g.fill(x, y, x + 18, y + 13, !enabled ? 0xFF262B32 : hover ? TAB_HOVER : TAB);
        g.fill(x, y, x + 18, y + 1, STEEL_L);
        g.drawCenteredString(font, label, x + 9, y + 3, enabled ? INK : 0xFF5A626C);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float s = scale();
        double mx = mouseX / s, my = mouseY / s;
        int x = left(), y = top();
        if (button == 0) {
            for (int i = 0; i < CHAPTERS.size(); i++) {
                int ty = y + TAB_TOP + i * TAB_H;
                if (mx >= x + 3 && mx < x + SIDE - 2 && my >= ty && my < ty + TAB_H - 2) {
                    turn(CHAPTERS.get(i).first());
                    return true;
                }
            }
            int by = y + WIN_H - 18;
            if (my >= by && my < by + 13) {
                if (mx >= x + 6 && mx < x + 24) {
                    turn(page - 1);
                    return true;
                }
                if (mx >= x + SIDE - 24 && mx < x + SIDE - 6) {
                    turn(page + 1);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (dy != 0) {
            turn(page + (dy < 0 ? 1 : -1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(page + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_PAGE_UP) {
            turn(page - 1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
