package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ferroworks.core.swarm.Worm;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.swarm.WormMob;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Locale;

final class WormRenderer extends MobRenderer<WormMob, WormRenderer.Model> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Ferroworks.id("worm"), "main");

    private final ResourceLocation texture;
    private final float scale;

    WormRenderer(EntityRendererProvider.Context context, Worm w) {
        super(context, new Model(context.bakeLayer(LAYER)), new float[]{0.6F, 0.8F, 1, 1.3F}[w.ordinal()]);
        texture = Ferroworks.id("textures/entity/" + w.name().toLowerCase(Locale.ROOT) + "_worm.png");
        scale = new float[]{0.85F, 1.1F, 1.45F, 1.9F}[w.ordinal()];
    }

    @Override
    protected void scale(WormMob e, PoseStack pose, float partial) {
        pose.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(WormMob e) {
        return texture;
    }

    @Override
    protected float getAttackAnim(WormMob e, float partial) {
        return e.strike(partial);
    }

    /** As with the ones that walk: it dies in its own colours. */
    @Override
    public void render(WormMob e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        int death = e.deathTime, hurt = e.hurtTime;
        model.dead = death == 0 ? 0 : death + partial;
        e.deathTime = 0;
        if (death > 0) e.hurtTime = 0;
        super.render(e, yaw, partial, pose, buffers, light);
        e.deathTime = death;
        e.hurtTime = hurt;
    }

    /** It stands in a heap of earth and is bent like an S. */
    static final class Model extends HierarchicalModel<WormMob> {
        private static final int JAWS = 4;
        private float dead;
        private final ModelPart root, low, middle, high, head;
        private final ModelPart[] jaws = new ModelPart[JAWS];

        Model(ModelPart root) {
            this.root = root;
            low = root.getChild("low");
            middle = low.getChild("middle");
            high = middle.getChild("high");
            head = high.getChild("head");
            for (int i = 0; i < JAWS; i++) jaws[i] = head.getChild("jaw" + i);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(WormMob e, float walked, float speed, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            float own = e.getId() * 1.7F, open;
            // A slow wave runs up the body.
            float wave = age * 0.055F + own;
            low.zRot += 0.07F * Mth.sin(wave);
            middle.zRot += 0.1F * Mth.sin(wave - 1);
            high.zRot += 0.1F * Mth.sin(wave - 2);
            low.xRot += 0.04F * Mth.cos(wave * 0.8F);
            middle.xRot += 0.06F * Mth.cos(wave * 0.8F - 1);
            high.xRot += 0.06F * Mth.cos(wave * 0.8F - 2);
            float breath = 1 + 0.02F * Mth.sin(age * 0.1F + own);
            middle.xScale = middle.zScale = breath;
            if (dead > 0) {
                // It goes limp, falls to the front and sinks back into its hole.
                float fall = Math.min(1, dead / 14), sink = Mth.clamp((dead - 16) / 34, 0, 1);
                fall *= fall;
                low.xRot += fall * 0.75F;
                middle.xRot += fall * 0.55F;
                high.xRot += fall * 0.35F;
                middle.zRot += fall * 0.25F * (e.getId() % 2 == 0 ? 1 : -1);
                low.y += sink * sink * 34;
                open = fall * 0.4F + (dead < 30 ? 0.12F * Mth.sin(dead * 1.9F) * (1 - dead / 30) : 0);
            } else {
                // It comes out of the ground.
                float below = Math.max(0, 1 - age / 25);
                low.y += below * below * 34;
                low.yRot += below * 1.5F;
                float aim = Mth.clamp(yaw, -70, 70) * Mth.DEG_TO_RAD;
                low.yRot += aim * 0.15F;
                high.yRot += aim * 0.35F;
                head.yRot += aim * 0.45F;
                // The jaws open and close like a fist, not all at once.
                open = 0.08F * Mth.sin(age * 0.08F + own) + 0.1F * Math.max(0, Mth.sin(age * 0.031F + own));
                if (attackTime > 0) {
                    float back = attackTime < 0.4F ? Mth.sin(attackTime / 0.4F * Mth.HALF_PI) : Math.max(0, 1 - (attackTime - 0.4F) / 0.15F);
                    float thrust = attackTime < 0.4F ? 0 : Mth.sin((attackTime - 0.4F) / 0.6F * Mth.PI);
                    low.xRot -= back * 0.12F - thrust * 0.1F;
                    middle.xRot -= back * 0.25F - thrust * 0.2F;
                    high.xRot -= back * 0.25F - thrust * 0.25F;
                    open += thrust * 0.6F - back * 0.2F;
                }
                if (e.hurtTime > 0) {
                    float flinch = (float) e.hurtTime / Math.max(1, e.hurtDuration);
                    high.xRot -= flinch * 0.2F;
                    head.zRot += flinch * 0.25F * (e.getId() % 2 == 0 ? 1 : -1);
                }
                // The head looks where it spits, however the body is bent.
                head.xRot = -(low.xRot + middle.xRot + high.xRot) + pitch * Mth.DEG_TO_RAD * 0.8F;
            }
            for (int i = 0; i < JAWS; i++) {
                float each = open + 0.04F * Mth.sin(age * 0.19F + own + i * 1.9F);
                jaws[i].xRot += (i < 2 ? 1 : -1) * each;
                jaws[i].yRot -= (i % 2 == 0 ? 1 : -1) * each;
            }
        }
    }
}
