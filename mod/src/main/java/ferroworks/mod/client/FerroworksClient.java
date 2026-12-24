package ferroworks.mod.client;

import ferroworks.mod.ClientHooks;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@Mod(value = Ferroworks.ID, dist = Dist.CLIENT)
public final class FerroworksClient {
    public FerroworksClient(IEventBus bus) {
        ClientFactory here = ClientFactory.INSTANCE;
        ClientHooks.receiver = here;
        ClientHooks.factory = here::factory;
        bus.addListener((RegisterMenuScreensEvent e) -> e.register(Content.MENU.get(), NodeScreen::new));

        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) here.tick();
        });
        game.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) here.unload(e.getChunk().getPos());
        });
        // Changing the dimension replaces the level.
        game.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) here.clear();
        });
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> here.clear());
        game.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) FactoryRenderer.INSTANCE.render(e);
        });
    }
}
