package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.swarm.Skitter;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SkitterRenderer extends MobRenderer<Skitter, HierarchicalModel<Skitter>> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Ferroworks.id("skitter"), "main");
    static final ModelLayerLocation SPITTER = new ModelLayerLocation(Ferroworks.id("spitter"), "main");

    private final ResourceLocation texture;
    private final float scale;

    SkitterRenderer(EntityRendererProvider.Context context, Species s) {
        super(context, s.spits() ? new SpitterModel(context.bakeLayer(SPITTER)) : new Model(context.bakeLayer(LAYER)), new float[]{0.35F, 0.5F, 0.65F, 1}[s.size()]);
        texture = Ferroworks.id("textures/entity/" + Content.name(s) + ".png");
        scale = new float[]{0.6F, 0.85F, 1.2F, 1.9F}[s.size()];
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
    protected float getFlipDegrees(Skitter e) {
        return 180;
    }

    /** A low armoured beetle with six legs and two jaws. */
    static final class Model extends HierarchicalModel<Skitter> {
        private final ModelPart root, head, leftJaw, rightJaw;
        private final ModelPart[] legs = new ModelPart[6];

        Model(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
            leftJaw = head.getChild("left_jaw");
            rightJaw = head.getChild("right_jaw");
            for (int i = 0; i < 6; i++) legs[i] = root.getChild("leg" + i);
        }

        static LayerDefinition create() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("body", CubeListBuilder.create()
                    .texOffs(0, 0).addBox(-4.5F, -3, -4, 9, 5, 11)
                    .texOffs(0, 16).addBox(-3.5F, -4.5F, -2, 7, 2, 7), PartPose.offset(0, 19, 0));
            PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                    .texOffs(40, 0).addBox(-3, -2, -4, 6, 4, 4), PartPose.offset(0, 19.5F, -4));
            head.addOrReplaceChild("left_jaw", CubeListBuilder.create().texOffs(40, 8).addBox(-0.5F, -0.5F, -4, 1, 1, 4), PartPose.offset(2, 1, -4));
            head.addOrReplaceChild("right_jaw", CubeListBuilder.create().texOffs(40, 8).addBox(-0.5F, -0.5F, -4, 1, 1, 4), PartPose.offset(-2, 1, -4));
            for (int i = 0; i < 6; i++) {
                boolean left = i % 2 == 0;
                CubeListBuilder leg = CubeListBuilder.create().texOffs(28, 16).mirror(!left).addBox(left ? 0 : -8, -0.5F, -0.5F, 8, 1, 1);
                root.addOrReplaceChild("leg" + i, leg, PartPose.offset(left ? 4 : -4, 20, -2 + i / 2 * 3));
            }
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Skitter e, float walked, float speed, float age, float yaw, float pitch) {
            head.yRot = yaw * Mth.DEG_TO_RAD * 0.6F;
            head.xRot = pitch * Mth.DEG_TO_RAD * 0.5F;
            float jaws = 0.25F + 0.1F * Mth.sin(age * 0.15F) + 0.6F * Mth.sin(attackTime * Mth.PI);
            leftJaw.yRot = jaws;
            rightJaw.yRot = -jaws;
            walk(legs, walked, speed);
        }
    }

    private static void walk(ModelPart[] legs, float walked, float speed) {
        for (int i = 0; i < 6; i++) {
            int side = i % 2 == 0 ? 1 : -1, pair = i / 2;
            // Three legs move together, two on one side and one on the other.
            float phase = walked * 1.6F + ((i + pair) % 2 == 0 ? 0 : Mth.PI);
            legs[i].yRot = side * (-(pair - 1) * 0.5F + Mth.cos(phase) * 0.45F * Math.min(1, speed));
            legs[i].zRot = side * (0.5F - Math.max(0, Mth.sin(phase)) * 0.4F * Math.min(1, speed));
        }
    }

    /** Lighter than a biting one, with a raised neck, a snout and a sac full of acid on its back. */
    static final class SpitterModel extends HierarchicalModel<Skitter> {
        private final ModelPart root, neck, head, snout, sac;
        private final ModelPart[] legs = new ModelPart[6];

        SpitterModel(ModelPart root) {
            this.root = root;
            neck = root.getChild("neck");
            head = neck.getChild("head");
            snout = head.getChild("snout");
            sac = root.getChild("sac");
            for (int i = 0; i < 6; i++) legs[i] = root.getChild("leg" + i);
        }

        static LayerDefinition create() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, -2, -3, 7, 4, 8), PartPose.offset(0, 19, 0));
            root.addOrReplaceChild("sac", CubeListBuilder.create().texOffs(0, 12).addBox(-4, -6, -1, 8, 7, 8), PartPose.offsetAndRotation(0, 17.5F, 3, 0.35F, 0, 0));
            PartDefinition neck = root.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(32, 0).addBox(-1.5F, -7, -1.5F, 3, 8, 3), PartPose.offsetAndRotation(0, 18, -2.5F, 0.4F, 0, 0));
            PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create().texOffs(32, 12).addBox(-2.5F, -3, -4, 5, 3, 6), PartPose.offset(0, -6, 0));
            head.addOrReplaceChild("snout", CubeListBuilder.create().texOffs(44, 0).addBox(-1, -1, -3, 2, 2, 3), PartPose.offset(0, -1, -4));
            for (int i = 0; i < 6; i++) {
                boolean left = i % 2 == 0;
                CubeListBuilder leg = CubeListBuilder.create().texOffs(32, 24).mirror(!left).addBox(left ? 0 : -8, -0.5F, -0.5F, 8, 1, 1);
                root.addOrReplaceChild("leg" + i, leg, PartPose.offset(left ? 3 : -3, 20, -1.5F + i / 2 * 2.5F));
            }
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Skitter e, float walked, float speed, float age, float yaw, float pitch) {
            // The head goes back and snaps forward while it spits.
            float spit = Mth.sin(attackTime * Mth.TWO_PI);
            neck.xRot = 0.4F - spit * 0.5F + Mth.sin(age * 0.08F) * 0.04F;
            neck.yRot = yaw * Mth.DEG_TO_RAD * 0.7F;
            head.xRot = -neck.xRot + pitch * Mth.DEG_TO_RAD * 0.7F;
            snout.zScale = 1 + Math.max(0, -spit) * 0.5F;
            float full = 1 + Mth.sin(age * 0.1F) * 0.03F - Mth.sin(attackTime * Mth.PI) * 0.15F;
            sac.xScale = sac.yScale = full;
            walk(legs, walked, speed);
        }
    }
}
