package ferroworks.mod.client;

import ferroworks.core.Research;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.Technology;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shows all technologies as a tree. Clicking one shows what it costs and gives. */
final class ResearchScreen extends Screen {
    private static final int BOX_W = 92, BOX_H = 24, STEP_X = 104, STEP_Y = 30, DETAILS = 66, TITLE = 18;
    private static final int DONE = 0xFF3E7D42, QUEUED = 0xFF2F6299, OPEN = 0xFF8A6A2C, LOCKED = 0xFF4A4A4A, LINE = 0xFF6B6B6B;

    private record Place(int x, int y) {}

    private final Map<String, Place> places = new HashMap<>();
    private String chosen;
    private double shiftX = 6, shiftY = TITLE + 8;
    /** How large the tree is drawn, and the size it moves towards, so that the wheel zooms smoothly. */
    private double zoom = 1, zoomTo = 1;
    private static final double LEAST_ZOOM = 0.4, MOST_ZOOM = 2.0;
    private Button button;
    private EditBox search;
    /** What the player looks for, in small letters. */
    private String words = "";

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
        order();
        if (chosen == null) chosen = first();
        if (chosen != null) choose(chosen);
        else move(0, 0);
        button = addRenderableWidget(Button.builder(Component.empty(), b -> toggle()).bounds(width - 108, height - 28, 100, 20).build());
        search = new EditBox(font, width - 118, 2, 112, 14, Component.translatable("message.ferroworks.recipes.search"));
        search.setHint(Component.translatable("message.ferroworks.recipes.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setValue(words);
        search.setResponder(this::look);
        addRenderableWidget(search);
        Checkbox line = Checkbox.builder(Component.translatable("message.ferroworks.research.line"), font).selected(ClientOptions.RESEARCH_LINE.get())
                .onValueChange((c, on) -> {
                    ClientOptions.RESEARCH_LINE.set(on);
                    ClientOptions.SPEC.save();
                }).tooltip(Tooltip.create(Component.translatable("message.ferroworks.research.line.help"))).build();
        line.setPosition(width - 126 - line.getWidth(), 1);
        addRenderableWidget(line);
    }

    /** Shows the first technology that fits the words, unless the chosen one does. */
    private void look(String now) {
        words = now.strip().toLowerCase(Locale.ROOT);
        if (words.isEmpty() || chosen != null && research().tech(chosen) != null && fits(research().tech(chosen))) return;
        research().techs().stream().filter(this::fits).findFirst().ifPresent(t -> choose(t.name()));
    }

    /** Whether the words are in the name of a technology or of something that it allows. */
    private boolean fits(Research.Tech t) {
        if (words.isEmpty() || contains(Technology.title(t.name()))) return true;
        Technology full = full(t.name());
        return full != null && (full.unlocks().stream().anyMatch(i -> contains(i.getDescription())) || full.recipes().stream().anyMatch(id -> contains(recipe(id))));
    }

    private boolean contains(Component name) {
        return name.getString().toLowerCase(Locale.ROOT).contains(words);
    }

    private static Component recipe(ResourceLocation id) {
        return Component.translatable("recipe." + id.getNamespace() + "." + id.getPath().replace('/', '.'));
    }

    /** Chooses a technology and brings it into the middle. */
    private void choose(String name) {
        chosen = name;
        Place p = places.get(name);
        if (p == null) return;
        shiftX = (width - BOX_W * zoom) / 2.0 - p.x * zoom;
        shiftY = (TITLE + height - DETAILS - BOX_H * zoom) / 2.0 - p.y * zoom;
        move(0, 0);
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

    /**
     * Puts the technologies of each column in the order of what they need, so that lines between columns cross less.
     * A few passes from the left and from the right are enough for a tree of this size.
     */
    private void order() {
        Map<Integer, List<String>> columns = new HashMap<>();
        for (Research.Tech t : research().techs()) columns.computeIfAbsent(depth(t, 0), k -> new ArrayList<>()).add(t.name());
        List<Integer> keys = new ArrayList<>(columns.keySet());
        keys.sort(null);
        Map<String, Double> row = new HashMap<>();
        places.forEach((name, place) -> row.put(name, (double) place.y));
        for (int pass = 0; pass < 4; pass++) {
            boolean forward = pass % 2 == 0;
            for (int k = 0; k < keys.size(); k++) {
                List<String> column = columns.get(keys.get(forward ? k : keys.size() - 1 - k));
                Map<String, Double> wish = new HashMap<>();
                for (String name : column) {
                    List<Double> near = new ArrayList<>();
                    Research.Tech t = research().tech(name);
                    if (forward) {
                        for (String before : t.requires()) if (row.containsKey(before)) near.add(row.get(before));
                    } else {
                        for (Research.Tech other : research().techs()) if (other.requires().contains(name) && row.containsKey(other.name())) near.add(row.get(other.name()));
                    }
                    wish.put(name, near.isEmpty() ? row.get(name) : near.stream().mapToDouble(Double::doubleValue).average().orElse(row.get(name)));
                }
                column.sort((a, b) -> Double.compare(wish.get(a), wish.get(b)));
                for (int i = 0; i < column.size(); i++) {
                    places.put(column.get(i), new Place(places.get(column.get(i)).x, i * STEP_Y));
                    row.put(column.get(i), (double) i * STEP_Y);
                }
            }
        }
    }

    private int sx(Place p) {
        return (int) Math.round(shiftX + p.x * zoom);
    }

    private int sy(Place p) {
        return (int) Math.round(shiftY + p.y * zoom);
    }

    /** Zooms towards a point on the screen, so that what is under the mouse stays there. */
    private void zoomAt(double factor, double mouseX, double mouseY) {
        double next = Math.max(LEAST_ZOOM, Math.min(MOST_ZOOM, zoomTo * factor));
        double wx = (mouseX - shiftX) / zoom, wy = (mouseY - shiftY) / zoom;
        zoomTo = next;
        // The shift follows the zoom that is drawn, see settle().
        anchorX = mouseX;
        anchorY = mouseY;
        anchorWX = wx;
        anchorWY = wy;
        anchored = true;
    }

    private boolean anchored;
    private double anchorX, anchorY, anchorWX, anchorWY;

    /** Moves the drawn zoom towards the wanted one and keeps the anchor point still. */
    private void settle() {
        if (Math.abs(zoomTo - zoom) < 0.002) zoom = zoomTo;
        else zoom += (zoomTo - zoom) * 0.35;
        if (anchored) {
            shiftX = anchorX - anchorWX * zoom;
            shiftY = anchorY - anchorWY * zoom;
            if (zoom == zoomTo) anchored = false;
            move(0, 0);
        }
    }

    private void resetZoom() {
        zoomTo = 1;
        anchored = false;
    }

    /** The three small zoom buttons: -, +, and reset. */
    private int zoomButtonAt(double mouseX, double mouseY) {
        int y = height - DETAILS - 16;
        if (mouseY < y || mouseY >= y + 13) return -1;
        if (mouseX >= 36 && mouseX < 58) return 2;
        for (int i = 0; i < 2; i++) if (mouseX >= 6 + i * 15 && mouseX < 6 + i * 15 + 13) return i;
        return -1;
    }

    /** Moves the tree, but never out of sight. */
    private void move(double dx, double dy) {
        int right = 0, bottom = 0;
        for (Place p : places.values()) {
            right = Math.max(right, p.x + BOX_W);
            bottom = Math.max(bottom, p.y + BOX_H);
        }
        shiftX = clamp(shiftX + dx, width - 6 - right * zoom, 6);
        shiftY = clamp(shiftY + dy, height - DETAILS - 8 - bottom * zoom, TITLE + 8);
    }

    /** Keeps a value between low and high, and in the middle when there is more room than the tree needs. */
    private static double clamp(double value, double low, double high) {
        return low > high ? (low + high) / 2 : Math.max(low, Math.min(high, value));
    }

    private void toggle() {
        if (chosen != null) PacketDistributor.sendToServer(new Packets.Queue(chosen, !research().queue().contains(chosen)));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Research r = research();
        boolean queued = chosen != null && r.queue().contains(chosen);
        Research.Tech t = chosen == null ? null : r.tech(chosen);
        button.visible = t != null && (queued || !r.isOver(t));
        int before = queued || t == null ? 0 : r.before(chosen).size();
        button.setMessage(before > 0 ? Component.translatable("message.ferroworks.research.queue_all", before + 1)
                : Component.translatable("message.ferroworks.research." + (queued ? "cancel" : r.queue().isEmpty() ? "start" : "queue")));
        settle();
        super.render(g, mouseX, mouseY, partial);
        if (zoomButtonAt(mouseX, mouseY) >= 0) {
            setTooltipForNextRenderPass(Tooltip.splitTooltip(minecraft, Component.translatable("message.ferroworks.research.zoom.help")));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        Research r = research();
        g.fill(0, 0, width, height, 0xFF15191D);
        g.enableScissor(0, TITLE, width, height - DETAILS);
        // A faint grid, so that moving and zooming can be seen.
        int grid = Math.max(8, (int) Math.round(26 * zoom));
        for (int gx = Math.floorMod((int) shiftX, grid); gx < width; gx += grid) g.fill(gx, TITLE, gx + 1, height - DETAILS, 0xFF1C2126);
        for (int gy = TITLE + Math.floorMod((int) shiftY - TITLE, grid); gy < height - DETAILS; gy += grid) g.fill(0, gy, width, gy + 1, 0xFF1C2126);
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
        g.fill(0, 0, width, TITLE, 0xFF232A30);
        g.fill(0, TITLE - 1, width, TITLE, 0xFF4A545E);
        g.drawString(font, title, 8, 5, 0xFFFFFF);
        g.fill(0, height - DETAILS, width, height, 0xFF232A30);
        g.fill(0, height - DETAILS, width, height - DETAILS + 1, 0xFF4A545E);
        zoomButtons(g, mouseX, mouseY);
        if (chosen != null && r.tech(chosen) != null) details(g, r, r.tech(chosen), mouseX, mouseY);
    }

    private void line(GuiGraphics g, Place from, Place to, int color) {
        int x0 = sx(from) + (int) Math.round(BOX_W * zoom), y0 = sy(from) + (int) Math.round(BOX_H * zoom / 2), x1 = sx(to), y1 = sy(to) + (int) Math.round(BOX_H * zoom / 2);
        // The bend lies just before the target, where no other box is.
        int bend = x1 - Math.max(2, (int) Math.round((STEP_X - BOX_W) / 2.0 * zoom));
        g.hLine(x0, bend, y0, color);
        g.vLine(bend, Math.min(y0, y1), Math.max(y0, y1), color);
        g.hLine(bend, x1, y1, color);
        if (color != LINE) g.fill(bend, Math.min(y0, y1), bend + 2, Math.max(y0, y1) + 1, color);
        // An arrow head pointing into the technology that needs it.
        int a = Math.max(2, (int) Math.round(3 * zoom));
        for (int i = 0; i < a; i++) g.fill(x1 - a + i, y1 - (a - i) + 1, x1 - a + i + 1, y1 + (a - i), color);
    }

    private void zoomButtons(GuiGraphics g, int mouseX, int mouseY) {
        int y = height - DETAILS - 16, under = zoomButtonAt(mouseX, mouseY);
        String[] labels = {"-", "+", "1:1"};
        for (int i = 0; i < 3; i++) {
            int x = 6 + i * 15, w = i == 2 ? 22 : 13;
            g.fill(x, y, x + w, y + 13, 0xFF0D0F11);
            g.fill(x + 1, y + 1, x + w - 1, y + 12, under == i ? 0xFF5C6771 : 0xFF3A424A);
            g.drawString(font, labels[i], x + (w - font.width(labels[i])) / 2, y + 3, 0xFFE4E8EC, false);
        }
        String percent = Math.round(zoom * 100) + "%";
        g.drawString(font, percent, 6 + 2 * 15 + 26, y + 3, 0xFFA7B0B8, false);
    }

    private static Technology full(String tech) {
        return Minecraft.getInstance().level.registryAccess().registryOrThrow(Technology.REGISTRY).get(ResourceLocation.parse(tech));
    }

    static Item icon(String tech) {
        Technology t = full(tech);
        return t == null ? net.minecraft.world.item.Items.BARRIER : t.icon();
    }

    private void box(GuiGraphics g, Research r, Research.Tech t) {
        Place p = places.get(t.name());
        int x = sx(p), y = sy(p), place = r.queue().indexOf(t.name());
        int color = r.isOver(t) ? DONE : place >= 0 ? QUEUED : r.canQueue(t.name()) ? OPEN : LOCKED;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) zoom, (float) zoom, 1);
        x = 0;
        y = 0;
        g.fill(x - 1, y - 1, x + BOX_W + 1, y + BOX_H + 1, t.name().equals(chosen) ? 0xFFFFFFFF : 0xFF0D0F11);
        g.fill(x, y, x + BOX_W, y + 1, 0x40FFFFFF);
        g.fill(x, y, x + BOX_W, y + BOX_H, color);
        long done = r.progress().getOrDefault(t.name(), 0L);
        if (done > 0) g.fill(x, y + BOX_H - 2, x + (int) (BOX_W * done / r.total(t)), y + BOX_H, 0xFF6FCF75);
        g.renderItem(new ItemStack(icon(t.name())), x + 3, y + 4);
        List<FormattedCharSequence> lines = font.split(t.endless() ? Technology.title(t.name()).copy().append(" " + (r.level(t.name()) + 1)) : Technology.title(t.name()), BOX_W - 24);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(font, lines.get(i), x + 22, y + (lines.size() == 1 ? 8 : 3 + i * 9), 0xFFFFFF);
        }
        if (place >= 0) g.drawString(font, String.valueOf(place + 1), x + BOX_W - 7, y + 2, 0xFFFFD060);
        if (!fits(t)) g.fill(RenderType.guiOverlay(), x - 1, y - 1, x + BOX_W + 1, y + BOX_H + 1, 0xC0101010);
        g.pose().popPose();
    }

