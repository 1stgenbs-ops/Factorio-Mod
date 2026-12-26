package ferroworks.mod;

import com.mojang.logging.LogUtils;
import ferroworks.mod.armor.Armory;
import ferroworks.mod.combat.Arsenal;
import ferroworks.mod.compat.TerraBlenderCompat;
import ferroworks.mod.link.FluidNames;
import ferroworks.mod.link.Links;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.ResearchCommand;
import ferroworks.mod.research.ResearchData;
import ferroworks.mod.research.Technology;
import ferroworks.mod.robot.Robots;
import ferroworks.mod.swarm.SwarmCommand;
import ferroworks.mod.swarm.SwarmLevel;
import ferroworks.mod.worldgen.WorldRules;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import org.slf4j.Logger;

@Mod(Ferroworks.ID)
public final class Ferroworks {
    public static final String ID = "ferroworks";
    public static final Logger LOG = LogUtils.getLogger();

    public Ferroworks(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, ServerOptions.SPEC);
        Content.register(bus);
        Arsenal.register(bus);
        Robots.register(bus);
        Armory.register(bus);
        SwarmLevel.init();
        WorldRules.init();
        bus.addListener(Packets::register);
        bus.addListener(Links::register);
        bus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(Technology.REGISTRY, Technology.CODEC, Technology.CODEC));
        ResearchData.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> {
            ResearchCommand.register(e.getDispatcher());
            SwarmCommand.register(e.getDispatcher());
        });
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> FluidNames.refresh());
        FactoryLevel.register(NeoForge.EVENT_BUS);
        // Without this mod there are no Ashen Craters, and uranium lies anywhere.
        if (ModList.get().isLoaded("terrablender")) TerraBlenderCompat.init(bus);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
