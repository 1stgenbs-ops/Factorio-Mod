package ferroworks.mod.client;

import ferroworks.mod.ManualPages;
import ferroworks.mod.ManualScene;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The Ferroworks Field Manual: a two-page open engineer's manual in dark steel. The home spread is a table of contents
 * with item icons. On a content spread the left page has the text and a strip of key items, and the right page has a
 * live 3D scene of real blocks that can be turned, zoomed and sliced layer by layer, with the blocks used below it.
 */
public final class ManualScreen extends Screen {
    private static final int WIN_W = 380, WIN_H = 226;
    private static final int HEAD = 20;

    // Left page text area and right page viewport, relative to the window.
    private static final int LX = 12, LW = 168;
    private static final int RX = 200, RW = 168;
    private static final int VIEW_Y = 39, VIEW_H = 103;
    private static final int CTRL_Y = 145;
    private static final int USED_Y = 160;

    private static final int FRAME = 0xFF0B0D10, STEEL = 0xFF2B313A, STEEL_L = 0xFF4A5360, STEEL_D = 0xFF1B1F25;
    private static final int PAGE = 0xFF232830, PAGE_EDGE = 0xFF343B45, SPINE = 0xFF14171B;
    private static final int VIEW_BG = 0xFF0F1A26, VIEW_GRID = 0xFF17283A, BTN = 0xFF2E353F, BTN_HOVER = 0xFF3C4552, BTN_ON = 0xFF4A4330;
    private static final int HAZARD = 0xFFE8B824, INK = 0xFFE6EAF0, DIM = 0xFF9AA5B1, BULLET = 0xFFF0C040;

    private static final float DEFAULT_YAW = 215F, DEFAULT_PITCH = 28F;

    /** -1 for the table of contents, else the page. Remembered between openings. */
    private static int remembered = -1;
    /** Which spread of the table of contents was shown last. */
    private static int rememberedToc = 0;

    private int page = remembered;
    private int tocSpread = rememberedToc;
    private float yaw = DEFAULT_YAW, pitch = DEFAULT_PITCH, zoom = 1F;
    private boolean autoRotate = true, dragging;
    private int layer = -1;
    private long lastFrame = Util.getMillis();

    private final List<Hotspot> hotspots = new ArrayList<>();

