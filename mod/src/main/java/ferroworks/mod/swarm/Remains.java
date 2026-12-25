package ferroworks.mod.swarm;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import org.joml.Vector3f;

/** What is left of a dead enemy. */
final class Remains {
    /** How long it lies there. */
    static final int TICKS = 55;
    private static final DustParticleOptions DROPS = new DustParticleOptions(new Vector3f(0.2F, 0.07F, 0.06F), 1.2F);

    private Remains() {}

    /** On the client: dark drops and a little smoke. */
    static void scatter(Mob e, int count) {
        RandomSource r = e.getRandom();
        for (int i = 0; i < count * (1 + e.getBbWidth()); i++) {
            double x = e.getRandomX(0.8), y = e.getY() + r.nextDouble() * e.getBbHeight() * 0.6, z = e.getRandomZ(0.8);
            e.level().addParticle(DROPS, x, y, z, 0, 0, 0);
            if (i % 3 == 0) e.level().addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0.01, 0);
        }
    }
}
