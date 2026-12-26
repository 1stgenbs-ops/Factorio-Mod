package ferroworks.mod.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import ferroworks.mod.ManualScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

/** Draws a {@link ManualScene} of real blocks inside a rectangle of a screen, turned by yaw and pitch. */
public final class ManualSceneRenderer {
    private ManualSceneRenderer() {}

    /**
     * @param x, y, w, h the viewport in the screen's (already scaled) coordinates
     * @param guiScale   the extra scale the screen applies, to put the scissor in GUI coordinates
     * @param layer      the highest layer to draw, counted from 0, or -1 for all layers
     * @param zoom       player zoom, 1 = fit
     */
    public static void draw(GuiGraphics g, ManualScene scene, float x, float y, float w, float h, float guiScale,
                            float yaw, float pitch, float zoom, int layer) {
        if (scene.isEmpty()) return;
        g.flush();
        g.enableScissor(Math.round(x * guiScale), Math.round(y * guiScale), Math.round((x + w) * guiScale), Math.round((y + h) * guiScale));
        RenderSystem.depthMask(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();

        // Fit the whole scene, whatever way it is turned: use the sphere around it.
        double sx = scene.sizeX(), sy = scene.sizeY(), sz = scene.sizeZ();
        double radius = Math.sqrt(sx * sx + sy * sy + sz * sz) / 2.0;
        float k = (float) (Math.min(w, h) * 0.46 / radius) * zoom;

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x + w / 2f, y + h / 2f, 300f);
        // Turn the view upside down instead of mirroring it, so block faces keep their winding and are not culled.
        pose.scale(k, k, k);
        pose.mulPose(Axis.ZP.rotationDegrees(180F));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(-scene.centerX(), -scene.centerY(), -scene.centerZ());

        Lighting.setupFor3DItems();
        var buffers = g.bufferSource();
        var renderer = Minecraft.getInstance().getBlockRenderer();
        for (ManualScene.Cell c : scene.cells()) {
            int l = scene.layer(c);
            if (layer >= 0 && l > layer) continue;
            pose.pushPose();
            pose.translate(c.x(), c.y(), c.z());
            BlockState state = c.state();
            renderer.renderSingleBlock(state, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch();
        pose.popPose();
        Lighting.setupForFlatItems();
        RenderSystem.depthMask(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        g.disableScissor();
    }
}
