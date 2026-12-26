package ferroworks.mod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.armor.Armory;
import ferroworks.mod.armor.Charge;
import ferroworks.mod.armor.Gear;
import ferroworks.mod.armor.GearItem;
import ferroworks.mod.armor.Grid;
import ferroworks.mod.armor.SuitItem;
import ferroworks.mod.armor.SuitMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.List;

/** The equipment of an armour: the grid on the left, and what it makes, uses and holds on the right. */
public final class SuitScreen extends AbstractContainerScreen<SuitMenu> {
    private static final int PANEL = 0xFF2E343A, LIGHT = 0xFF6A747E, DARK = 0xFF0D0F11, SLOT = 0xFF1B1F23, INK = 0xE4E8EC, PALE = 0xFF9AA4AE;
    private static final int GOOD = 0x507DDC84, BAD = 0x60FF7A72;
    /** The square in which the grid is, whatever its size. */
    private static final int FIELD = 130, SIDE = 146;

    public SuitScreen(SuitMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = menu.width;
        imageHeight = menu.top + 80;
    }

    static ResourceLocation picture(Gear g) {
        return Ferroworks.id("textures/gui/equipment/" + g.id() + ".png");
    }

    private int gridX() {
        return leftPos + 8 + (FIELD - menu.suit.width * menu.cell) / 2;
    }

    private int gridY() {
        return topPos + menu.gridTop + (FIELD - menu.suit.height * menu.cell) / 2;
    }

    /** Column and row under the mouse, or null. */
    private int[] cell(double mx, double my) {
        int x = Mth.floor((mx - gridX()) / menu.cell), y = Mth.floor((my - gridY()) / menu.cell);
        return x < 0 || y < 0 || x >= menu.suit.width || y >= menu.suit.height ? null : new int[]{x, y};
    }

    /** Where the upper left cell of a piece goes that hangs on the mouse by its middle. */
    private int[] corner(Gear g, double mx, double my) {
        int x = (int) Math.round((mx - gridX()) / menu.cell - g.width / 2.0), y = (int) Math.round((my - gridY()) / menu.cell - g.height / 2.0);
        return new int[]{Mth.clamp(x, 0, Math.max(0, menu.suit.width - g.width)), Mth.clamp(y, 0, Math.max(0, menu.suit.height - g.height))};
    }

    private Gear carried() {
        return menu.getCarried().getItem() instanceof GearItem item ? item.gear : null;
    }

