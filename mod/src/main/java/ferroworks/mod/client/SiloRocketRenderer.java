package ferroworks.mod.client;

import ferroworks.core.Pos;
import ferroworks.mod.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.AABB;

/**
 * Draws the launch bay of a formed rocket silo and the rocket in it. The rocket rises out of the bay as it is built, from
 * tucked down at 0 parts to standing tall on the pad at 100, and then climbs into the sky while it launches.
 */
final class SiloRocketRenderer {
    private SiloRocketRenderer() {}

    /** How high the rocket climbs during the launch, in blocks. */
    private static final float CLIMB = 90;
    /** How far down the unfinished rocket sits in the bay, in blocks. */
    private static final float TUCKED = 2.6F;
    /** Where the four gantries stand, from the middle of the bay, along both axes. */
    private static final float GANTRY = 1.32F;

    static void render(FactoryRenderer r, Frustum view) {
        Packets.Rockets rockets = ClientFactory.INSTANCE.rockets;
        if (rockets.silos().isEmpty()) return;
        TextureAtlasSprite hull = FactoryRenderer.atlas("block/rocket_hull"), red = FactoryRenderer.atlas("block/rocket_red"),
                dark = FactoryRenderer.atlas("block/rocket_dark"), flame = FactoryRenderer.atlas("block/rocket_flame"),
                stripe = FactoryRenderer.atlas("block/rocket_stripe"), core = FactoryRenderer.atlas("block/rocket_core"),
                pad = FactoryRenderer.atlas("block/silo_pad"), gantry = FactoryRenderer.atlas("block/silo_gantry"),
                beacon = FactoryRenderer.atlas("block/silo_beacon");
        for (Packets.Rockets.Info s : rockets.silos()) {
            double wx = Pos.x(s.middle()) + 0.5, wy = Pos.y(s.middle()), wz = Pos.z(s.middle()) + 0.5;
            float time = ClientFactory.INSTANCE.ticks + r.rest;
            float up = 0, built = Math.min(1, s.progress() / 1000F);
            boolean launching = s.ticks() >= 0;
            if (launching) {
                float t = Math.min(1, (s.ticks() + r.rest) / ferroworks.core.node.RocketSilo.LAUNCH_TICKS);
                up = CLIMB * t * t;
                built = 1;
            }
            if (!view.isVisible(new AABB(wx - 2.5, wy - 3, wz - 2.5, wx + 2.5, wy + up + 5, wz + 2.5))) continue;
            float rx = s.rx(), rz = s.rz(), fx = rz, fz = -rx;
            float x = (float) (wx - r.cx), y = (float) (wy - r.cy), z = (float) (wz - r.cz);
            int light = LevelRenderer.getLightColor(r.level, BlockPos.containing(wx, wy + 2, wz));
            bay(r, x, y, z, rx, rz, fx, fz, pad, gantry, beacon, light, time, built, launching);
            float sink = -TUCKED * (1 - built);
            rocket(r, x, y + up + sink, z, rx, rz, fx, fz, hull, red, dark, stripe, beacon, light, built);
            if (launching) {
                float flicker = 0.8F + 0.25F * (float) Math.sin(time * 1.7) + 0.1F * (float) Math.sin(time * 4.3);
                float base = y + up + sink;
                // Outer jet, middle flame and white-hot core.
                prism(r, x, base, z, rx, rz, fx, fz, 0.46F, 0.46F, -1.9F * flicker, 0.0F, flame, LightTexture.FULL_BRIGHT);
                prism(r, x, base, z, rx, rz, fx, fz, 0.32F, 0.32F, -2.6F * flicker, 0.0F, stripe, LightTexture.FULL_BRIGHT);
                prism(r, x, base, z, rx, rz, fx, fz, 0.17F, 0.17F, -3.2F * flicker, 0.0F, core, LightTexture.FULL_BRIGHT);
                smoke(wx, wy, wz, time);
            }
        }
    }

