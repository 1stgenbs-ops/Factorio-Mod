package ferroworks.mod;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/** The steps of the guide in the advancements that only the factory itself can see. Items and blocks tell the other ones. */
public enum Guide {
    POWER, RESEARCH, NEST, JOINED, BIG_MACHINE, NUCLEAR_REACTOR, ROBOT_BUILDS;

    private AdvancementHolder holder(ServerPlayer p) {
        return p.server.getAdvancements().get(Ferroworks.id("guide/" + name().toLowerCase(Locale.ROOT)));
    }

    /** Also true when a datapack has taken this step out. */
    public boolean reached(ServerPlayer p) {
        AdvancementHolder a = holder(p);
        return a == null || p.getAdvancements().getOrStartProgress(a).isDone();
    }

    public void reach(ServerPlayer p) {
        if (!reached(p)) p.getAdvancements().award(holder(p), "done");
    }

    /** For all players who are close enough to have had a part in it. */
    public void reach(ServerLevel level, BlockPos at, double range) {
        for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.blockPosition().closerThan(at, range)) reach(p);
    }
}
