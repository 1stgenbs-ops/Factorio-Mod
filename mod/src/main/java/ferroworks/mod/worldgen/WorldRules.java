package ferroworks.mod.worldgen;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;

import java.util.List;
import java.util.Map;

/**
 * Game rules for ore, oil and nests in new land. A player sets them on the screen for a new world. Later changes
 * count for land that nobody has seen yet, and for how much is in deposits that nobody has touched.
 */
public final class WorldRules {
    /** Patches in the same area, blocks in a patch, and items in a block, in percent. */
    public static final GameRules.Key<GameRules.IntegerValue> ORE_FREQUENCY = rule("OreFrequency", 100), ORE_SIZE = rule("OreSize", 100),
            ORE_RICHNESS = rule("OreRichness", 100), OIL_FREQUENCY = rule("OilFrequency", 100), OIL_RICHNESS = rule("OilRichness", 100);
    /** Blocks around the start without nests, and the chance of nests outside of it in percent. */
    public static final GameRules.Key<GameRules.IntegerValue> NEST_DISTANCE = rule("NestDistance", 250), NEST_FREQUENCY = rule("NestFrequency", 100);

    /** Whether a reactor melts when a player lets it run too hot. Otherwise all of them shut down before that. */
    public static final GameRules.Key<GameRules.BooleanValue> MELTDOWN = GameRules.register("ferroworksMeltdown", GameRules.Category.MISC,
            GameRules.BooleanValue.create(false));

    /** Whether the weapons of players burn, break and blow up blocks, and whether that includes machines and chests. */
    public static final GameRules.Key<GameRules.BooleanValue> WEAPONS = GameRules.register("ferroworksWeaponDamage", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true)),
            WEAPONS_MACHINES = GameRules.register("ferroworksWeaponsHitMachines", GameRules.Category.PLAYER, GameRules.BooleanValue.create(false));

    public static final List<GameRules.Key<GameRules.IntegerValue>> ALL = List.of(ORE_FREQUENCY, OIL_FREQUENCY, ORE_SIZE, OIL_RICHNESS, ORE_RICHNESS,
            NEST_FREQUENCY, NEST_DISTANCE);

    /** What a slider offers. Halves and doubles in the same number of steps. */
    public static final int[] PERCENT = {17, 25, 33, 50, 75, 100, 133, 200, 300, 400, 600}, DISTANCE = {50, 100, 150, 200, 250, 300, 400, 500, 750, 1000, 2000};

    public enum Preset {
        NORMAL(Map.of()),
        RICH(Map.of(ORE_SIZE, 133, ORE_RICHNESS, 300, OIL_RICHNESS, 200)),
        FAR_APART(Map.of(ORE_FREQUENCY, 33, ORE_SIZE, 300, ORE_RICHNESS, 200, OIL_FREQUENCY, 50, OIL_RICHNESS, 200)),
        DEATH_WORLD(Map.of(NEST_DISTANCE, 100, NEST_FREQUENCY, 300));

        private final Map<GameRules.Key<GameRules.IntegerValue>, Integer> values;

        Preset(Map<GameRules.Key<GameRules.IntegerValue>, Integer> values) {
            this.values = values;
        }

        public int get(GameRules.Key<GameRules.IntegerValue> rule) {
            return values.getOrDefault(rule, rule == NEST_DISTANCE ? 250 : 100);
        }

        /** The preset with exactly these rules, or null. */
        public static Preset of(GameRules rules) {
            for (Preset p : values()) if (ALL.stream().allMatch(r -> rules.getInt(r) == p.get(r))) return p;
            return null;
        }
    }

    private WorldRules() {}

    /** Makes the rules known. They have to exist before any world is loaded. */
    public static void init() {}

    private static GameRules.Key<GameRules.IntegerValue> rule(String name, int value) {
        return GameRules.register("ferroworks" + name, GameRules.Category.MISC, GameRules.IntegerValue.create(value, WorldRules::changed));
    }

    private static void changed(MinecraftServer server, GameRules.IntegerValue now) {
        DepositMap.forget();
    }

    /** A rule in percent as a factor. Numbers from the command line can be anything. */
    static double factor(GameRules rules, GameRules.Key<GameRules.IntegerValue> rule) {
        return Math.clamp(rules.getInt(rule), 10, rule == ORE_RICHNESS || rule == OIL_RICHNESS ? 10_000 : 600) / 100.0;
    }

    public static double nests(GameRules rules) {
        return Math.clamp(rules.getInt(NEST_FREQUENCY), 0, 10_000) / 100.0;
    }

    public static int safe(GameRules rules) {
        return Math.max(0, rules.getInt(NEST_DISTANCE));
    }
}