    private void details(GuiGraphics g, Research r, Research.Tech t, int mouseX, int mouseY) {
        int y = height - DETAILS + 6, x = 8;
        x = g.drawString(font, Technology.title(r, t), x, y, 0xFFFFFF) + 10;
        List<Research.Tech> missing = r.isOver(t) || r.queue().contains(t.name()) ? List.of() : r.before(t.name());
        if (!missing.isEmpty()) {
            MutableComponent names = Component.empty();
            for (Research.Tech b : missing) names.append(names.getSiblings().isEmpty() ? "" : ", ").append(Technology.title(b.name()));
            Component text = Component.translatable("message.ferroworks.research.first", names);
            int room = width - 116 - x;
            g.drawString(font, font.width(text) <= room ? text.getString() : font.plainSubstrByWidth(text.getString(), room - 6) + "…", x, y, 0xF0A050);
            if (mouseX >= x && mouseX < x + room && mouseY >= y - 1 && mouseY < y + 10) setTooltipForNextRenderPass(Tooltip.splitTooltip(minecraft, text));
        }
        x = 8;
        if (r.isOver(t)) {
            g.drawString(font, Component.translatable("message.ferroworks.research.done"), width - 108, y, 0x7FE087);
        } else {
            g.drawString(font, r.progress().getOrDefault(t.name(), 0L) * 100 / r.total(t) + "%", width - 108, y, 0xFFFFFF);
        }
        x = label(g, "cost", x, y + 16);
        ItemStack under = ItemStack.EMPTY;
        Component tip = null;
        for (int i = 0; i < t.packs().length; i++) {
            if (t.packs()[i] == 0) continue;
            under = item(g, new ItemStack(Content.PACKS.get(i).get()), x, y + 12, mouseX, mouseY, under);
            x += 14;
            // Packs of which it takes the same number share it.
            int next = i + 1;
            while (next < t.packs().length && t.packs()[next] == 0) next++;
            if (next < t.packs().length && t.packs()[next] == t.packs()[i]) continue;
            x = g.drawString(font, "× " + t.packs()[i] * r.units(t), x + 4, y + 16, 0xFFFFFF) + 8;
        }
        if (!r.isOver(t)) g.drawString(font, time(t), x, y + 16, 0xB0B0B0);
        x = label(g, "gives", 8, y + 38);
        Technology full = full(t.name());
        for (Item item : full == null ? List.<Item>of() : full.unlocks()) {
            under = item(g, new ItemStack(item), x, y + 34, mouseX, mouseY, under);
            x += 20;
        }
        for (ResourceLocation id : full == null ? List.<ResourceLocation>of() : full.recipes()) {
            if (!(minecraft.level.getRecipeManager().byKey(id).map(net.minecraft.world.item.crafting.RecipeHolder::value).orElse(null) instanceof MachineRecipe m)) continue;
            FluidIcons.recipe(g, m, x, y + 34);
            if (mouseX >= x && mouseY >= y + 34 && mouseX < x + 16 && mouseY < y + 50) {
                tip = recipe(id);
            }
            x += 20;
        }
        if (tip != null) setTooltipForNextRenderPass(tip);
        if (t.labSpeed() > 0) x = g.drawString(font, Component.translatable("message.ferroworks.research.lab_speed", t.labSpeed()), x, y + 38, 0xFFFFFF) + 8;
        if (t.damage() > 0) g.drawString(font, Component.translatable("message.ferroworks.research.turret_damage", t.damage()), x, y + 38, 0xFFFFFF);
        if (t.speed() > 0) g.drawString(font, Component.translatable("message.ferroworks.research.robot_speed", t.speed()), x, y + 38, 0xFFFFFF);
        if (t.cargo() > 0) g.drawString(font, Component.translatable("message.ferroworks.research.robot_cargo", t.cargo()), x, y + 38, 0xFFFFFF);
        if (t.mining() > 0) g.drawString(font, Component.translatable("message.ferroworks.research.mining", t.mining()), x, y + 38, 0xFFFFFF);
        if (!under.isEmpty()) {
            ItemStack show = under;
            setTooltipForNextRenderPass(show.getHoverName());
        }
    }