    /** Client particles of the exhaust, billowing out of the launch bay. */
    private static void smoke(double wx, double wy, double wz, float time) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || ((int) time) == lastSmoke) return;
        lastSmoke = (int) time;
        var random = level.random;
        for (int i = 0; i < 3; i++) {
            double dx = (random.nextDouble() - 0.5) * 2.2, dz = (random.nextDouble() - 0.5) * 2.2;
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, wx + dx, wy + 0.2, wz + dz, dx * 0.08, 0.08 + random.nextDouble() * 0.06, dz * 0.08);
            level.addParticle(i == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, wx + dx * 0.4, wy + 0.3, wz + dz * 0.4, dx * 0.05, 0.15, dz * 0.05);
        }
    }

    private static int lastSmoke = -1;

    /** The blast pad, the rim of the bay and four gantries with warning beacons. */
    private static void bay(FactoryRenderer r, float x, float y, float z, float rx, float rz, float fx, float fz, TextureAtlasSprite pad,
                            TextureAtlasSprite gantry, TextureAtlasSprite beacon, int light, float time, float built, boolean launching) {
        // Blast pad and a recessed rim around it.
        prism(r, x, y, z, rx, rz, fx, fz, 1.45F, 1.45F, 0.0F, 0.06F, pad, light);
        for (int i = 0; i < 4; i++) {
            float ax = i == 0 ? rx : i == 1 ? -rx : i == 2 ? fx : -fx, az = i == 0 ? rz : i == 1 ? -rz : i == 2 ? fz : -fz;
            prism(r, x + ax * 1.42F, y, z + az * 1.42F, rx, rz, fx, fz, i < 2 ? 0.06F : 1.48F, i < 2 ? 1.48F : 0.06F, 0.0F, 0.12F, gantry, light);
        }
        boolean blink = ((int) (time / (launching ? 4 : 10))) % 2 == 0;
        for (int cx = -1; cx <= 1; cx += 2) for (int cz = -1; cz <= 1; cz += 2) {
            float gx = x + (rx * cx + fx * cz) * GANTRY, gz = z + (rz * cx + fz * cz) * GANTRY;
            // Rail with cross braces.
            prism(r, gx, y, gz, rx, rz, fx, fz, 0.07F, 0.07F, 0.0F, 3.25F, gantry, light);
            for (float h = 0.6F; h < 3.0F; h += 0.8F) prism(r, gx, y, gz, rx, rz, fx, fz, 0.11F, 0.11F, h, h + 0.08F, pad, light);
            // Warning beacon, blinking faster during a launch, green once the rocket is ready.
            boolean ready = built >= 1 && !launching;
            prism(r, gx, y, gz, rx, rz, fx, fz, 0.1F, 0.1F, 3.25F, 3.45F, beacon, blink || ready ? LightTexture.FULL_BRIGHT : light);
        }
    }

    /** The rocket, built from the bottom up: the more of it is built, the more of its stages are there. */
    private static void rocket(FactoryRenderer r, float x, float y, float z, float rx, float rz, float fx, float fz, TextureAtlasSprite hull,
                               TextureAtlasSprite red, TextureAtlasSprite dark, TextureAtlasSprite stripe, TextureAtlasSprite beacon, int light, float built) {
        // Four thruster nozzles.
        for (int i = 0; i < 4; i++) {
            float ax = i == 0 ? rx : i == 1 ? -rx : i == 2 ? fx : -fx, az = i == 0 ? rz : i == 1 ? -rz : i == 2 ? fz : -fz;
            prism(r, x + ax * 0.2F, y, z + az * 0.2F, rx, rz, fx, fz, 0.13F, 0.13F, 0.0F, 0.22F, dark, light);
        }
        prism(r, x, y, z, rx, rz, fx, fz, 0.4F, 0.4F, 0.18F, 0.36F, dark, light);
        if (built < 0.08F) return;
        // Lower stage, with an orange band.
        float lower = Math.min(1, (built - 0.08F) / 0.4F);
        prism(r, x, y, z, rx, rz, fx, fz, 0.46F, 0.46F, 0.36F, 0.36F + 1.25F * lower, hull, light);
        if (lower > 0.3F) prism(r, x, y, z, rx, rz, fx, fz, 0.47F, 0.47F, 0.62F, 0.8F, stripe, light);
        // Four swept fins.
        if (lower > 0.2F) for (int i = 0; i < 4; i++) {
            float ax = i == 0 ? rx : i == 1 ? -rx : i == 2 ? fx : -fx, az = i == 0 ? rz : i == 1 ? -rz : i == 2 ? fz : -fz;
            fin(r, x, y, z, ax, az, red, light);
        }
        if (built < 0.48F) return;
        prism(r, x, y, z, rx, rz, fx, fz, 0.48F, 0.48F, 1.61F, 1.74F, dark, light);
        // Upper stage.
        float upper = Math.min(1, (built - 0.48F) / 0.34F);
        prism(r, x, y, z, rx, rz, fx, fz, 0.4F, 0.4F, 1.74F, 1.74F + 0.8F * upper, hull, light);
        if (upper > 0.5F) prism(r, x, y, z, rx, rz, fx, fz, 0.41F, 0.41F, 2.1F, 2.24F, red, light);
        if (built < 0.82F) return;
        // Nosecone fairing and its beacon.
        float nose = Math.min(1, (built - 0.82F) / 0.18F);
        cone(r, x, y + 2.54F, z, rx, rz, fx, fz, 0.4F, 0.95F * nose, hull, light);
        if (nose >= 1) prism(r, x, y, z, rx, rz, fx, fz, 0.05F, 0.05F, 3.49F, 3.62F, beacon, LightTexture.FULL_BRIGHT);
    }

    private static void v(FactoryRenderer r, float x, float y, float z, float u, float vv, int light, float shade) {
        r.vertex(x, y, z, u, vv, light, shade);
    }

    /** An upright box around (x, y, z), from y0 to y1, halfA along the right axis and halfB along the front axis. */
    private static void prism(FactoryRenderer r, float x, float y, float z, float rx, float rz, float fx, float fz, float halfA, float halfB, float y0, float y1,
                              TextureAtlasSprite t, int light) {
        float a = t.getU0(), b = t.getU1(), c = t.getV0(), d = t.getV1();
        float[][] corners = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
        float[] px = new float[4], pz = new float[4];
        for (int i = 0; i < 4; i++) {
            px[i] = x + rx * corners[i][0] * halfA + fx * corners[i][1] * halfB;
            pz[i] = z + rz * corners[i][0] * halfA + fz * corners[i][1] * halfB;
        }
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
    private static void cone(FactoryRenderer r, float x, float y, float z, float rx, float rz, float fx, float fz, float half, float h, TextureAtlasSprite t, int light) {
        float a = t.getU0(), b = t.getU1(), c = t.getV0(), d = t.getV1();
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

    /** A swept fin that sticks out to one side at the bottom. */
    private static void fin(FactoryRenderer r, float x, float y, float z, float ax, float az, TextureAtlasSprite t, int light) {
        float a = t.getU0(), b = t.getU1(), c = t.getV0(), d = t.getV1();
        float sx = -az, sz = ax, w = 0.035F;
        for (int side = -1; side <= 1; side += 2) {
            float ox = sx * w * side, oz = sz * w * side;
            // Root from y 0.25 to 1.15, outer edge lower and swept back.
            v(r, x + ax * 0.42F + ox, y + 0.25F, z + az * 0.42F + oz, a, d, light, 0.8F);
            v(r, x + ax * 0.42F + ox, y + 1.2F, z + az * 0.42F + oz, a, c, light, 0.8F);
            v(r, x + ax * 1.0F + ox, y + 0.75F, z + az * 1.0F + oz, b, c, light, 0.8F);
            v(r, x + ax * 1.0F + ox, y + 0.12F, z + az * 1.0F + oz, b, d, light, 0.8F);
        }
    }
}
