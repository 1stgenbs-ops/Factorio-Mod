package ferroworks.mod;

import com.mojang.logging.LogUtils;
import ferroworks.mod.net.Packets;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(Ferroworks.ID)
public final class Ferroworks {
    public static final String ID = "ferroworks";
    public static final Logger LOG = LogUtils.getLogger();

    public Ferroworks(IEventBus bus) {
        Content.register(bus);
        bus.addListener(Packets::register);
        FactoryLevel.register(NeoForge.EVENT_BUS);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
