package ferroworks.mod.client;

import ferroworks.mod.swarm.SwarmLevel;
import ferroworks.mod.worldgen.WorldRules;
import ferroworks.mod.worldgen.WorldRules.Preset;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.GameRules;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Ore, oil and nests of a new world. Opens from a button on the World tab of vanilla's screen for new worlds. */
final class WorldRulesScreen extends Screen {
    private static final int WIDTH = 150, GAP = 10;

    private final Screen back;
    private final Consumer<GameRules> done;
    private final GameRules rules;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    /** Show the rules again after a preset has changed them. */
    private final List<Runnable> refresh = new ArrayList<>();
    private Button preset;

    private WorldRulesScreen(Screen back, GameRules rules, Consumer<GameRules> done) {
        super(text("title"));
        this.back = back;
        this.rules = rules;
        this.done = done;
    }

    /** Adds the button to the World tab. Its place in the grid follows vanilla's own rows. */
    static void addButton(ScreenEvent.Init.Post e) {
        if (!(e.getScreen() instanceof CreateWorldScreen screen)) return;
        WorldCreationUiState state = screen.getUiState();
        e.getListenersList().stream().filter(TabNavigationBar.class::isInstance).flatMap(bar -> ((TabNavigationBar) bar).children().stream())
                .filter(TabButton.class::isInstance).map(b -> ((TabButton) b).tab())
                .filter(t -> t instanceof GridLayoutTab && t.getTabTitle().getContents() instanceof TranslatableContents c && c.getKey().equals("createWorld.tab.world.title"))
                .findFirst().ifPresent(tab -> {
                    Button b = Button.builder(label(state.getGameRules()), x -> screen.getMinecraft().setScreen(
                            new WorldRulesScreen(screen, state.getGameRules().copy(), state::setGameRules))).width(2 * WIDTH + GAP).build();
                    state.addListener(s -> b.setMessage(label(s.getGameRules())));
                    GridLayout grid = ObfuscationReflectionHelper.getPrivateValue(GridLayoutTab.class, (GridLayoutTab) tab, "layout");
                    grid.addChild(b, 3, 0, 1, 2);
                });
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("options.ferroworks." + key, args);
    }

    private static Component label(GameRules rules) {
        return CommonComponents.optionNameValue(text("title"), name(Preset.of(rules)));
    }

    private static Component name(Preset p) {
        return text("preset." + (p == null ? "custom" : p.name().toLowerCase(Locale.ROOT)));
    }

    private static Tooltip help(String key) {
        return Tooltip.create(text(key + ".help"));
    }

    @Override
    protected void init() {
        refresh.clear();
        layout.addTitleHeader(title, font);
        GridLayout grid = layout.addToContents(new GridLayout().columnSpacing(GAP).rowSpacing(4));
        GridLayout.RowHelper rows = grid.createRowHelper(2);
        preset = rows.addChild(Button.builder(Component.empty(), b -> {
            Preset now = Preset.of(rules);
            Preset next = Preset.values()[now == null ? 0 : (now.ordinal() + 1) % Preset.values().length];
            WorldRules.ALL.forEach(r -> rules.getRule(r).set(next.get(r), null));
            refresh.forEach(Runnable::run);
            showPreset();
        }).width(2 * WIDTH + GAP).build(), 2);
        rows.addChild(new Steps("ore_frequency", WorldRules.ORE_FREQUENCY, WorldRules.PERCENT));
        rows.addChild(new Steps("oil_frequency", WorldRules.OIL_FREQUENCY, WorldRules.PERCENT));
        rows.addChild(new Steps("ore_size", WorldRules.ORE_SIZE, WorldRules.PERCENT));
        rows.addChild(new Steps("oil_richness", WorldRules.OIL_RICHNESS, WorldRules.PERCENT));
        rows.addChild(new Steps("ore_richness", WorldRules.ORE_RICHNESS, WorldRules.PERCENT));
        rows.addChild(toggle("nests", SwarmLevel.NESTS, WIDTH));
        rows.addChild(new Steps("nest_frequency", WorldRules.NEST_FREQUENCY, WorldRules.PERCENT));
        rows.addChild(new Steps("nest_distance", WorldRules.NEST_DISTANCE, WorldRules.DISTANCE));
        rows.addChild(toggle("attacks", SwarmLevel.ATTACKS, WIDTH));
        rows.addChild(toggle("meltdown", WorldRules.MELTDOWN, WIDTH));
        rows.addChild(toggle("weapons", WorldRules.WEAPONS, WIDTH));
        rows.addChild(toggle("weapons_machines", WorldRules.WEAPONS_MACHINES, WIDTH));
        LinearLayout buttons = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        buttons.addChild(Button.builder(CommonComponents.GUI_DONE, b -> {
            done.accept(rules);
            onClose();
        }).build());
        buttons.addChild(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).build());
        layout.visitWidgets(this::addRenderableWidget);
        showPreset();
        repositionElements();
    }

    private void showPreset() {
        Preset p = Preset.of(rules);
        preset.setMessage(CommonComponents.optionNameValue(text("preset"), name(p)));
        preset.setTooltip(p == null ? null : help("preset." + p.name().toLowerCase(Locale.ROOT)));
    }

    private CycleButton<Boolean> toggle(String key, GameRules.Key<GameRules.BooleanValue> rule, int width) {
        return CycleButton.onOffBuilder(rules.getBoolean(rule)).withTooltip(on -> help(key))
                .create(0, 0, width, 20, text(key), (b, on) -> rules.getRule(rule).set(on, null));
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    /** A slider that jumps between fixed values. A value from the command line that is not among them stays until the slider moves. */
    private final class Steps extends AbstractSliderButton {
        private final String key;
        private final GameRules.Key<GameRules.IntegerValue> rule;
        private final int[] steps;

        Steps(String key, GameRules.Key<GameRules.IntegerValue> rule, int[] steps) {
            super(0, 0, WIDTH, 20, Component.empty(), 0);
            this.key = key;
            this.rule = rule;
            this.steps = steps;
            setTooltip(help(key));
            refresh.add(this::show);
            show();
        }

        private void show() {
            int at = Arrays.binarySearch(steps, rules.getInt(rule));
            value = Math.min(at < 0 ? -at - 1 : at, steps.length - 1) / (steps.length - 1.0);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int now = rules.getInt(rule);
            setMessage(CommonComponents.optionNameValue(text(key), text(rule == WorldRules.NEST_DISTANCE ? "blocks" : "percent", now)));
        }

        @Override
        protected void applyValue() {
            int at = (int) Math.round(value * (steps.length - 1));
            value = at / (steps.length - 1.0);
            rules.getRule(rule).set(steps[at], null);
            showPreset();
        }

        /** The arrow keys go one step at a time. */
        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            int by = key == 263 ? -1 : key == 262 ? 1 : 0;
            if (by == 0) return super.keyPressed(key, scan, modifiers);
            value = Math.clamp(value + by / (steps.length - 1.0), 0, 1);
            applyValue();
            updateMessage();
            return true;
        }
    }
}
