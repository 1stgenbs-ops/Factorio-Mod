package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ferroworks.core.swarm.Species;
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

import java.util.Locale;

final class SkitterRenderer extends MobRenderer<Skitter, SkitterRenderer.Model> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Ferroworks.id("skitter"), "main");

    private final ResourceLocation texture;
    private final float scale;

    SkitterRenderer(EntityRendererProvider.Context context, Species s) {
        super(context, new Model(context.bakeLayer(LAYER)), new float[]{0.35F, 0.5F, 0.65F, 1}[s.ordinal()]);
        texture = Ferroworks.id("textures/entity/" + s.name().toLowerCase(Locale.ROOT) + "_skitter.png");
        scale = new float[]{0.6F, 0.85F, 1.2F, 1.9F}[s.ordinal()];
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
            for (int i = 0; i < 6; i++) {
                int side = i % 2 == 0 ? 1 : -1, pair = i / 2;
                // Three legs move together, two on one side and one on the other.
                float phase = walked * 1.6F + ((i + pair) % 2 == 0 ? 0 : Mth.PI);
                legs[i].yRot = side * (-(pair - 1) * 0.5F + Mth.cos(phase) * 0.45F * Math.min(1, speed));
                legs[i].zRot = side * (0.5F - Math.max(0, Mth.sin(phase)) * 0.4F * Math.min(1, speed));
            }
        }
    }
}
