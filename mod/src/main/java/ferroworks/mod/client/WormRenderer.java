package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ferroworks.core.swarm.Worm;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.swarm.WormMob;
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

    /** It stands in a heap of earth and is bent like an S. */
    static final class Model extends HierarchicalModel<WormMob> {
        private static final int JAWS = 4;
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

        static LayerDefinition create() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("mound", CubeListBuilder.create().texOffs(0, 0).addBox(-7, -2, -7, 14, 2, 14), PartPose.offset(0, 24, 0));
            PartDefinition low = root.addOrReplaceChild("low", CubeListBuilder.create().texOffs(0, 16).addBox(-5, -10, -5, 10, 11, 10), PartPose.offset(0, 24, 0));
            PartDefinition middle = low.addOrReplaceChild("middle", CubeListBuilder.create().texOffs(56, 0).addBox(-4.5F, -9, -4.5F, 9, 10, 9), PartPose.offset(0, -9, 0));
            PartDefinition high = middle.addOrReplaceChild("high", CubeListBuilder.create().texOffs(92, 0).addBox(-4, -8, -4, 8, 9, 8), PartPose.offset(0, -8, 0));
            PartDefinition head = high.addOrReplaceChild("head", CubeListBuilder.create().texOffs(40, 20).addBox(-5, -4, -9, 10, 7, 10), PartPose.offset(0, -8, 0));
            for (int i = 0; i < JAWS; i++) {
                head.addOrReplaceChild("jaw" + i, CubeListBuilder.create().texOffs(80, 20).addBox(-1, -1, -5, 2, 2, 5),
                        PartPose.offset(i % 2 == 0 ? 3.5F : -3.5F, i < 2 ? -2.5F : 1.5F, -8.5F));
            }
            return LayerDefinition.create(mesh, 128, 64);
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(WormMob e, float walked, float speed, float age, float yaw, float pitch) {
            float spit = Mth.sin(attackTime * Mth.TWO_PI), sway = Mth.sin(age * 0.06F + e.getId());
            low.xRot = -0.25F + sway * 0.04F - spit * 0.1F;
            low.zRot = Mth.cos(age * 0.045F + e.getId()) * 0.06F;
            middle.xRot = 0.1F + sway * 0.05F - spit * 0.15F;
            middle.zRot = -low.zRot * 0.5F;
            high.xRot = 0.45F - spit * 0.25F;
            high.yRot = yaw * Mth.DEG_TO_RAD * 0.4F;
            head.yRot = yaw * Mth.DEG_TO_RAD * 0.5F;
            // The bends of the body are taken back, so that the head looks where it spits.
            head.xRot = -(low.xRot + middle.xRot + high.xRot) + pitch * Mth.DEG_TO_RAD * 0.8F;
            float open = 0.3F + sway * 0.08F + Mth.sin(attackTime * Mth.PI) * 0.6F;
            for (int i = 0; i < JAWS; i++) {
                jaws[i].yRot = (i % 2 == 0 ? -1 : 1) * open;
                jaws[i].xRot = (i < 2 ? -1 : 1) * open;
            }
        }
    }
}
