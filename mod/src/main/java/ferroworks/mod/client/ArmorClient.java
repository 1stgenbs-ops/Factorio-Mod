package ferroworks.mod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.armor.Armory;
import ferroworks.mod.armor.Charge;
import ferroworks.mod.armor.GearItem;
import ferroworks.mod.armor.Grid;
import ferroworks.mod.armor.Suit;
import ferroworks.mod.armor.SuitItem;
import ferroworks.mod.armor.Suits;
import ferroworks.mod.net.Packets;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** How armour looks on players, what its equipment shows, and the keys for it. */
final class ArmorClient {
    private ArmorClient() {}

    static final KeyMapping OPEN = key("armor", GLFW.GLFW_KEY_K), DISCHARGE = key("discharge", GLFW.GLFW_KEY_H);
    private static final ResourceLocation HUD = Ferroworks.id("textures/gui/armor_hud.png");

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.ferroworks." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key, "itemGroup.ferroworks");
    }

    static void register(IEventBus bus, IEventBus game) {
        bus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(OPEN);
            e.register(DISCHARGE);
        });
        bus.addListener((RegisterMenuScreensEvent e) -> e.register(Armory.MENU.get(), SuitScreen::new));
        bus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            for (Suit s : Suit.values()) e.registerLayerDefinition(SuitModel.layer(s), () -> Shapes.load(s.id()));
        });
        Map<Suit, SuitModel> models = new EnumMap<>(Suit.class);
        // Again after every reload of the resources.
        bus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (Suit s : Suit.values()) models.put(s, new SuitModel(e.getEntityModels().bakeLayer(SuitModel.layer(s))));
        });
        bus.addListener((RegisterClientExtensionsEvent e) -> Armory.SUITS.forEach((s, item) -> e.registerItem(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.model.Model getGenericArmorModel(LivingEntity by, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                SuitModel m = models.get(s);
                return m == null ? original : m.wear(by, stack, original);
            }
        }, item.get())));
        bus.addListener((RegisterGuiLayersEvent e) -> e.registerAbove(VanillaGuiLayers.HOTBAR, Ferroworks.id("armor"), ArmorClient::hud));

        game.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (OPEN.consumeClick()) if (mc.player != null) PacketDistributor.sendToServer(new Packets.ArmorKey(false));
            while (DISCHARGE.consumeClick()) if (mc.player != null) PacketDistributor.sendToServer(new Packets.ArmorKey(true));
            if (mc.level == null) BEAMS.clear();
            else if (!mc.isPaused()) BEAMS.removeIf(b -> ++b.age >= b.life());
        });
        game.addListener(ArmorClient::view);
        game.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) render(e);
        });
    }

    /** The view gets wider with speed. Steady speed from an exoskeleton would keep it wide for good. */
    private static void view(ComputeFovModifierEvent e) {
        Player p = e.getPlayer();
        AttributeInstance a = p.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeModifier ours = a == null ? null : a.getModifier(Suits.SPEED);
        if (ours == null) return;
        double sum = 1, walk = p.getAbilities().getWalkingSpeed();
        for (AttributeModifier m : a.getModifiers()) if (m.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) sum += m.amount();
        double is = a.getValue(), without = is / sum * (sum - ours.amount());
        if (walk <= 0 || sum <= 0) return;
        float by = (float) ((without / walk + 1) / (is / walk + 1));
        if (Float.isFinite(by) && by > 0) e.setNewFovModifier(Mth.lerp(Minecraft.getInstance().options.fovEffectScale().get().floatValue(), 1, e.getFovModifier() * by));
    }

    // ---- Beside the hotbar ----

    private static void hud(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        ItemStack s = Suits.worn(mc.player);
        Grid grid = SuitItem.grid(s);
        if (grid.pieces().isEmpty()) return;
        Charge c = SuitItem.charge(s);
        boolean left = mc.player.getMainArm() == HumanoidArm.RIGHT;
        // On the side of the slot for the other hand. The ammunition of guns is on the other side.
        int w = 58, x = left ? g.guiWidth() / 2 - 91 - 30 - w : g.guiWidth() / 2 + 91 + 30, y = g.guiHeight() - 21;
        int energy = grid.capacity(), shield = grid.shield();
        if (shield > 0) bar(g, x, y, w, 0, c.shield(), shield, 0xFF1E5A86, 0xFF58C4F6, String.valueOf(Mth.ceil(c.shield() / 10F)));
        if (energy > 0) bar(g, x, y + 10, w, 9, c.energy(), energy, 0xFF8A5A10, 0xFFF6BE3C, c.energy() * 100L / energy + "%");
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int icon, int is, int most, int dark, int light, String text) {
        g.blit(HUD, x, y, icon, 0, 9, 9, 32, 16);
        int from = x + 11, wide = w - 11, full = (int) Math.min(wide - 2, (long) (wide - 2) * is / most);
        g.fill(from, y, from + wide, y + 9, 0xC00D0F11);
        g.fill(from + 1, y + 1, from + wide - 1, y + 8, 0xC0262B30);
        g.fillGradient(from + 1, y + 1, from + 1 + full, y + 8, light, dark);
        Minecraft mc = Minecraft.getInstance();
        g.pose().pushPose();
        g.pose().translate(from + wide / 2F, y + 2.5F, 0);
        g.pose().scale(0.6F, 0.6F, 1);
        g.drawString(mc.font, text, -mc.font.width(text) / 2, 0, 0xFFFFFF, true);
        g.pose().popPose();
    }

    // ---- Beams, sparks and shields ----

    private static final class Beam {
        final int kind;
        final int player;
        final List<Vec3> to;
        final long seed = RandomSource.create().nextLong();
        int age;

        Beam(int kind, int player, List<Vec3> to) {
            this.kind = kind;
            this.player = player;
            this.to = to;
        }

        int life() {
            return kind == Packets.Beams.LASER ? 5 : kind == Packets.Beams.ARC ? 9 : 10;
        }
    }

    private static final List<Beam> BEAMS = new ArrayList<>();

    static void beams(Packets.Beams p) {
        BEAMS.add(new Beam(p.kind(), p.player(), p.to()));
    }

    static void clear() {
        BEAMS.clear();
    }

    private static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (BEAMS.isEmpty() || mc.level == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer to = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        for (Beam b : BEAMS) {
            Entity by = mc.level.getEntity(b.player);
            if (!(by instanceof LivingEntity p)) continue;
            float time = b.age + partial, left = 1 - time / b.life();
            if (left <= 0) continue;
            boolean own = p == mc.getCameraEntity() && mc.options.getCameraType() == CameraType.FIRST_PERSON;
            Vec3 at = p.getPosition(partial);
            float yaw = Mth.lerp(partial, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
            if (b.kind == Packets.Beams.SHIELD) {
                // From inside it would cover the whole view, so there it stays faint.
                bubble(to, m, at.add(0, p.getBbHeight() * 0.52, 0).subtract(eye), p.getBbHeight() * 0.66F, left, own, time);
                continue;
            }
            // Out of the lens on the shoulder, or from beside the view.
            Vec3 from = own ? beside(p, partial) : at.add(-Mth.cos(yaw) * 0.42, p.getBbHeight() * (p.isCrouching() ? 0.72 : 0.86), -Mth.sin(yaw) * 0.42).subtract(eye);
            // So close to the eye even a thin beam would fill the view.
            float near = own ? 0.3F : 1;
            if (b.kind == Packets.Beams.LASER) {
                for (Vec3 v : b.to) {
                    Vec3 end = v.subtract(eye);
                    strip(to, m, from, end, 0.10F, near, 0, 1, 0.12F, 0.06F, 0.32F * left);
                    strip(to, m, from, end, 0.045F, near, 1, 1, 0.3F, 0.2F, 0.7F * left);
                    strip(to, m, from, end, 0.016F, near, 2, 1, 0.92F, 0.88F, left);
                }
            } else {
                RandomSource r = RandomSource.create(b.seed + b.age / 2);
                Vec3 middle = at.add(0, p.getBbHeight() * 0.55, 0).subtract(eye);
                for (Vec3 v : b.to) for (int i = 0; i < 2; i++) arc(to, m, own ? from : middle, v.subtract(eye), r, left);
            }
        }
        buffers.endBatch(RenderType.lightning());
    }

    /** A point low at the side of the view, seen from the eye. */
    private static Vec3 beside(LivingEntity p, float partial) {
        float down = p.getViewXRot(partial), turn = p.getViewYRot(partial);
        return Vec3.directionFromRotation(down, turn).scale(0.7).add(Vec3.directionFromRotation(0, turn + 90).scale(0.42)).add(Vec3.directionFromRotation(down - 90, turn).scale(-0.3));
    }

    /**
     * A flat band that always turns its wide side to the camera, which is at zero.
     *
     * @param near how wide it is at its start, compared to its end
     * @param over bands with a higher number are drawn in front of those with a lower one
     */
    private static void strip(VertexConsumer to, Matrix4f m, Vec3 a, Vec3 b, float wide, float near, int over, float red, float green, float blue, float alpha) {
        Vec3 side = b.subtract(a).cross(a.add(b)).normalize().scale(wide);
        if (side.lengthSqr() < 1E-8) side = new Vec3(wide, 0, 0);
        Vec3 start = side.scale(near);
        double closer = 1 - over * 0.004;
        // The other way round it would face away and not be drawn.
        for (Vec3 v : new Vec3[]{a.subtract(start).scale(closer), b.subtract(side).scale(closer), b.add(side).scale(closer), a.add(start).scale(closer)}) to.addVertex(m, (float) v.x, (float) v.y, (float) v.z).setColor(red, green, blue, alpha);
    }

    private static void arc(VertexConsumer to, Matrix4f m, Vec3 a, Vec3 b, RandomSource r, float left) {
        double far = a.distanceTo(b);
        int n = Math.max(4, (int) (far * 1.6));
        Vec3 last = a;
        for (int i = 1; i <= n; i++) {
            double t = (double) i / n, stray = i == n ? 0 : 0.34 * Math.sin(t * Math.PI) + 0.08;
            Vec3 next = a.lerp(b, t).add((r.nextDouble() - 0.5) * 2 * stray, (r.nextDouble() - 0.5) * 2 * stray, (r.nextDouble() - 0.5) * 2 * stray);
            strip(to, m, last, next, 0.085F, 1, 0, 0.2F, 0.45F, 1, 0.35F * left);
            strip(to, m, last, next, 0.025F, 1, 1, 0.75F, 0.9F, 1, left);
            last = next;
        }
    }

    /** A shell of light around the player, brightest at its edge, with a wave that runs down. */
    private static void bubble(VertexConsumer to, Matrix4f m, Vec3 at, float size, float left, boolean inside, float time) {
        float strong = inside ? 0.18F : 0.75F;
        int rings = 10, parts = 20;
        Vec3 view = at.lengthSqr() < 1E-6 ? new Vec3(0, 0, 1) : at.normalize();
        for (int i = 0; i < rings; i++) for (int j = 0; j < parts; j++) {
            int[][] corners = inside ? new int[][]{{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}} : new int[][]{{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            for (int[] c : corners) {
                double up = Math.PI * c[0] / rings, round = 2 * Math.PI * c[1] / parts;
                Vec3 n = new Vec3(Math.sin(up) * Math.cos(round), Math.cos(up), Math.sin(up) * Math.sin(round));
                double edge = 1 - Math.abs(n.dot(view)), wave = Math.max(0, 1 - Math.abs(c[0] - time * 1.6) / 1.5);
                float alpha = (float) (left * strong * Math.min(1, 0.1 + 0.8 * edge * edge * edge + 0.45 * wave));
                Vec3 v = at.add(n.x * size * 0.72, n.y * size, n.z * size * 0.72);
                to.addVertex(m, (float) v.x, (float) v.y, (float) v.z).setColor(0.25F, 0.65F, 1, alpha);
            }
        }
    }
}
