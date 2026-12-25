package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.phys.Vec3;

/** The bright streak of a bullet. It covers the whole way in three ticks. */
final class TracerParticle extends TextureSheetParticle {
    private static final int TICKS = 3;
    private static final double LONG = 2.5, WIDE = 0.02;

    private final Vec3 from, way;

    private TracerParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        from = new Vec3(x, y, z);
        way = new Vec3(dx, dy, dz);
        lifetime = TICKS;
        hasPhysics = false;
        // It is seen for as long as any part of the way is.
        setBoundingBox(new net.minecraft.world.phys.AABB(from, from.add(way)));
    }

    static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new TracerParticle(level, x, y, z, dx, dy, dz, sprites);
    }

    @Override
    public void tick() {
        if (age++ >= lifetime) remove();
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float partial) {
        double length = way.length(), head = Math.min(length, (age + partial) * length / TICKS), tail = Math.max(0, head - LONG);
        if (head - tail < 0.01) return;
        Vec3 dir = way.scale(1 / length), a = from.add(dir.scale(tail)).subtract(camera.getPosition()), b = from.add(dir.scale(head)).subtract(camera.getPosition());
        Vec3 side = dir.cross(b).normalize().scale(WIDE);
        corner(out, a.subtract(side), getU0(), getV0());
        corner(out, a.add(side), getU0(), getV1());
        corner(out, b.add(side), getU1(), getV1());
        corner(out, b.subtract(side), getU1(), getV0());
        // Also from behind.
        corner(out, b.subtract(side), getU1(), getV0());
        corner(out, b.add(side), getU1(), getV1());
        corner(out, a.add(side), getU0(), getV1());
        corner(out, a.subtract(side), getU0(), getV0());
    }

    private static void corner(VertexConsumer out, Vec3 p, float u, float v) {
        out.addVertex((float) p.x, (float) p.y, (float) p.z).setUv(u, v).setColor(1F, 1F, 1F, 1F).setLight(LightTexture.FULL_BRIGHT);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
