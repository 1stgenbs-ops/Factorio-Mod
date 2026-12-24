package ferroworks.mod.client;

import ferroworks.core.Dir;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Research;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.ResearchedRecipe;
import ferroworks.mod.research.Technology;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The screen of any machine or chest. It is drawn from plain rectangles, because its size depends on the machine. */
public final class NodeScreen extends AbstractContainerScreen<NodeMenu> {
    private static final int GRID_X = 7, GRID_Y = 43, COLUMNS = 9, CELL = 18;
    private static final int PANEL = 0xFFC6C6C6, LIGHT = 0xFFFFFFFF, DARK = 0xFF555555, SLOT = 0xFF8B8B8B, INK = 0x404040;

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
        int r = recipeAt(mouseX, mouseY);
        if (r >= 0) {
            List<Component> lines = describe(menu.recipes.get(r).value());
            if (!unlocked(r)) lines.add(Component.translatable("message.ferroworks.research.locked").withStyle(net.minecraft.ChatFormatting.RED));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private boolean unlocked(int recipe) {
        return ResearchedRecipe.unlocked(minecraft.level, menu.recipes.get(recipe));
    }

    @Override
    protected void init() {
        super.init();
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
        for (MachineRecipe.Part p : r.ingredients()) lines.add(line(p).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        for (MachineRecipe.Fluid p : r.fluids()) lines.add(line(p).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        return lines;
    }

    private static Component line(MachineRecipe.Part p) {
        return Component.literal(p.count() + " × ").append(p.stack().getHoverName());
    }

    private static Component line(MachineRecipe.Fluid p) {
        return Component.literal(p.amount() + " × ").append(p.title());
    }

    // ---- Fluids ----

    /** Where the gauge of a fluid box is. Those for what goes in are left of the arrow, the others right of it. */
    private int gaugeX(int box) {
        int in = menu.proto.ports().in().size();
        if (box < in) return 80 - 14 * (in - box) - 2;
        return (menu.layout.out() > 0 ? 146 : 124) + 14 * (box - in);
    }

    private int gaugeAt(double mouseX, double mouseY) {
        for (int i = 0; i < menu.proto.ports().size(); i++) {
            double x = mouseX - leftPos - gaugeX(i), y = mouseY - topPos - 19;
            if (x >= 0 && x < 12 && y >= 0 && y < 18) return i;
        }
        return -1;
    }

    private List<Component> describeGauge(int box) {
        int fluid = menu.data.get(NodeMenu.FLUIDS + box * 2), in = menu.proto.ports().in().size();
        List<Component> lines = new ArrayList<>();
        lines.add(fluid == 0 ? Component.translatable("message.ferroworks.gauge.unused")
                : Component.translatable("message.ferroworks.gauge", MachineRecipe.Fluid.title(Content.FLUIDS.get(fluid - 1)), menu.data.get(NodeMenu.FLUIDS + box * 2 + 1) / 10));
        Dir side = box < in ? menu.proto.ports().in().get(box) : menu.proto.ports().out().get(box - in);
        lines.add(Component.translatable("message.ferroworks.gauge." + (box < in ? "in" : "out"),
                Component.translatable("message.ferroworks.side." + side.name().toLowerCase(Locale.ROOT))).withStyle(net.minecraft.ChatFormatting.GRAY));
        return lines;
    }

    private void gauge(GuiGraphics g, int box) {
        int x = leftPos + gaugeX(box), y = topPos + 19, fluid = menu.data.get(NodeMenu.FLUIDS + box * 2);
        g.fill(x, y, x + 12, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 11, y + 17, fluid == 0 ? 0xFF6E6E6E : SLOT);
        if (fluid == 0) return;
        int amount = menu.data.get(NodeMenu.FLUIDS + box * 2 + 1), h = amount == 0 ? 0 : Mth.clamp(amount * 16 / 1000, 1, 16);
        g.blit(FluidIcons.texture(Content.FLUIDS.get(fluid - 1), "fill"), x + 1, y + 17 - h, 0, 16 - h, 10, h, 16, 16);
    }

    // ---- Background ----

    /** Where a machine that makes things shows how far it is, or null for others. */
    public Rect2i progressBar() {
        if (menu.layout.out() == 0 && menu.proto.ports().size() == 0) return null;
        return menu.proto.kind() == Kind.CRAFTER ? new Rect2i(84, 26, 34, 5) : new Rect2i(72, 37, 44, 5);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, DARK);
        g.fill(x, y, x + imageWidth - 2, y + imageHeight - 2, LIGHT);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, PANEL);
        for (Slot s : menu.slots) well(g, x + s.x - 1, y + s.y - 1);
        for (int i = 0; i < menu.proto.ports().size(); i++) gauge(g, i);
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
        Component text = menu.proto.kind() == Kind.CHEST
                ? Component.translatable("message.ferroworks.limit", menu.data.get(NodeMenu.LIMIT), menu.layout.in())
                : Component.translatable("status.ferroworks."
                        + Node.Status.values()[menu.data.get(NodeMenu.STATUS)].name().toLowerCase(Locale.ROOT));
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