    private record Hotspot(int x, int y, int w, int h, ItemStack stack) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public ManualScreen() {
        super(Component.translatable("item.ferroworks.field_manual"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static List<ManualPages.Page> pages() {
        return ManualPages.pages();
    }

    private float scale() {
        return Math.min(1F, Math.min((width - 4F) / WIN_W, (height - 4F) / WIN_H));
    }

    private int left() {
        return Math.round((width / scale() - WIN_W) / 2);
    }

    private int top() {
        return Math.round((height / scale() - WIN_H) / 2);
    }

    private void turn(int to) {
        if (to < -1) to = -1;
        if (to >= pages().size()) to = pages().size() - 1;
        if (to != page) {
            // Back on the contents, show the spread that holds the page we came from.
            if (to < 0 && page >= 0) showToc(ManualPages.tocSpreadOf(page));
            page = to;
            remembered = to;
            resetView();
        }
    }

    private void showToc(int spread) {
        tocSpread = Mth.clamp(spread, 0, ManualPages.tocSpreads() - 1);
        rememberedToc = tocSpread;
    }

    /** First and last card of a spread of the contents. */
    private static int tocStart(int spread) {
        return spread * ManualPages.TOC_PER_SPREAD;
    }

    private static int tocEnd(int spread) {
        return Math.min(pages().size(), tocStart(spread) + ManualPages.TOC_PER_SPREAD);
    }

    private void resetView() {
        yaw = DEFAULT_YAW;
        pitch = DEFAULT_PITCH;
        zoom = 1F;
        layer = -1;
    }

    private static Component text(String key) {
        return Component.translatable("manual.ferroworks." + key);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("manual.ferroworks." + key, args);
    }

    private boolean inView(double mx, double my) {
        if (page < 0) return false;
        int x = left() + RX, y = top() + VIEW_Y;
        return mx >= x && mx < x + RW && my >= y && my < y + VIEW_H;
    }

    // ---- Drawing ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        hotspots.clear();
        long now = Util.getMillis();
        float dt = Math.min(0.1F, (now - lastFrame) / 1000F);
        lastFrame = now;
        if (autoRotate && !dragging && page >= 0) yaw = (yaw + dt * 12F) % 360F;

        float s = scale();
        double mx = mouseX / s, my = mouseY / s;
        g.pose().pushPose();
        g.pose().scale(s, s, 1);
        int x = left(), y = top();

        // Outer steel frame.
        g.fill(x - 2, y - 2, x + WIN_W + 2, y + WIN_H + 2, FRAME);
        g.fill(x, y, x + WIN_W, y + WIN_H, STEEL);
        g.fill(x, y, x + WIN_W, y + 1, STEEL_L);
        g.fill(x, y, x + 1, y + WIN_H, STEEL_L);
        g.fill(x + 1, y + WIN_H - 1, x + WIN_W, y + WIN_H, STEEL_D);
        for (int i = 0; i < WIN_W - 2; i++) g.fill(x + 1 + i, y + HEAD - 3, x + 2 + i, y + HEAD, (i / 4) % 2 == 0 ? HAZARD : 0xFF181A1D);

        // Two pages and the spine.
        g.fill(x + 5, y + HEAD + 3, x + WIN_W / 2 - 2, y + WIN_H - 5, PAGE);
        g.fill(x + WIN_W / 2 + 2, y + HEAD + 3, x + WIN_W - 5, y + WIN_H - 5, PAGE);
        g.fill(x + 5, y + HEAD + 3, x + WIN_W / 2 - 2, y + HEAD + 4, PAGE_EDGE);
        g.fill(x + WIN_W / 2 + 2, y + HEAD + 3, x + WIN_W - 5, y + HEAD + 4, PAGE_EDGE);
        g.fill(x + WIN_W / 2 - 2, y + HEAD + 3, x + WIN_W / 2 + 2, y + WIN_H - 5, SPINE);
        g.fill(x + WIN_W / 2 - 3, y + HEAD + 3, x + WIN_W / 2 - 2, y + WIN_H - 5, 0xFF1A1E23);
        g.fill(x + WIN_W / 2 + 2, y + HEAD + 3, x + WIN_W / 2 + 3, y + WIN_H - 5, 0xFF1A1E23);

        header(g, x, y, mx, my);
        if (page < 0) contents(g, x, y, mx, my);
        else spread(g, x, y, mx, my, s);
        footer(g, x, y, mx, my);

        // Tooltips on item icons.
        for (Hotspot h : hotspots) {
            if (h.hit(mx, my)) {
                g.renderTooltip(font, h.stack(), (int) mx, (int) my);
                break;
            }
        }
        g.pose().popPose();
    }

    private void header(GuiGraphics g, int x, int y, double mx, double my) {
        g.drawString(font, title, x + 7, y + 5, HAZARD, false);
        String count = page < 0 ? text("contents.page", tocSpread + 1, ManualPages.tocSpreads()).getString() : (page + 1) + " / " + pages().size();
        int cx = x + WIN_W - 8 - font.width(count);
        g.drawString(font, count, cx, y + 5, DIM, false);
        if (page >= 0) {
            Component chapter = text("chapter." + pages().get(page).chapter());
            g.drawString(font, chapter, cx - 10 - font.width(chapter), y + 5, INK, false);
        }
    }

    private int homeX() {
        return left() + WIN_W / 2 - 24;
    }

    private void footer(GuiGraphics g, int x, int y, double mx, double my) {
        // Page buttons sit on the bottom edge of each page.
        int by = y + WIN_H - 17;
        button(g, x + 8, by, 14, 11, "<", page >= 0 || tocSpread > 0, mx, my, false);
        // On the last spread of the contents, > opens the first chapter.
        button(g, x + WIN_W - 22, by, 14, 11, ">", page < pages().size() - 1, mx, my, false);
        int hx = homeX(), hy = by;
        // On the contents, the middle of the bottom edge holds the pills for its spreads instead.
        if (page < 0) {
            for (int k = 0; k < ManualPages.tocSpreads(); k++) {
                int px = pillX(x, k), py = pillY(y);
                boolean over = hit(mx, my, px, py, PILL_W, PILL_H);
                g.fill(px, py, px + PILL_W, py + PILL_H, k == tocSpread ? BTN_ON : over ? BTN_HOVER : BTN);
                g.fill(px, py, px + PILL_W, py + 1, k == tocSpread ? HAZARD : STEEL_L);
                g.drawCenteredString(font, String.valueOf(k + 1), px + PILL_W / 2, py + 1, k == tocSpread ? HAZARD : INK);
            }
            return;
        }
        boolean hover = mx >= hx && mx < hx + 48 && my >= hy && my < hy + 11;
        g.fill(hx, hy, hx + 48, hy + 11, page < 0 ? BTN_ON : hover ? BTN_HOVER : BTN);
        g.drawCenteredString(font, text("contents"), hx + 24, hy + 2, page < 0 ? HAZARD : INK);
    }

    private static final int PILL_W = 12, PILL_H = 10, PILL_GAP = 4;

    private int pillX(int x, int spread) {
        int n = ManualPages.tocSpreads();
        int total = n * PILL_W + (n - 1) * PILL_GAP;
        return x + (WIN_W - total) / 2 + spread * (PILL_W + PILL_GAP);
    }

    private int pillY(int y) {
        return y + WIN_H - 17;
    }

    private void contents(GuiGraphics g, int x, int y, double mx, double my) {
        int spreads = ManualPages.tocSpreads();
        g.drawCenteredString(font, text("contents.page", tocSpread + 1, spreads), x + WIN_W / 2, y + HEAD + 8, HAZARD);
        List<ManualPages.Page> all = pages();
        int cols = 4, cw = 86, ch = 76;
        int gx = x + (WIN_W - cols * cw) / 2, gy = y + HEAD + 22;
        for (int i = tocStart(tocSpread); i < tocEnd(tocSpread); i++) {
            ManualPages.Page p = all.get(i);
            int slot = i - tocStart(tocSpread);
            int cx = gx + (slot % cols) * cw, cy = gy + (slot / cols) * ch;
            boolean hover = mx >= cx + 3 && mx < cx + cw - 3 && my >= cy + 2 && my < cy + ch - 4;
            g.fill(cx + 3, cy + 2, cx + cw - 3, cy + ch - 4, hover ? BTN_HOVER : BTN);
            g.fill(cx + 3, cy + 2, cx + cw - 3, cy + 3, hover ? HAZARD : STEEL_L);
            ItemStack icon = new ItemStack(p.flow().get(iconIndex(p)));
            g.pose().pushPose();
            g.pose().translate(cx + cw / 2f - 16, cy + 10, 0);
            g.pose().scale(2f, 2f, 1f);
            g.renderItem(icon, 0, 0);
            g.pose().popPose();
            List<FormattedCharSequence> lines = font.split(text(p.id() + ".title"), cw - 10);
            int ly = cy + 46;
            for (FormattedCharSequence line : lines) {
                g.drawCenteredString(font, line, cx + cw / 2, ly, hover ? HAZARD : INK);
                ly += 9;
            }
        }
    }

    private static int iconIndex(ManualPages.Page p) {
        return switch (p.id()) {
            case "steam_turbines" -> 3;
            case "rocket_silo" -> 4;
            case "armour" -> 1;
            default -> 0;
        };
    }

    private void spread(GuiGraphics g, int x, int y, double mx, double my, float s) {
        ManualPages.Page p = pages().get(page);
        // Left page: title, heading, bullets.
        int tx = x + LX, ty = y + HEAD + 9;
        for (FormattedCharSequence line : font.split(text(p.id() + ".title"), LW)) {
            g.drawString(font, line, tx, ty, HAZARD, false);
            ty += 10;
        }
        g.fill(tx, ty + 1, tx + LW, ty + 2, STEEL_L);
        ty += 6;
        for (FormattedCharSequence line : font.split(text(p.id() + ".head"), LW)) {
            g.drawString(font, line, tx, ty, INK, false);
            ty += 10;
        }
        ty += 3;
        for (int i = 1; i <= p.lines(); i++) {
            List<FormattedCharSequence> lines = font.split(text(p.id() + "." + i), LW - 8);
            g.fill(tx + 1, ty + 3, tx + 3, ty + 5, BULLET);
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, tx + 7, ty, INK, false);
                ty += 10;
            }
            ty += 2;
        }

