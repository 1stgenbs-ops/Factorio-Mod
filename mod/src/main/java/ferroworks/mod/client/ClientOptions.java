package ferroworks.mod.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** What each player can choose for themselves, in the settings of the mod. */
final class ClientOptions {
    private ClientOptions() {}

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    static final ModConfigSpec.BooleanValue RESEARCH_LINE = BUILDER.comment("Shows the technology in work in a corner of the screen while playing")
            .translation("config.ferroworks.research_line").define("researchLine", true);

    static final ModConfigSpec SPEC = BUILDER.build();
}
