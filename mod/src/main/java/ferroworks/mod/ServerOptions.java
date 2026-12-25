package ferroworks.mod;

import net.neoforged.neoforge.common.ModConfigSpec;

/** What a server or a modpack can choose, in config/ferroworks-server.toml. */
public final class ServerOptions {
    private ServerOptions() {}

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** In percent. 100 is the slow, balanced default, so that ancient debris veins do not flood a pack's netherite. */
    public static final ModConfigSpec.IntValue ANCIENT_DEBRIS_YIELD = BUILDER
            .comment("Ancient debris in untouched veins of the Nether, in percent of the default.",
                    "100 is the slow, balanced default. 0 turns the veins off.")
            .translation("config.ferroworks.ancient_debris_yield").defineInRange("ancientDebrisYield", 100, 0, 10_000);

    /** In percent. Higher means veins lie closer together. */
    public static final ModConfigSpec.IntValue ANCIENT_DEBRIS_FREQUENCY = BUILDER
            .comment("How many ancient debris veins lie in the Nether, in percent of the default.",
                    "100 is the default, with about one vein in every 384 by 384 blocks. 0 turns the veins off.")
            .translation("config.ferroworks.ancient_debris_frequency").defineInRange("ancientDebrisFrequency", 100, 0, 1_000);

    public static final ModConfigSpec SPEC = BUILDER.build();

    /** A value in percent as a factor, or the default while no server config is loaded. */
    public static double factor(ModConfigSpec.IntValue value) {
        return (SPEC.isLoaded() ? value.get() : value.getDefault()) / 100.0;
    }
}
