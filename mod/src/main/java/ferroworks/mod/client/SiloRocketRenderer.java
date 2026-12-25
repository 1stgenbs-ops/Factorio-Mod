package ferroworks.mod.client;

import ferroworks.core.Pos;
import ferroworks.mod.net.Packets;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draws the rocket in the open launch bay of a finished rocket silo, and the rocket rising into the sky while it launches. */
final class SiloRocketRenderer {
    private SiloRocketRenderer() {}

    /** How high the rocket climbs during the launch, in blocks. */
    private static final float CLIMB = 90;

    static void render(FactoryRenderer r, Frustum view) {
        Packets.Rockets rockets = ClientFactory.INSTANCE.rockets;
        if (rockets.silos().isEmpty()) return;
        TextureAtlasSprite white = FactoryRenderer.atlas("block/rocket_hull"), red = FactoryRenderer.atlas("block/rocket_red"),
                dark = FactoryRenderer.atlas("block/rocket_dark"), flame = FactoryRenderer.atlas("block/rocket_flame");
        for (Packets.Rockets.Info s : rockets.silos()) {
            double wx = Pos.x(s.middle()) + 0.5, wy = Pos.y(s.middle()), wz = Pos.z(s.middle()) + 0.5;
            float up = 0;
            if (s.ticks() >= 0) {
                float t = Math.min(1, (s.ticks() + r.rest) / ferroworks.core.node.RocketSilo.LAUNCH_TICKS);
                up = CLIMB * t * t;
            }
            if (!view.isVisible(new AABB(wx - 2, wy, wz - 2, wx + 2, wy + up + 4, wz + 2))) continue;
            float rx = s.rx(), rz = s.rz(), fx = rz, fz = -rx;
            float x = (float) (wx - r.cx), y = (float) (wy - r.cy) + up, z = (float) (wz - r.cz);
            int light = LevelRenderer.getLightColor(r.level, BlockPos.containing(wx, wy + up + 1, wz));
            // Engine, body, and the red nose.
            box(r, x, y, z, rx, rz, fx, fz, 0.42F, 0.0F, 0.3F, dark, light);
            box(r, x, y, z, rx, rz, fx, fz, 0.5F, 0.3F, 2.3F, white, light);
            box(r, x, y, z, rx, rz, fx, fz, 0.51F, 1.2F, 1.4F, red, light);
            nose(r, x, y + 2.3F, z, rx, rz, fx, fz, red, light);
            // Four fins.
            for (int i = 0; i < 4; i++) {
                float ax = i == 0 ? rx : i == 1 ? -rx : i == 2 ? fx : -fx, az = i == 0 ? rz : i == 1 ? -rz : i == 2 ? fz : -fz;
                fin(r, x, y, z, ax, az, white, light);
            }
            if (s.ticks() >= 0) {
                float flicker = 0.8F + 0.3F * (float) Math.sin((s.ticks() + r.rest) * 1.7);
                box(r, x, y, z, rx, rz, fx, fz, 0.3F, -1.2F * flicker, 0.0F, flame, LightTexture.FULL_BRIGHT);
            }
        }
    }

    private static void v(FactoryRenderer r, float x, float y, float z, float u, float vv, int light, float shade) {
        r.vertex(x, y, z, u, vv, light, shade);
    }

    /** An upright box around (x, y, z), from y0 to y1, half a wide. */
    private static void box(FactoryRenderer r, float x, float y, float z, float rx, float rz, float fx, float fz, float half, float y0, float y1,
                            TextureAtlasSprite t, int light) {
        float a = t.getU0(), b = t.getU1(), c = t.getV0(), d = t.getV1();
        float[][] corners = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
        float[] px = new float[4], pz = new float[4];
        for (int i = 0; i < 4; i++) {
            px[i] = x + (rx * corners[i][0] + fx * corners[i][1]) * half;
            pz[i] = z + (rz * corners[i][0] + fz * corners[i][1]) * half;
        }
        // Top and bottom.
        for (int i = 0; i < 4; i++) v(r, px[i], y + y1, pz[i], i < 2 ? a : b, i % 3 == 0 ? c : d, light, 1);
        for (int i = 3; i >= 0; i--) v(r, px[i], y + y0, pz[i], i < 2 ? a : b, i % 3 == 0 ? c : d, light, 0.5F);
        float[] shade = {0.85F, 0.65F, 0.75F, 0.95F};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            v(r, px[i], y + y0, pz[i], a, d, light, shade[i]);
            v(r, px[i], y + y1, pz[i], a, c, light, shade[i]);
            v(r, px[j], y + y1, pz[j], b, c, light, shade[i]);
            v(r, px[j], y + y0, pz[j], b, d, light, shade[i]);
        }
    }

    /** A pyramid on top of the body. */
    private static void nose(FactoryRenderer r, float x, float y, float z, float rx, float rz, float fx, float fz, TextureAtlasSprite t, int light) {
        float a = t.getU0(), b = t.getU1(), c = t.getV0(), d = t.getV1(), half = 0.5F, h = 0.9F;
        float[][] corners = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float x0 = x + (rx * corners[i][0] + fx * corners[i][1]) * half, z0 = z + (rz * corners[i][0] + fz * corners[i][1]) * half;
            float x1 = x + (rx * corners[j][0] + fx * corners[j][1]) * half, z1 = z + (rz * corners[j][0] + fz * corners[j][1]) * half;
            v(r, x0, y, z0, a, d, light, 0.85F);
            v(r, x, y + h, z, a, c, light, 1);
            v(r, x, y + h, z, b, c, light, 1);
            v(r, x1, y, z1, b, d, light, 0.85F);
        }
    }

    /** A fin that sticks out to one side at the bottom. */
    private static void fin(FactoryRenderer r, float x, float y, float z, float ax, float az, TextureAtlasSprite t, int light) {
        float a = t.getU0(), b = t.getU1(), c = t.getV0(), d = t.getV1();
        float sx = -az, sz = ax, w = 0.04F;
        for (int side = -1; side <= 1; side += 2) {
            float ox = sx * w * side, oz = sz * w * side;
            v(r, x + ax * 0.45F + ox, y, z + az * 0.45F + oz, a, d, light, 0.8F);
            v(r, x + ax * 0.45F + ox, y + 0.9F, z + az * 0.45F + oz, a, c, light, 0.8F);
            v(r, x + ax * 0.95F + ox, y, z + az * 0.95F + oz, b, c, light, 0.8F);
            v(r, x + ax * 0.95F + ox, y, z + az * 0.95F + oz, b, d, light, 0.8F);
        }
    }
}
