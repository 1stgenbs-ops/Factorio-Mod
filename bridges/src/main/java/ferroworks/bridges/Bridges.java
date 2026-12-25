package ferroworks.bridges;

import ferroworks.bridges.ae2.AeBridge;
import ferroworks.bridges.mekanism.MekanismBridge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;

/**
 * Closer ties to other mods than their pipes and cables need, which Ferroworks knows by itself. The classes of a
 * bridge are only loaded together with its mod.
 */
@Mod(Bridges.ID)
public final class Bridges {
    public static final String ID = "ferroworks_bridges";

    public Bridges(IEventBus bus) {
        if (ModList.get().isLoaded("ae2")) AeBridge.init(bus);
        if (ModList.get().isLoaded("mekanism")) MekanismBridge.init(bus);
    }
}
