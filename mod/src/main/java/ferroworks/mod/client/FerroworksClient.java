package ferroworks.mod.client;

import com.mojang.blaze3d.platform.InputConstants;
import ferroworks.mod.ClientHooks;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.Handling;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.net.Packets;
import ferroworks.mod.robot.BookItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@Mod(value = Ferroworks.ID, dist = Dist.CLIENT)
public final class FerroworksClient {
    private static final KeyMapping TURN = new KeyMapping("key.ferroworks.turn", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "itemGroup.ferroworks");

    private static final KeyMapping COPY = new KeyMapping("key.ferroworks.copy", KeyConflictContext.IN_GAME, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "itemGroup.ferroworks"),
            PASTE = new KeyMapping("key.ferroworks.paste", KeyConflictContext.IN_GAME, KeyModifier.CONTROL,
                    InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "itemGroup.ferroworks");

    static final KeyMapping RESEARCH = new KeyMapping("key.ferroworks.research", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "itemGroup.ferroworks");

    /** Does something to the machine that the player looks at. */
    private static void act(Minecraft mc, Handling.Deed deed) {
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        if (mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof MachineBlock) PacketDistributor.sendToServer(new Packets.Act(hit.getBlockPos(), deed));
    }

    public FerroworksClient(IEventBus bus, ModContainer mod) {
        mod.registerConfig(ModConfig.Type.CLIENT, ClientOptions.SPEC);
        mod.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        bus.addListener(ResearchLine::register);
        ClientFactory here = ClientFactory.INSTANCE;
        ClientHooks.receiver = here;
        ClientHooks.manual = () -> Minecraft.getInstance().setScreen(new ManualScreen());
        ClientHooks.factory = here::factory;
        ClientHooks.research = () -> here.research;
        bus.addListener((RegisterMenuScreensEvent e) -> e.register(Content.MENU.get(), NodeScreen::new));
        bus.addListener((RegisterMenuScreensEvent e) -> e.register(Content.TRAIN_MENU.get(), TrainScreen::new));

        bus.addListener(HullModel::wrap);

        bus.addListener((RegisterParticleProvidersEvent e) -> e.registerSpriteSet(Content.PLUME.get(), PlumeParticle::provider));

        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> Content.SKITTERS.forEach((s, t) -> e.registerEntityRenderer(t.get(), c -> new SkitterRenderer(c, s))));

        bus.addListener((RegisterClientExtensionsEvent e) -> Content.PIPE_FLUIDS.forEach((name, fluid) -> e.registerFluidType(new IClientFluidTypeExtensions() {
            @Override
            public ResourceLocation getStillTexture() {
                return Ferroworks.id("block/pipe_fluid");
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return getStillTexture();
            }

            @Override
            public int getTintColor() {
                return Content.FLUID_COLORS.get(name);
            }
        }, fluid.get().getFluidType())));

        bus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(TURN);
            e.register(RESEARCH);
            e.register(COPY);
            e.register(PASTE);
        });

        IEventBus game = NeoForge.EVENT_BUS;
        GunClient.register(bus, game);
        ArmorClient.register(bus, game);
        game.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (RESEARCH.consumeClick()) if (mc.level != null) mc.setScreen(new ResearchScreen());
            while (TURN.consumeClick()) {
                if (mc.player != null && !BlueprintPreview.held(mc.player).isEmpty()) PacketDistributor.sendToServer(new Packets.Turn());
                else act(mc, Screen.hasShiftDown() ? Handling.Deed.TURN_BACK : Handling.Deed.TURN);
            }
            while (COPY.consumeClick()) act(mc, Handling.Deed.COPY);
            while (PASTE.consumeClick()) act(mc, Handling.Deed.PASTE);
            if (mc.level != null && !mc.isPaused() && mc.level.tickRateManager().runsNormally()) here.tick();
            if (mc.level != null) TarFog.tick();
            else TarFog.clear();
        });
        // Turns the pages of a blueprint book.
        game.addListener((InputEvent.MouseScrollingEvent e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || !mc.player.isShiftKeyDown() || e.getScrollDeltaY() == 0 || !(BlueprintPreview.held(mc.player).getItem() instanceof BookItem)) return;
            PacketDistributor.sendToServer(new Packets.Leaf(e.getScrollDeltaY() > 0 ? -1 : 1));
            e.setCanceled(true);
        });
        game.addListener(TarFog::render);
        game.addListener(WorldRulesScreen::addButton);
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
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
            BlueprintPreview.render(e);
            Hologram.render(e);
            BeaconReach.render(e);
            RobotRenderer.orders(e);
            RobotRenderer.areas(e);
        });
    }
}
