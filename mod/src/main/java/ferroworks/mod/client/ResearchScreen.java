package ferroworks.mod.client;

import ferroworks.core.Research;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.Technology;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shows all technologies as a tree. Clicking one shows what it costs and gives. */
final class ResearchScreen extends Screen {
    private static final int BOX_W = 92, BOX_H = 24, STEP_X = 104, STEP_Y = 30, DETAILS = 66, TITLE = 18;
    private static final int DONE = 0xFF3E7D42, QUEUED = 0xFF2F6299, OPEN = 0xFF8A6A2C, LOCKED = 0xFF4A4A4A, LINE = 0xFF6B6B6B;

    private record Place(int x, int y) {}

    private final Map<String, Place> places = new HashMap<>();
    private String chosen;
    private double shiftX = 6, shiftY = TITLE + 8;
    private Button button;

    ResearchScreen() {
        super(Component.translatable("message.ferroworks.research.title"));
    }

    private static Research research() {
        return ClientFactory.INSTANCE.research;
    }

    @Override
    protected void init() {
        places.clear();
        Map<Integer, Integer> rows = new HashMap<>();
        for (Research.Tech t : research().techs()) {
            int column = depth(t, 0);
            places.put(t.name(), new Place(column * STEP_X, (rows.merge(column, 1, Integer::sum) - 1) * STEP_Y));
        }
        if (chosen == null) chosen = first();
        if (places.containsKey(chosen)) shiftX = (width - BOX_W) / 2.0 - places.get(chosen).x;
        move(0, 0);
        button = addRenderableWidget(Button.builder(Component.empty(), b -> toggle()).bounds(width - 108, height - 28, 100, 20).build());
    }

    /** The technology in work, or else the first one that can be started. */
    private static String first() {
        Research r = research();
        if (r.current() != null) return r.current().name();
        return r.techs().stream().map(Research.Tech::name).filter(r::canQueue).findFirst().orElse(null);
    }

    /** How many technologies come before this one. The limit ends circles in broken datapacks. */
    private static int depth(Research.Tech t, int level) {
        int d = 0;
        if (level < 32) {
            for (String r : t.requires()) if (research().tech(r) != null) d = Math.max(d, 1 + depth(research().tech(r), level + 1));
        }
        return d;
    }

    /** Moves the tree, but never out of sight. */
    private void move(double dx, double dy) {
        int right = 0, bottom = 0;
        for (Place p : places.values()) {
            right = Math.max(right, p.x + BOX_W);
            bottom = Math.max(bottom, p.y + BOX_H);
        }
        shiftX = Math.min(6, Math.max(shiftX + dx, width - 6 - right));
        shiftY = Math.min(TITLE + 8, Math.max(shiftY + dy, height - DETAILS - 8 - bottom));
    }

    private void toggle() {
        if (chosen != null) PacketDistributor.sendToServer(new Packets.Queue(chosen, !research().queue().contains(chosen)));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Research r = research();
        boolean queued = chosen != null && r.queue().contains(chosen);
        button.visible = chosen != null && !r.isDone(chosen);
        button.active = queued || chosen != null && r.canQueue(chosen);
        button.setMessage(Component.translatable("message.ferroworks.research." + (queued ? "cancel" : r.queue().isEmpty() ? "start" : "queue")));
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        Research r = research();
        g.fill(0, 0, width, height, 0xB0101010);
        g.enableScissor(0, TITLE, width, height - DETAILS);
        for (Research.Tech t : r.techs()) {
            Place to = places.get(t.name());
            for (String before : t.requires()) if (places.get(before) != null && to != null) line(g, places.get(before), to, LINE);
        }
        // Lines share their bends, so what the chosen technology needs is drawn again on top.
        Research.Tech c = chosen == null ? null : r.tech(chosen);
        if (c != null && places.containsKey(chosen)) {
            for (String before : c.requires()) if (places.get(before) != null) line(g, places.get(before), places.get(chosen), 0xFFFFFFFF);
        }
        for (Research.Tech t : r.techs()) if (places.containsKey(t.name())) box(g, r, t);
        g.disableScissor();
        g.fill(0, 0, width, TITLE, 0xFF202020);
        g.drawString(font, title, 8, 5, 0xFFFFFF);
        g.fill(0, height - DETAILS, width, height, 0xFF262626);
        g.fill(0, height - DETAILS, width, height - DETAILS + 1, LINE);
        if (chosen != null && r.tech(chosen) != null) details(g, r, r.tech(chosen), mouseX, mouseY);
    }

    private void line(GuiGraphics g, Place from, Place to, int color) {
        int x0 = from.x + BOX_W + (int) shiftX, y0 = from.y + BOX_H / 2 + (int) shiftY, x1 = to.x + (int) shiftX, y1 = to.y + BOX_H / 2 + (int) shiftY;
        // The bend lies just before the target, where no other box is.
        int bend = x1 - (STEP_X - BOX_W) / 2;
        g.hLine(x0, bend, y0, color);
        g.vLine(bend, Math.min(y0, y1), Math.max(y0, y1), color);
        g.hLine(bend, x1, y1, color);
    }

    private static Item icon(String tech) {
        Technology t = net.minecraft.client.Minecraft.getInstance().level.registryAccess().registryOrThrow(Technology.REGISTRY).get(ResourceLocation.parse(tech));
        return t == null ? net.minecraft.world.item.Items.BARRIER : t.icon();
    }