    private void press(int button, int x, int y) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button * 100 + y * 10 + x);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, c = menu.cell;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        g.fill(x, y, x + imageWidth, y + 1, LIGHT);
        g.fill(x, y, x + 1, y + imageHeight, LIGHT);
        g.fill(x, y + imageHeight - 1, x + imageWidth, y + imageHeight, DARK);
        g.fill(x + imageWidth - 1, y, x + imageWidth, y + imageHeight, DARK);
        for (int i = 1; i < menu.slots.size(); i++) slot(g, x + menu.slots.get(i).x, y + menu.slots.get(i).y);
        slot(g, x + menu.slots.get(0).x, y + menu.slots.get(0).y);

        int gx = gridX(), gy = gridY(), gw = menu.suit.width * c, gh = menu.suit.height * c;
        g.fill(gx - 2, gy - 2, gx + gw + 2, gy + gh + 2, DARK);
        g.fill(gx - 1, gy - 1, gx + gw + 1, gy + gh + 1, 0xFF3E464E);
        for (int i = 0; i < menu.suit.width; i++) for (int j = 0; j < menu.suit.height; j++) {
            g.fill(gx + i * c, gy + j * c, gx + i * c + c - 1, gy + j * c + c - 1, SLOT);
            g.fill(gx + i * c + 1, gy + j * c + 1, gx + i * c + c - 1, gy + j * c + c - 1, 0xFF262B31);
        }
        Grid grid = SuitItem.grid(menu.armor());
        for (Grid.Piece p : grid.pieces()) piece(g, p, gx + p.x() * c, gy + p.y() * c);
        Gear held = carried();
        if (held != null && cell(mouseX, mouseY) != null) {
            int[] at = corner(held, mouseX, mouseY);
            List<Grid.Piece> under = grid.under(held, at[0], at[1]);
            boolean fits = Grid.inside(menu.suit, held, at[0], at[1]) && (under.isEmpty() || under.size() == 1 && menu.getCarried().getCount() == 1);
            g.fill(gx + at[0] * c, gy + at[1] * c, Math.min(gx + gw, gx + (at[0] + held.width) * c - 1), Math.min(gy + gh, gy + (at[1] + held.height) * c - 1), fits ? GOOD : BAD);
        }
        numbers(g, grid, x + SIDE, y + 28);
    }

    private void piece(GuiGraphics g, Grid.Piece p, int x, int y) {
        int w = p.gear().width * menu.cell - 1, h = p.gear().height * menu.cell - 1;
        if (!p.on()) RenderSystem.setShaderColor(0.35F, 0.35F, 0.38F, 1);
        RenderSystem.enableBlend();
        g.blit(picture(p.gear()), x, y, w, h, 0, 0, p.gear().width * 32, p.gear().height * 32, p.gear().width * 32, p.gear().height * 32);
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (!p.on()) g.drawCenteredString(font, "×", x + w / 2 + 1, y + h / 2 - 4, 0xFF7A72);
    }

    private void numbers(GuiGraphics g, Grid grid, int x, int y) {
        Charge c = SuitItem.charge(menu.armor());
        int wide = imageWidth - SIDE - 8;
        if (grid.pieces().isEmpty()) {
            for (FormattedCharSequence line : font.split(Component.translatable("message.ferroworks.armor.empty"), wide)) {
                g.drawString(font, line, x, y, PALE, false);
                y += 10;
            }
            return;
        }
        y = gauge(g, "stored", x, y, wide, c.energy(), grid.capacity(), GearItem.amount(c.energy(), "J"), 0xFFF6BE3C, 0xFF8A5A10);
        if (grid.shield() > 0) y = gauge(g, "shields", x, y, wide, c.shield(), grid.shield(), c.shield() / 10 + " / " + grid.shield() / 10, 0xFF58C4F6, 0xFF1E5A86);
        if (menu.worn()) {
            y = line(g, "making", GearItem.amount(menu.number(SuitMenu.MAKES), "W"), x, y, wide);
            y = line(g, "using", GearItem.amount(menu.number(SuitMenu.USES), "W"), x, y, wide);
        }
        int legs = grid.count(Gear.EXOSKELETON);
        if (legs > 0) y = line(g, "speed", "+" + legs * Gear.SPEED + "%", x, y, wide);
        if (grid.robots() > 0) y = line(g, "robots", grid.robots() + ", " + (grid.reach() * 2 + 1) + "²", x, y, wide);
        if (!menu.worn()) for (FormattedCharSequence line : font.split(Component.translatable("message.ferroworks.armor.wear"), wide)) {
            g.drawString(font, line, x, y + 2, 0xFFF0B030, false);
            y += 10;
        }
    }

    private int gauge(GuiGraphics g, String key, int x, int y, int wide, int is, int most, String text, int light, int dark) {
        g.drawString(font, Component.translatable("message.ferroworks.armor." + key), x, y, PALE, false);
        g.fill(x, y + 10, x + wide, y + 20, DARK);
        if (most > 0) g.fillGradient(x + 1, y + 11, x + 1 + (int) ((long) (wide - 2) * Math.min(is, most) / most), y + 19, light, dark);
        g.drawCenteredString(font, text, x + wide / 2, y + 11, INK);
        return y + 24;
    }

    private int line(GuiGraphics g, String key, String value, int x, int y, int wide) {
        g.drawString(font, Component.translatable("message.ferroworks.armor." + key), x, y, PALE, false);
        g.drawString(font, value, x + wide - font.width(value), y, INK, false);
        return y + 11;
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, DARK);
        g.fill(x, y, x + 16, y + 16, SLOT);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, INK, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int[] at = cell(mouseX, mouseY);
        Grid.Piece p = at == null || !menu.getCarried().isEmpty() ? null : SuitItem.grid(menu.armor()).at(at[0], at[1]);
        if (p != null) {
            GearItem item = Armory.GEAR.get(p.gear()).get();
            List<Component> lines = new ArrayList<>(List.of(item.getDescription()));
            item.appendHoverText(item.getDefaultInstance(), Item.TooltipContext.of(minecraft.level), lines, TooltipFlag.NORMAL);
            if (p.gear().canSwitch()) lines.add(Component.translatable("message.ferroworks.armor.switch." + (p.on() ? "off" : "on")).withStyle(ChatFormatting.YELLOW));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int[] at = cell(mx, my);
        if (at == null || button > 1) return super.mouseClicked(mx, my, button);
        Gear held = carried();
        if (button == 1 && menu.getCarried().isEmpty()) press(SuitMenu.SWITCH, at[0], at[1]);
        else if (held != null) press(SuitMenu.PUT, corner(held, mx, my)[0], corner(held, mx, my)[1]);
        else if (menu.getCarried().isEmpty()) press(Screen.hasShiftDown() ? SuitMenu.TAKE : SuitMenu.PUT, at[0], at[1]);
        return true;
    }

    /** The same key closes the window again. */
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!ArmorClient.OPEN.matches(key, scan)) return super.keyPressed(key, scan, mods);
        onClose();
        return true;
    }
}
