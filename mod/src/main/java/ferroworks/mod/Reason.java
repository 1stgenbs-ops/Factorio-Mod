package ferroworks.mod;

import ferroworks.core.Factory;
import ferroworks.core.fluid.Boiler;
import ferroworks.core.fluid.Engine;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.Generator;
import ferroworks.core.fluid.Mover;
import ferroworks.core.fluid.Pump;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.node.Beacon;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.node.Turret;
import ferroworks.core.power.Battery;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

/**
 * What a machine is doing, or what exactly keeps it from working. The core only knows a few states; the player gets
 * the reason behind them. Screens receive the number of a reason and that of the item or fluid it is about.
 */
public enum Reason {
    WORKING(Mood.GOOD), SHOOTING(Mood.GOOD), WATCHING(Mood.GOOD),
    IDLE(Mood.WAITS), NO_INPUT(Mood.WAITS), OUTPUT_FULL(Mood.WAITS), NO_SUN(Mood.WAITS), NOT_NEEDED(Mood.WAITS), STEAM_FULL(Mood.WAITS),
    FLUID_FULL(Mood.WAITS), NOTHING_TO_SMELT(Mood.WAITS), NOTHING_TO_TAKE(Mood.WAITS), NOTHING_TO_PUMP(Mood.WAITS), ORE_FULL(Mood.WAITS), CHARGING(Mood.WAITS),
    /** These name an item. */
    MISSING(Mood.WAITS, true), FULL_OF(Mood.WAITS, true), NO_ROOM(Mood.WAITS, true),
    /** These name a fluid. */
    MISSING_FLUID(Mood.WAITS, false), FULL_OF_FLUID(Mood.WAITS, false), NO_INPUT_FOR(Mood.STUCK, false), NO_OUTPUT_FOR(Mood.STUCK, false),
    NO_POLE(Mood.STUCK), NO_POWER(Mood.STUCK), LOW_POWER(Mood.STUCK), NO_FUEL(Mood.STUCK), NO_RECIPE(Mood.STUCK), NO_RESEARCH(Mood.STUCK),
    NO_CARDS(Mood.STUCK), NO_AMMO(Mood.STUCK), NO_WATER(Mood.STUCK), NO_STEAM(Mood.STUCK), NO_ORE(Mood.STUCK), NO_OIL(Mood.STUCK), NO_TURRET_OIL(Mood.STUCK), NO_ACID(Mood.STUCK),
    NO_SOURCE(Mood.STUCK), NO_TARGET(Mood.STUCK), NO_RESOURCES(Mood.STUCK), INCOMPLETE(Mood.STUCK), NOT_JOINED(Mood.STUCK), NOTHING_IN_REACH(Mood.STUCK), NO_INPUT_BLOCK(Mood.STUCK),
    NO_OUTPUT_BLOCK(Mood.STUCK), OVERHEATED(Mood.STUCK), TOO_COLD(Mood.STUCK), DISABLED(Mood.WAITS);

    /** Whether a machine works, waits for something that may come by itself, or needs the player. */
    public enum Mood {
        GOOD(ChatFormatting.GREEN), WAITS(ChatFormatting.YELLOW), STUCK(ChatFormatting.GOLD);

        public final ChatFormatting color;

        Mood(ChatFormatting color) {
            this.color = color;
        }
    }

    public final Mood mood;
    /** True when it is about an item, false for a fluid, and null for neither. */
    private final Boolean item;

    Reason(Mood mood) {
        this(mood, null);
    }

    Reason(Mood mood, Boolean item) {
        this.mood = mood;
        this.item = item;
    }

    /** @param what number of an item in the registry, or of a fluid in {@link Content#FLUIDS} */
    public MutableComponent text(int what) {
        String key = "status.ferroworks." + name().toLowerCase(Locale.ROOT);
        if (item == null) return Component.translatable(key);
        return Component.translatable(key, item ? BuiltInRegistries.ITEM.byId(what).getDescription()
                : MachineRecipe.Fluid.title(Content.FLUIDS.get(Math.clamp(what, 0, Content.FLUIDS.size() - 1))));
    }

    /** What the player can do about it, or null when there is nothing to do. */
    public Component help() {
        return mood != Mood.STUCK ? null : Component.translatable("status.ferroworks." + name().toLowerCase(Locale.ROOT) + ".help", Component.keybind("key.ferroworks.research"));
    }

    /** A reason and what it is about. */
    public record Found(Reason why, int what) {
        public MutableComponent text() {
            return why.text(what);
        }

        MutableComponent colored() {
            return text().withStyle(why.mood.color);
        }
    }

    private static Found item(Factory f, Reason why, int item) {
        return new Found(why, BuiltInRegistries.ITEM.getId(Content.item(f.catalog, item)));
    }

    private static Found fluid(Factory f, Reason why, int fluid) {
        return new Found(why, Content.FLUIDS.indexOf(f.catalog.fluids.name(fluid)));
    }

