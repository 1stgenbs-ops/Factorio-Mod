package ferroworks.mod.client;

import ferroworks.mod.worldgen.WildLand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** The fog that lies over the Tar Basin. It thickens slowly on the way in, and one can climb out of it. */
final class TarFog {
    private static final float FAR = 88, NEAR = 6;
    /** It ends this high above the sea. */
    private static final int BOTTOM = 18, TOP = 50;
    private static final float STEP = 0.012F;

    /** From 0 for none to 1, now and one tick ago. */
    private static float now, before;

    private TarFog() {}

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        before = now;
        BlockPos at = mc.gameRenderer.getMainCamera().getBlockPosition();
        float goal = 0;
        if (mc.level.getBiome(at).is(WildLand.TAR_BASIN)) goal = Mth.clamp((float) (mc.level.getSeaLevel() + TOP - at.getY()) / (TOP - BOTTOM), 0, 1);
        now = Mth.approach(now, goal, STEP);
    }

    static void clear() {
        now = before = 0;
    }

    static void render(ViewportEvent.RenderFog e) {
        float f = Mth.lerp((float) e.getPartialTick(), before, now);
        if (f <= 0 || e.getMode() != FogRenderer.FogMode.FOG_TERRAIN || e.getType() != FogType.NONE || e.getFarPlaneDistance() <= FAR) return;
        // Even steps of what one sees, not of the distance, or most of it would come at the very end.
        e.setFarPlaneDistance(1 / Mth.lerp(f, 1 / e.getFarPlaneDistance(), 1 / FAR));
        e.setNearPlaneDistance(Mth.lerp(f, e.getNearPlaneDistance(), NEAR));
        e.setCanceled(true);
    }
}
