package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ferroworks.mod.combat.Rocket;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;

/** The model of the item, whose tip points north, turned to where the rocket flies. */
final class RocketRenderer extends EntityRenderer<Rocket> {
    private final ItemRenderer items;

    RocketRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override
    public void render(Rocket e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, 0.15, 0);
        var v = e.getDeltaMovement();
        pose.mulPose(Axis.YP.rotation((float) Mth.atan2(-v.x, -v.z)));
        pose.mulPose(Axis.XP.rotation((float) Mth.atan2(v.y, v.horizontalDistance())));
        items.renderStatic(e.getItem(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, e.level(), e.getId());
        pose.popPose();
        super.render(e, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Rocket e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