    public static Found of(Factory f, Node n) {
        Status s = n.status;
        if (s == Status.INCOMPLETE && Bodies.isApart(f, n)) return new Found(NOT_JOINED, 0);
        // Whoever has no electricity should hear of that before anything else is brought.
        if ((s == Status.NO_POWER || s == Status.NO_INPUT) && n instanceof Machine m && m.needsElectricity() && !(n instanceof Generator)) {
            if (m.net == null) return new Found(NO_POLE, 0);
            if (m.net.satisfaction == 0) return new Found(NO_POWER, 0);
        }
        Found found = switch (n) {
            case Crafter c -> crafter(f, c);
            case Lab l when s == Status.NO_INPUT && l.missing() != 0 -> item(f, MISSING, l.missing());
            case Inserter i -> inserter(f, i);
            // Batteries only say this when no pole reaches them.
            case Battery b when s == Status.NO_POWER -> new Found(NO_POLE, 0);
            // An engine at rest is only ready when it could work at once.
            case Engine e when s == Status.IDLE -> new Found(e.net == null ? NO_POLE : e.boxes()[0].segment.amount == 0 ? NO_STEAM : NOT_NEEDED, 0);
            default -> null;
        };
        return found != null ? found : new Found(plain(n), 0);
    }

    private static Found crafter(Factory f, Crafter c) {
        return switch (c.status) {
            case NO_INPUT -> c.isFurnace() ? new Found(NOTHING_TO_SMELT, 0) : c.missing() != 0 ? item(f, MISSING, c.missing())
                    : c.missingFluid() != 0 ? fluid(f, MISSING_FLUID, c.missingFluid()) : null;
            case OUTPUT_FULL -> c.stuck() != 0 ? item(f, FULL_OF, c.stuck()) : c.stuckFluid() != 0 ? fluid(f, FULL_OF_FLUID, c.stuckFluid()) : null;
            case NO_INPUT_BLOCK -> c.fluidWithoutPort(false) != 0 ? fluid(f, NO_INPUT_FOR, c.fluidWithoutPort(false)) : null;
            case NO_OUTPUT_BLOCK -> c.fluidWithoutPort(true) != 0 ? fluid(f, NO_OUTPUT_FOR, c.fluidWithoutPort(true)) : null;
            default -> null;
        };
    }

    private static Found inserter(Factory f, Inserter i) {
        if (i.status == Status.OUTPUT_FULL && i.hasTarget() && i.held() != 0) return item(f, NO_ROOM, i.held());
        if (i.status != Status.NO_INPUT && i.status != Status.OUTPUT_FULL) return null;
        return new Found(!i.hasSource() ? NO_SOURCE : !i.hasTarget() ? NO_TARGET : NOTHING_TO_TAKE, 0);
    }

    private static Reason plain(Node n) {
        return switch (n.status) {
            case IDLE -> n instanceof Turret ? WATCHING : n instanceof Beacon ? NOTHING_IN_REACH : n instanceof Engine || n instanceof Turbine ? NOT_NEEDED : IDLE;
            case WORKING -> n instanceof Turret ? SHOOTING : WORKING;
            case NO_POWER -> NO_POWER;
            // Laser turrets and roboports also say this while their own store fills up with all the power that they want.
            case LOW_POWER -> n instanceof Machine m && m.net != null && m.net.satisfaction >= Machine.FULL ? CHARGING : LOW_POWER;
            case NO_FUEL -> n instanceof FlameTurret ? NO_TURRET_OIL : NO_FUEL;
            case NO_RECIPE -> NO_RECIPE;
            case NO_INPUT -> switch (n) {
                case Boiler b -> NO_WATER;
                case Exchanger e -> NO_WATER;
                case Engine e -> NO_STEAM;
                case Turbine t -> NO_STEAM;
                case Mover m -> NOTHING_TO_PUMP;
                case Drill d -> NO_ACID;
                default -> NO_INPUT;
            };
            case OUTPUT_FULL -> switch (n) {
                case Boiler b -> STEAM_FULL;
                case Exchanger e -> STEAM_FULL;
                case Mover m -> FLUID_FULL;
                case Pump p -> FLUID_FULL;
                case Pumpjack p -> FLUID_FULL;
                case Drill d -> ORE_FULL;
                default -> OUTPUT_FULL;
            };
            case NO_RESOURCES -> n instanceof Drill ? NO_ORE : n instanceof Pumpjack ? NO_OIL : NO_RESOURCES;
            case INCOMPLETE -> INCOMPLETE;
            case NO_RESEARCH -> NO_RESEARCH;
            case NO_AMMO -> NO_AMMO;
            case NO_CARDS -> NO_CARDS;
            case NO_INPUT_BLOCK -> NO_INPUT_BLOCK;
            case NO_OUTPUT_BLOCK -> NO_OUTPUT_BLOCK;
            case OVERHEATED -> OVERHEATED;
            case TOO_COLD -> TOO_COLD;
            case NO_SUN -> NO_SUN;
            case DISABLED -> DISABLED;
        };
    }
}
