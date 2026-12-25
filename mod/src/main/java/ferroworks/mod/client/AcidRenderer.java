package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.swarm.Acid;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** A tumbling green blob that glows. */
final class AcidRenderer extends EntityRenderer<Acid> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Ferroworks.id("acid"), "main");
    private static final ResourceLocation TEXTURE = Ferroworks.id("textures/entity/acid.png");

    private final ModelPart blob;

    AcidRenderer(EntityRendererProvider.Context context) {
        super(context);
        blob = context.bakeLayer(LAYER);
    }

    static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("blob", CubeListBuilder.create().texOffs(0, 0).addBox(-2, -2, -2, 4, 4, 4)
                .texOffs(0, 8).addBox(-3, -1, -1, 6, 2, 2).texOffs(0, 8).addBox(-1, -1, -3, 2, 2, 2), PartPose.ZERO);
        return LayerDefinition.create(mesh, 16, 16);
    }

    @Override
    public void render(Acid e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, 0.15, 0);
        float t = e.tickCount + partial;
        pose.mulPose(Axis.YP.rotationDegrees(t * 23));
        pose.mulPose(Axis.XP.rotationDegrees(t * 31));
        blob.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Acid e) {
        return TEXTURE;
    }
}