    /** How long it takes with the labs that work now, or with a single one. */
    static Component time(Research.Tech t) {
        ClientFactory c = ClientFactory.INSTANCE;
        String time = NodeScreen.duration(c.secondsFor(t));
        return c.strength == 0 ? Component.translatable("message.ferroworks.research.time_one", time)
                : c.labs == 1 ? Component.translatable("message.ferroworks.research.time_yours", time) : Component.translatable("message.ferroworks.research.time", time, c.labs);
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
        int zoomButton = zoomButtonAt(mouseX, mouseY);
        if (zoomButton >= 0) {
            if (zoomButton == 0) zoomAt(1 / 1.25, width / 2.0, (TITLE + height - DETAILS) / 2.0);
            else if (zoomButton == 1) zoomAt(1.25, width / 2.0, (TITLE + height - DETAILS) / 2.0);
            else resetZoom();
            return true;
        }
        setFocused(null);
        if (mouseY < TITLE || mouseY > height - DETAILS) return false;
        double x = (mouseX - shiftX) / zoom, y = (mouseY - shiftY) / zoom;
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
        // The wheel zooms around the mouse. With Shift it moves the tree up and down, and a sideways wheel moves it sideways.
        if (hasShiftDown()) move(0, dy * 30);
        else if (dx != 0) move(dx * 60, 0);
        else if (dy != 0) zoomAt(dy > 0 ? 1.15 : 1 / 1.15, mouseX, mouseY);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (!search.isFocused() && FerroworksClient.RESEARCH.matches(key, scan)) {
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
