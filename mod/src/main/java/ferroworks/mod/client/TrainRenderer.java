package ferroworks.mod.client;

import ferroworks.mod.net.Packets;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draws locomotives, cargo wagons and fluid wagons on the rails: dark steel bodies with coloured trim. */
final class TrainRenderer {
    private TrainRenderer() {}

    private static float fx, fz, rx, rz, x, y, z;

    static void render(FactoryRenderer r, Frustum view) {
        Packets.Trains trains = ClientFactory.INSTANCE.trains;
        if (trains.cars().isEmpty()) return;
        TextureAtlasSprite steel = FactoryRenderer.atlas("block/train_steel"), dark = FactoryRenderer.atlas("block/train_dark"),
                red = FactoryRenderer.atlas("block/train_red"), yellow = FactoryRenderer.atlas("block/train_yellow"),
                blue = FactoryRenderer.atlas("block/train_blue"), lamp = FactoryRenderer.atlas("block/train_lamp"),
                wheel = FactoryRenderer.atlas("block/train_wheel");
        for (Packets.Trains.Info c : trains.cars()) {
            double wx = c.x() / 64.0, wy = c.y() / 64.0, wz = c.z() / 64.0;
            if (!view.isVisible(AABB.ofSize(new Vec3(wx, wy + 0.5, wz), 2.5, 2.5, 2.5))) continue;
            double dx = wx - r.cx, dy = wy - r.cy, dz = wz - r.cz;
            if (dx * dx + dz * dz > 128 * 128) continue;
            float yaw = (float) Math.toRadians(c.yaw());
            fx = Mth.cos(yaw);
            fz = Mth.sin(yaw);
            rx = -fz;
            rz = fx;
            x = (float) dx;
            y = (float) dy;
            z = (float) dz;
            int light = LevelRenderer.getLightColor(r.level, BlockPos.containing(wx, wy + 1, wz));
            // Wheels and underframe.
            box(r, -0.42F, 0.06F, -0.3F, 0.42F, 0.2F, 0.3F, wheel, light);
            box(r, -0.46F, 0.2F, -0.36F, 0.46F, 0.28F, 0.36F, dark, light);
            switch (c.kind()) {
                case 0 -> {
                    box(r, -0.45F, 0.28F, -0.34F, 0.2F, 0.62F, 0.34F, steel, light);
                    box(r, 0.2F, 0.28F, -0.34F, 0.45F, 0.86F, 0.34F, red, light);
                    box(r, -0.45F, 0.62F, -0.34F, 0.2F, 0.7F, 0.34F, red, light);
                    box(r, -0.2F, 0.7F, -0.1F, -0.05F, 0.92F, 0.1F, dark, light);
                    int lampLight = c.moving() ? LightTexture.FULL_BRIGHT : light;
                    box(r, 0.45F, 0.4F, -0.08F, 0.49F, 0.52F, 0.08F, lamp, lampLight);
                }
                case 1 -> {
                    box(r, -0.45F, 0.28F, -0.36F, 0.45F, 0.72F, 0.36F, steel, light);
                    box(r, -0.46F, 0.66F, -0.37F, 0.46F, 0.74F, 0.37F, yellow, light);
                    box(r, -0.36F, 0.74F, -0.28F, 0.36F, 0.78F, 0.28F, dark, light);
                }
                default -> {
                    box(r, -0.45F, 0.28F, -0.32F, 0.45F, 0.4F, 0.32F, dark, light);
                    box(r, -0.42F, 0.4F, -0.3F, 0.42F, 0.82F, 0.3F, blue, light);
                    float fill = c.fill() / 100F;
                    if (fill > 0) box(r, -0.43F, 0.4F, -0.31F, -0.43F + 0.86F * fill, 0.46F, 0.31F, lamp, LightTexture.FULL_BRIGHT);
                    box(r, -0.1F, 0.82F, -0.1F, 0.1F, 0.88F, 0.1F, steel, light);
                }
            }
        }
    }

    private static void corner(FactoryRenderer r, float f, float u, float s, float tu, float tv, int light, float shade) {
        r.vertex(x + fx * f + rx * s, y + u, z + fz * f + rz * s, tu, tv, light, shade);
    }

    /** A box along the direction of the car. */
    private static void box(FactoryRenderer r, float f0, float u0, float s0, float f1, float u1, float s1, TextureAtlasSprite t, int light) {
        float a = t.getU0(), b = t.getU1(), c = t.getV0(), d = t.getV1();
        // Top
        corner(r, f1, u1, s0, a, c, light, 1);
        corner(r, f0, u1, s0, a, d, light, 1);
        corner(r, f0, u1, s1, b, d, light, 1);
        corner(r, f1, u1, s1, b, c, light, 1);
        // Bottom
        corner(r, f1, u0, s1, a, c, light, 0.5F);
        corner(r, f0, u0, s1, a, d, light, 0.5F);
        corner(r, f0, u0, s0, b, d, light, 0.5F);
        corner(r, f1, u0, s0, b, c, light, 0.5F);
        // Sides
        corner(r, f1, u0, s1, a, d, light, 0.8F);
        corner(r, f1, u1, s1, a, c, light, 0.8F);
        corner(r, f1, u1, s0, b, c, light, 0.8F);
        corner(r, f1, u0, s0, b, d, light, 0.8F);
        corner(r, f0, u0, s0, a, d, light, 0.8F);
        corner(r, f0, u1, s0, a, c, light, 0.8F);
        corner(r, f0, u1, s1, b, c, light, 0.8F);
        corner(r, f0, u0, s1, b, d, light, 0.8F);
        corner(r, f0, u0, s1, a, d, light, 0.65F);
        corner(r, f0, u1, s1, a, c, light, 0.65F);
        corner(r, f1, u1, s1, b, c, light, 0.65F);
        corner(r, f1, u0, s1, b, d, light, 0.65F);
        corner(r, f1, u0, s0, a, d, light, 0.65F);
        corner(r, f1, u1, s0, a, c, light, 0.65F);
        corner(r, f0, u1, s0, b, c, light, 0.65F);
        corner(r, f0, u0, s0, b, d, light, 0.65F);
    }
}
