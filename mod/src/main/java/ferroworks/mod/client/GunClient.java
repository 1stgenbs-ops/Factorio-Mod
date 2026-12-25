package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.combat.Arsenal;
import ferroworks.mod.combat.GunItem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.EnumMap;
import java.util.Map;

/** How guns and enemies look, and the ammunition beside the hotbar. */
final class GunClient {
    private GunClient() {}

    static void register(IEventBus bus, IEventBus game) {
        bus.addListener((RegisterParticleProvidersEvent e) -> e.registerSpriteSet(Arsenal.TRACER.get(), TracerParticle::provider));
        bus.addListener((RegisterParticleProvidersEvent e) -> e.registerSpriteSet(Arsenal.FLASH.get(), FlashParticle::provider));
        bus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            e.registerLayerDefinition(SkitterRenderer.LAYER, () -> Shapes.load("skitter"));
            e.registerLayerDefinition(SkitterRenderer.SPITTER, () -> Shapes.load("spitter"));
            e.registerLayerDefinition(WormRenderer.LAYER, () -> Shapes.load("worm"));
            e.registerLayerDefinition(AcidRenderer.LAYER, AcidRenderer::create);
        });
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            Content.WORMS.forEach((w, t) -> e.registerEntityRenderer(t.get(), c -> new WormRenderer(c, w)));
            e.registerEntityRenderer(Content.ACID.get(), AcidRenderer::new);
            e.registerEntityRenderer(Arsenal.ROCKET.get(), RocketRenderer::new);
            e.registerEntityRenderer(Arsenal.THROWN_ENTITY.get(), c -> new ThrownItemRenderer<>(c, 0.8F, false));
            e.registerEntityRenderer(Arsenal.CLOUD.get(), NoopRenderer::new);
        });
        bus.addListener((RegisterClientExtensionsEvent e) -> e.registerItem(new Holding(), Arsenal.GUNS.values().stream().map(g -> g.get()).toArray(Item[]::new)));
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.HOTBAR, Ferroworks.id("ammo"), GunClient::ammo));
        // Whoever uses an item walks at a fifth of the speed. Not with a gun.
        game.addListener((MovementInputUpdateEvent e) -> {
            Player p = e.getEntity();
            if (!p.isUsingItem() || p.isPassenger() || !(p.getUseItem().getItem() instanceof GunItem)) return;
            e.getInput().leftImpulse *= 5;
            e.getInput().forwardImpulse *= 5;
        });
    }

    private static final class Holding implements IClientItemExtensions {
        /** Per arm: the gun that was shot last, until it is back up. */
        private final Map<HumanoidArm, Item> shot = new EnumMap<>(HumanoidArm.class);

        @Override
        public HumanoidModel.ArmPose getArmPose(LivingEntity by, InteractionHand hand, ItemStack stack) {
            return HumanoidModel.ArmPose.CROSSBOW_HOLD;
        }

        /** Kicks the gun back after each shot and holds it up meanwhile. The game places it as always afterwards. */
        @Override
        public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer p, HumanoidArm arm, ItemStack stack, float partial, float equip, float swing) {
            if (!(stack.getItem() instanceof GunItem g)) return false;
            float left = GunItem.loaded(stack).ready() - p.level().getGameTime() - partial, kick = Math.min(6, g.gun.pause);
            float back = Mth.clamp((left - g.gun.pause + kick) / kick, 0, 1) * Math.min(1, g.gun.pause / 8F + 0.2F);
            // The game lowers whatever is used, as if it was put away. That would hide the gun at every click.
            if (p.isUsingItem() && (p.getUsedItemHand() == InteractionHand.MAIN_HAND) == (arm == p.getMainArm())) shot.put(arm, g);
            else if (equip < 0.01 || shot.get(arm) != g) shot.remove(arm);
            if (shot.containsKey(arm)) pose.translate(0, equip * 0.6, 0);
            pose.translate(0, back * 0.02, back * 0.12);
            pose.mulPose(Axis.XP.rotationDegrees(back * 5));
            return false;
        }
    }

    private static void ammo(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        ItemStack held = mc.player.getMainHandItem().getItem() instanceof GunItem ? mc.player.getMainHandItem() : mc.player.getOffhandItem();
        if (!(held.getItem() instanceof GunItem gun)) return;
        // Beside the hotbar and the slot for the other hand.
        int x = g.guiWidth() / 2 + 91 + (mc.player.getMainArm() == HumanoidArm.LEFT ? 30 : 6), y = g.guiHeight() - 19;
        ItemStack ammo = gun.shows(mc.player, held);
        if (ammo.isEmpty()) {
            g.renderItem(new ItemStack(held.getItem()), x, y);
            g.drawString(mc.font, "0", x + 19, y + 4, 0xFF6050);
            return;
        }
        g.renderItem(ammo, x, y);
        int rounds = GunItem.loaded(held).rounds();
        String spare = mc.player.hasInfiniteMaterials() ? "∞" : String.valueOf(gun.spare(mc.player, ammo.getItem()));
        int end = g.drawString(mc.font, String.valueOf(rounds), x + 19, y + 4, 0xFFFFFF);
        g.drawString(mc.font, " / " + spare, end, y + 4, 0xB0B0B0);
    }
}