    private void box(GuiGraphics g, Research r, Research.Tech t) {
        Place p = places.get(t.name());
        int x = p.x + (int) shiftX, y = p.y + (int) shiftY, place = r.queue().indexOf(t.name());
        int color = r.isDone(t.name()) ? DONE : place >= 0 ? QUEUED : r.canQueue(t.name()) ? OPEN : LOCKED;
        g.fill(x - 1, y - 1, x + BOX_W + 1, y + BOX_H + 1, t.name().equals(chosen) ? 0xFFFFFFFF : 0xFF101010);
        g.fill(x, y, x + BOX_W, y + BOX_H, color);
        long done = r.progress().getOrDefault(t.name(), 0L);
        if (done > 0) g.fill(x, y + BOX_H - 2, x + (int) (BOX_W * done / t.total()), y + BOX_H, 0xFF6FCF75);
        g.renderItem(new ItemStack(icon(t.name())), x + 3, y + 4);
        List<FormattedCharSequence> lines = font.split(Technology.title(t.name()), BOX_W - 24);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(font, lines.get(i), x + 22, y + (lines.size() == 1 ? 8 : 3 + i * 9), 0xFFFFFF);
        }
        if (place >= 0) g.drawString(font, String.valueOf(place + 1), x + BOX_W - 7, y + 2, 0xFFFFD060);
    }

    private void details(GuiGraphics g, Research r, Research.Tech t, int mouseX, int mouseY) {
        int y = height - DETAILS + 6, x = 8;
        g.drawString(font, Technology.title(t.name()), x, y, 0xFFFFFF);
        if (r.isDone(t.name())) {
            g.drawString(font, Component.translatable("message.ferroworks.research.done"), width - 108, y, 0x7FE087);
        } else {
            g.drawString(font, r.progress().getOrDefault(t.name(), 0L) * 100 / t.total() + "%", width - 108, y, 0xFFFFFF);
        }
        x = label(g, "cost", x, y + 16);
        ItemStack under = ItemStack.EMPTY;
        Component tip = null;
        for (int i = 0; i < t.packs().length; i++) {
            if (t.packs()[i] == 0) continue;
            ItemStack s = new ItemStack(Content.PACKS.get(i).get());
            under = item(g, s, x, y + 12, mouseX, mouseY, under);
            String n = "× " + t.packs()[i] * t.units();
            g.drawString(font, n, x + 18, y + 16, 0xFFFFFF);
            x += 26 + font.width(n);
        }
        g.drawString(font, Component.translatable("message.ferroworks.research.time", t.seconds() * t.units()), x, y + 16, 0xB0B0B0);
        x = label(g, "gives", 8, y + 38);
        Technology full = minecraft.level.registryAccess().registryOrThrow(Technology.REGISTRY).get(ResourceLocation.parse(t.name()));
        for (Item item : full == null ? List.<Item>of() : full.unlocks()) {
            under = item(g, new ItemStack(item), x, y + 34, mouseX, mouseY, under);
            x += 20;
        }
        for (ResourceLocation id : full == null ? List.<ResourceLocation>of() : full.recipes()) {
            if (!(minecraft.level.getRecipeManager().byKey(id).map(net.minecraft.world.item.crafting.RecipeHolder::value).orElse(null) instanceof MachineRecipe m)) continue;
            FluidIcons.recipe(g, m, x, y + 34);
            if (mouseX >= x && mouseY >= y + 34 && mouseX < x + 16 && mouseY < y + 50) {
                tip = Component.translatable("recipe." + id.getNamespace() + "." + id.getPath().replace('/', '.'));
            }
            x += 20;
        }
        if (tip != null) setTooltipForNextRenderPass(tip);
        if (t.labSpeed() > 0) g.drawString(font, Component.translatable("message.ferroworks.research.lab_speed", t.labSpeed()), x, y + 38, 0xFFFFFF);
        if (!under.isEmpty()) {
            ItemStack show = under;
            setTooltipForNextRenderPass(show.getHoverName());
        }
    }

    private int label(GuiGraphics g, String key, int x, int y) {
        return g.drawString(font, Component.translatable("message.ferroworks.research." + key), x, y, 0xB0B0B0) + 6;
    }

    private static ItemStack item(GuiGraphics g, ItemStack s, int x, int y, int mouseX, int mouseY, ItemStack under) {
        g.renderItem(s, x, y);
        return mouseX >= x && mouseY >= y && mouseX < x + 16 && mouseY < y + 16 ? s : under;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (mouseY < TITLE || mouseY > height - DETAILS) return false;
        double x = mouseX - (int) shiftX, y = mouseY - (int) shiftY;
        for (Map.Entry<String, Place> e : places.entrySet()) {
            Place p = e.getValue();
            if (x >= p.x && y >= p.y && x < p.x + BOX_W && y < p.y + BOX_H) {
                chosen = e.getKey();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (super.mouseDragged(mouseX, mouseY, button, dx, dy)) return true;
        move(dx, dy);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        // The tree is much wider than high, so the wheel moves it sideways.
        if (hasShiftDown()) move(0, dy * 30);
        else move((dx + dy) * 60, 0);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (FerroworksClient.RESEARCH.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