        // Key items strip at the bottom of the left page.
        int fy = y + WIN_H - 40;
        g.drawString(font, text(p.arrows() ? "flow" : "keys"), tx, fy - 11, DIM, false);
        List<Item> flow = p.flow();
        int step = p.arrows() ? 24 : 20;
        int fx = tx;
        for (int i = 0; i < flow.size(); i++) {
            ItemStack stack = new ItemStack(flow.get(i));
            g.fill(fx - 1, fy - 1, fx + 17, fy + 17, STEEL_D);
            g.renderItem(stack, fx, fy);
            hotspots.add(new Hotspot(fx, fy, 16, 16, stack));
            if (p.arrows() && i < flow.size() - 1) g.drawString(font, ">", fx + 17, fy + 4, HAZARD, false);
            fx += step;
        }

        // Right page: title of the view.
        g.drawString(font, text("view"), x + RX, y + HEAD + 5, DIM, false);

        // Viewport.
        int vx = x + RX, vy = y + VIEW_Y;
        g.fill(vx - 1, vy - 1, vx + RW + 1, vy + VIEW_H + 1, FRAME);
        g.fill(vx, vy, vx + RW, vy + VIEW_H, VIEW_BG);
        for (int gx = vx + 12; gx < vx + RW; gx += 12) g.fill(gx, vy, gx + 1, vy + VIEW_H, VIEW_GRID);
        for (int gy = vy + 12; gy < vy + VIEW_H; gy += 12) g.fill(vx, gy, vx + RW, gy + 1, VIEW_GRID);
        ManualScene scene = p.scene();
        ManualSceneRenderer.draw(g, scene, vx, vy, RW, VIEW_H, s, yaw, pitch, zoom, layer);
        g.drawString(font, text("hint"), vx + 3, vy + VIEW_H - 10, 0xFF6F7D8C, false);

