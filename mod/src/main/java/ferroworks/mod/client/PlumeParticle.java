package ferroworks.mod.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** A white cloud over a cooling tower. It rises, grows and slowly drifts away with the wind. */
final class PlumeParticle extends TextureSheetParticle {
    private static final float THICK = 0.55F;
    /** The wind is the same for all of them, so that every tower has its cloud on the same side. */
    private static final double WIND = 0.0012;

    private final float first;

    private PlumeParticle(ClientLevel level, double x, double y, double z, double up, SpriteSet sprites) {
        super(level, x, y, z);
        pickSprite(sprites);
        first = 1.2F + random.nextFloat() * 0.8F;
        lifetime = 130 + random.nextInt(90);
        hasPhysics = false;
        friction = 0.995F;
        gravity = 0;
        xd = (random.nextDouble() - 0.5) * 0.02;
        yd = up;
        zd = (random.nextDouble() - 0.5) * 0.02;
        roll = oRoll = random.nextFloat() * Mth.TWO_PI;
        quadSize = first;
        alpha = 0;
        float grey = 0.9F + random.nextFloat() * 0.1F;
        setColor(grey, grey, grey);
    }

    static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new PlumeParticle(level, x, y, z, dy, sprites);
    }

    @Override
    public void tick() {
        super.tick();
        float t = (float) age / lifetime;
        xd += WIND;
        zd += WIND * 0.4;
        quadSize = first * (1 + 2.2F * t);
        alpha = THICK * Math.min(1, t * 10) * (1 - t);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
