package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.swarm.Skitter;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** An enemy with six legs. The biting and the spitting ones walk and die alike. */
final class SkitterRenderer extends MobRenderer<Skitter, SkitterRenderer.Model> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Ferroworks.id("skitter"), "main");
    static final ModelLayerLocation SPITTER = new ModelLayerLocation(Ferroworks.id("spitter"), "main");

    private final ResourceLocation texture;
    private final float scale;

    SkitterRenderer(EntityRendererProvider.Context context, Species s) {
        this(context, s, new float[]{0.6F, 0.85F, 1.2F, 1.9F}[s.size()]);
    }

    private SkitterRenderer(EntityRendererProvider.Context context, Species s, float scale) {
        super(context, s.spits() ? new Spitting(context.bakeLayer(SPITTER), scale) : new Biting(context.bakeLayer(LAYER), scale), new float[]{0.35F, 0.5F, 0.65F, 1}[s.size()]);
        texture = Ferroworks.id("textures/entity/" + Content.name(s) + ".png");
        this.scale = scale;
        RenderType eyes = RenderType.eyes(Ferroworks.id("textures/entity/" + (s.spits() ? "spitter" : "skitter") + "_eyes.png"));
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return eyes;
            }

            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, Skitter e, float walked, float speed, float partial, float age, float yaw, float pitch) {
                if (model.dead == 0) super.render(pose, buffers, light, e, walked, speed, partial, age, yaw, pitch);
            }
        });
    }

    @Override
    protected void scale(Skitter e, PoseStack pose, float partial) {
        pose.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(Skitter e) {
        return texture;
    }

    @Override
    protected float getAttackAnim(Skitter e, float partial) {
        return e.strike(partial);
    }

    /** The game paints whatever is dying red and lays it on its side. This one lies where it fell, in its own colours. */
    @Override
    public void render(Skitter e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        int death = e.deathTime, hurt = e.hurtTime;
        model.dead = death == 0 ? 0 : death + partial;
        e.deathTime = 0;
        if (death > 0) e.hurtTime = 0;
        super.render(e, yaw, partial, pose, buffers, light);
        e.deathTime = death;
        e.hurtTime = hurt;
    }

    abstract static class Model extends HierarchicalModel<Skitter> {
        /** Ticks since it died. */
        float dead;
        /** Steps for each unit of the way that the game counts. Large ones take longer steps. */
        private final float pace;
        final ModelPart root, body, shield, neck, head, tail, end;
        private final ModelPart[] legs = new ModelPart[6], shins = new ModelPart[6];

        Model(ModelPart root, float scale) {
            this.root = root;
            pace = 0.36F / scale;
            body = root.getChild("body");
            shield = body.getChild("shield");
            neck = body.getChild("neck");
            head = neck.getChild("head");
            tail = body.getChild("tail");
            end = tail.getChild("end");
            for (int i = 0; i < 6; i++) {
                legs[i] = body.getChild("leg" + i);
                shins[i] = legs[i].getChild("shin" + i);
            }
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public final void setupAnim(Skitter e, float walked, float speed, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            // No two of them move at the same moment.
            float own = e.getId() * 1.7F, step = walked * pace + own, go = Math.min(1, speed * 3);
            if (dead > 0) {
                die(own);
                return;
            }
            float turn = Mth.TWO_PI * step;
            // Each half of a step one set of three legs carries it. It dips while they change and leans to the side that carries.
            body.y += go * 0.5F * Mth.cos(2 * turn) + (1 - go) * 0.25F * Mth.sin(age * 0.09F + own);
            body.zRot += go * 0.05F * Mth.sin(turn);
            body.yRot += go * 0.06F * Mth.cos(turn);
            body.xRot += go * 0.03F * Mth.sin(2 * turn);
            // The hind part follows later, as if it was heavy.
            tail.yRot -= go * 0.12F * Mth.cos(turn - 0.9F);
            end.yRot -= go * 0.16F * Mth.cos(turn - 1.6F);
            tail.xRot += (1 - go) * 0.035F * Mth.sin(age * 0.09F + own - 0.8F);
            neck.yRot += Mth.clamp(yaw, -50, 50) * Mth.DEG_TO_RAD * 0.45F - go * 0.05F * Mth.cos(turn);
            head.yRot += Mth.clamp(yaw, -50, 50) * Mth.DEG_TO_RAD * 0.4F;
            head.xRot += Mth.clamp(pitch, -35, 35) * Mth.DEG_TO_RAD * 0.7F;
            if (e.hurtTime > 0) {
                float flinch = (float) e.hurtTime / Math.max(1, e.hurtDuration);
                body.xRot -= flinch * 0.12F;
                body.y += flinch * 1.5F;
                head.xRot += flinch * 0.35F;
                head.zRot += flinch * (e.getId() % 2 == 0 ? 0.3F : -0.3F);
            }
            for (int i = 0; i < 6; i++) leg(i, step, go, age, own);
            act(e, age, own, go);
        }

        /** Three legs stand and push while the other three swing forward: two on one side and one on the other. */
        private void leg(int i, float step, float go, float age, float own) {
            int side = i % 2 == 0 ? 1 : -1, pair = i / 2;
            float at = Mth.frac(step + ((i + pair) % 2 == 0 ? 0 : 0.5F) + pair * 0.04F), reach, lift = 0;
            if (at < 0.6F) {
                reach = 1 - 2 * at / 0.6F;
            } else {
                float swing = (at - 0.6F) / 0.4F;
                reach = -Mth.cos(swing * Mth.PI);
                lift = Mth.sin(swing * Mth.PI);
            }
            legs[i].yRot += side * go * reach * 0.36F;
            legs[i].zRot -= side * go * lift * 0.42F;
            shins[i].zRot -= side * go * (lift * 0.35F - 0.1F * Math.abs(reach));
            // Standing still, it taps with a front leg now and then.
            float tap = pair == 0 ? Math.max(0, Mth.sin(age * 0.021F + own + i * 2) - 0.93F) * 14 * (1 - go) : 0;
            if (tap > 0) legs[i].zRot -= side * tap * 0.35F * Math.max(0, Mth.sin(age * 0.9F));
        }

        /** The legs give way, it drops, twitches and the legs draw together. */
        private void die(float own) {
            float fall = Math.min(1, dead / 7), curl = Mth.clamp((dead - 6) / 22, 0, 1);
            fall *= fall;
            curl = curl * curl * (3 - 2 * curl);
            float twitch = dead < 34 ? Mth.sin(dead * 2.3F) * (1 - dead / 34) * 0.12F : 0;
            int side = Mth.sin(own) > 0 ? 1 : -1;
            body.y += fall * drop();
            body.zRot += side * fall * 0.3F + twitch * 0.3F;
            body.xRot += fall * 0.08F;
            neck.xRot += fall * 0.25F;
            head.zRot += side * fall * 0.35F;
            tail.xRot -= fall * 0.12F;
            for (int i = 0; i < 6; i++) {
                int s = i % 2 == 0 ? 1 : -1;
                float own2 = 1 + 0.25F * Mth.sin(own + i * 2.6F), slack = fall * (1 - curl);
                legs[i].zRot -= s * (fall * 0.3F + curl * 0.45F * own2 + twitch * own2);
                shins[i].zRot += s * (-slack * 0.1F + fall * 0.25F + curl * 0.95F * own2 + twitch);
                legs[i].yRot += s * curl * (1 - i / 2) * -0.35F;
            }
            slump(fall, twitch);
        }

        /** What the mouth does. */
        abstract void act(Skitter e, float age, float own, float go);

        abstract void slump(float fall, float twitch);

        /** How far the body is above the ground. */
        abstract float drop();
    }

    private static final class Biting extends Model {
        private final ModelPart leftJaw, rightJaw, leftHook, rightHook;

        Biting(ModelPart root, float scale) {
            super(root, scale);
            leftJaw = head.getChild("left_jaw");
            rightJaw = head.getChild("right_jaw");
            leftHook = leftJaw.getChild("left_hook");
            rightHook = rightJaw.getChild("right_hook");
        }

        private void open(float left, float right) {
            leftJaw.yRot -= left;
            rightJaw.yRot += right;
            leftHook.yRot -= left * 0.5F;
            rightHook.yRot += right * 0.5F;
        }

        @Override
        void act(Skitter e, float age, float own, float go) {
            // The jaws grind, each on its own, and sometimes one of them jerks.
            float jerk = Math.max(0, Mth.sin(age * 0.037F + own) - 0.9F) * 6 * Mth.sin(age * 1.4F);
            float wide = go * 0.12F, snap = 0;
            if (attackTime > 0) {
                // It rears up with open jaws, throws itself forward and they close.
                float up = attackTime < 0.45F ? Mth.sin(attackTime / 0.45F * Mth.HALF_PI) : Math.max(0, 1 - (attackTime - 0.45F) / 0.15F);
                float hit = attackTime < 0.45F ? 0 : Mth.sin((attackTime - 0.45F) / 0.55F * Mth.PI);
                body.xRot -= up * 0.3F - hit * 0.03F;
                body.z += up * 1.5F - hit * 5;
                body.y -= up * 1.2F;
                neck.xRot -= up * 0.35F - hit * 0.08F;
                snap = up * 0.75F - hit * 0.35F;
            }
            open(0.05F * Mth.sin(age * 0.11F + own) + jerk * 0.14F + wide + snap, 0.05F * Mth.sin(age * 0.13F + own * 2) + wide + snap);
        }

        @Override
        void slump(float fall, float twitch) {
            open(fall * 0.45F + twitch, fall * 0.3F - twitch);
        }

        @Override
        float drop() {
            return 4.6F;
        }
    }

    private static final class Spitting extends Model {
        private final ModelPart snout;
        private final ModelPart[] lips = new ModelPart[4];

        Spitting(ModelPart root, float scale) {
            super(root, scale);
            snout = head.getChild("snout");
            for (int i = 0; i < 4; i++) lips[i] = snout.getChild("lip" + i);
        }

        private void open(float by) {
            for (int i = 0; i < 4; i++) {
                lips[i].xRot += (i < 2 ? 1 : -1) * by;
                lips[i].yRot -= (i % 2 == 0 ? 1 : -1) * by;
            }
        }

        @Override
        void act(Skitter e, float age, float own, float go) {
            float swell = Mth.sin(age * 0.09F + own) * 0.025F, wide = 0.03F * Mth.sin(age * 0.17F + own);
            if (attackTime > 0) {
                // The sac is squeezed, the head goes up and the snout opens.
                float press = Mth.sin(Mth.sqrt(attackTime) * Mth.PI);
                swell -= press * 0.16F;
                wide += press * 0.55F;
                body.xRot -= press * 0.16F;
                neck.xRot -= press * 0.6F;
                head.xRot += press * 0.3F;
                snout.z -= press * 0.8F;
            }
            tail.xScale = tail.yScale = 1 + swell;
            open(wide);
        }

        @Override
        void slump(float fall, float twitch) {
            // The sac has run empty.
            tail.xRot -= fall * 0.4F;
            tail.yScale = 1 - fall * 0.3F;
            tail.xScale = 1 + fall * 0.1F;
            open(fall * 0.25F + twitch);
        }

        @Override
        float drop() {
            return 6;
        }
    }
}