        // Controls: spin, reset, and the layer slicer.
        int cy = y + CTRL_Y;
        button(g, vx, cy, 30, 12, autoRotate ? text("spin.on").getString() : text("spin.off").getString(), true, mx, my, autoRotate);
        button(g, vx + 33, cy, 30, 12, text("reset").getString(), true, mx, my, false);
        int sx = vx + RW - 70;
        boolean multi = scene.layers() > 1;
        button(g, sx, cy, 20, 12, text("all").getString(), multi, mx, my, layer < 0);
        button(g, sx + 22, cy, 11, 12, "-", multi && layer != 0, mx, my, false);
        String label = layer < 0 ? text("layer.all").getString() : (layer + 1) + "/" + scene.layers();
        g.drawCenteredString(font, label, sx + 44, cy + 2, INK);
        button(g, sx + 57, cy, 11, 12, "+", multi && layer < scene.layers() - 1, mx, my, false);

        // Blocks used.
        int uy = y + USED_Y;
        g.drawString(font, text("used"), vx, uy, DIM, false);
        List<ManualScene.Used> used = scene.used();
        int ux = vx, row = uy + 10;
        for (ManualScene.Used u : used) {
            String n = String.valueOf(u.count());
            int w = 18 + font.width(n) + 5;
            if (ux + w > vx + RW + 2) {
                ux = vx;
                row += 17;
            }
            if (row + 16 > y + WIN_H - 18) break;
            g.renderItem(u.icon(), ux, row);
            g.drawString(font, n, ux + 17, row + 5, INK, false);
            hotspots.add(new Hotspot(ux, row, w - 3, 16, u.icon()));
            ux += w;
        }
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean enabled, double mx, double my, boolean on) {
        boolean hover = enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, !enabled ? 0xFF262B32 : on ? BTN_ON : hover ? BTN_HOVER : BTN);
        g.fill(x, y, x + w, y + 1, STEEL_L);
        g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, !enabled ? 0xFF5A626C : on ? HAZARD : INK);
    }

    // ---- Input ----

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float s = scale();
        double mx = mouseX / s, my = mouseY / s;
        int x = left(), y = top();
        if (button == 0) {
            int by = y + WIN_H - 17;
            if (hit(mx, my, x + 8, by, 14, 11)) {
                if (page >= 0) {
                    turn(page - 1);
                    return true;
                }
                if (tocSpread > 0) {
                    showToc(tocSpread - 1);
                    return true;
                }
            }
            if (hit(mx, my, x + WIN_W - 22, by, 14, 11)) {
                if (page < 0 && tocSpread < ManualPages.tocSpreads() - 1) {
                    showToc(tocSpread + 1);
                    return true;
                }
                if (page < pages().size() - 1) {
                    turn(page + 1);
                    return true;
                }
            }
            if (page >= 0 && hit(mx, my, homeX(), by, 48, 11)) {
                turn(-1);
                return true;
            }
            if (page < 0) {
                for (int k = 0; k < ManualPages.tocSpreads(); k++) {
                    if (hit(mx, my, pillX(x, k), pillY(y), PILL_W, PILL_H)) {
                        showToc(k);
                        return true;
                    }
                }
                int cols = 4, cw = 86, ch = 76;
                int gx = x + (WIN_W - cols * cw) / 2, gy = y + HEAD + 22;
                for (int i = tocStart(tocSpread); i < tocEnd(tocSpread); i++) {
                    int slot = i - tocStart(tocSpread);
                    int cx = gx + (slot % cols) * cw, cy = gy + (slot / cols) * ch;
                    if (hit(mx, my, cx + 3, cy + 2, cw - 6, ch - 6)) {
                        turn(i);
                        return true;
                    }
                }
            } else {
                int vx = x + RX, cy = y + CTRL_Y;
                ManualScene scene = pages().get(page).scene();
                boolean multi = scene.layers() > 1;
                if (hit(mx, my, vx, cy, 30, 12)) {
                    autoRotate = !autoRotate;
                    return true;
                }
                if (hit(mx, my, vx + 33, cy, 30, 12)) {
                    resetView();
                    return true;
                }
                int sx = vx + RW - 70;
                if (multi && hit(mx, my, sx, cy, 20, 12)) {
                    layer = -1;
                    return true;
                }
                if (multi && hit(mx, my, sx + 22, cy, 11, 12)) {
                    // Step down: from all, start at the top layer.
                    layer = layer < 0 ? scene.layers() - 2 : Math.max(0, layer - 1);
                    return true;
                }
                if (multi && hit(mx, my, sx + 57, cy, 11, 12)) {
                    if (layer >= 0) layer = layer + 1 >= scene.layers() - 1 ? -1 : layer + 1;
                    return true;
                }
                if (inView(mx, my)) {
                    dragging = true;
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging && button == 0) {
            float s = scale();
            yaw = (yaw + (float) dragX / s * 0.8F) % 360F;
            pitch = Mth.clamp(pitch + (float) dragY / s * 0.8F, -85F, 85F);
            autoRotate = false;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        float s = scale();
        if (dy != 0 && inView(mouseX / s, mouseY / s)) {
            zoom = Mth.clamp(zoom * (dy > 0 ? 1.12F : 1F / 1.12F), 0.5F, 2.5F);
            return true;
        }
        if (dy != 0) {
            if (page < 0) {
                if (dy < 0) {
                    if (tocSpread < ManualPages.tocSpreads() - 1) showToc(tocSpread + 1);
                    else turn(0);
                } else if (tocSpread > 0) showToc(tocSpread - 1);
            } else turn(dy < 0 ? page + 1 : page - 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_PAGE_DOWN) {
            if (page < 0 && tocSpread < ManualPages.tocSpreads() - 1) showToc(tocSpread + 1);
            else turn(page + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_PAGE_UP) {
            if (page < 0) showToc(tocSpread - 1);
            else turn(page - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_HOME) {
            turn(-1);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
