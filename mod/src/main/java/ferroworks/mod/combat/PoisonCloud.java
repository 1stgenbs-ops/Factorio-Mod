package ferroworks.mod.combat;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.UUID;

/** Hurts everything alive inside of it, as often as it comes. Armour does not help, which makes it the way to kill worms. */
public final class PoisonCloud extends Entity {
    private static final int LIFE = 400, EVERY = 10, DAMAGE = 8, WITHERS = 24;
    private static final double RADIUS = 6, HEIGHT = 3;
    private static final DustParticleOptions HAZE = new DustParticleOptions(new Vector3f(0.47F, 0.68F, 0.27F), 3);

    private UUID owner;
    private int age;

    public PoisonCloud(EntityType<? extends PoisonCloud> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    static void open(ServerLevel level, LivingEntity by, Vec3 at) {
        PoisonCloud c = Arsenal.CLOUD.get().create(level);
        c.owner = by == null ? null : by.getUUID();
        c.setPos(at);
        level.addFreshEntity(c);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1, 0.7F);
    }

    @Override
    public void tick() {
        if (level().isClientSide) {
            for (int i = 0; i < 16; i++) {
                double angle = random.nextDouble() * Math.PI * 2, far = Math.sqrt(random.nextDouble()) * RADIUS;
                level().addAlwaysVisibleParticle(i < 4 ? HAZE : ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0.42F, 0.72F, 0.2F),
                        getX() + Math.cos(angle) * far, getY() + random.nextDouble() * HEIGHT * 0.7, getZ() + Math.sin(angle) * far, 0, 0, 0);
            }
            return;
        }
        if (++age > LIFE) {
            discard();
            return;
        }
        if (age % EVERY != 0) return;
        ServerLevel level = (ServerLevel) level();
        LivingEntity by = owner != null && level.getEntity(owner) instanceof LivingEntity l ? l : null;
        Wreck.wither(level, by, position(), RADIUS, HEIGHT, WITHERS);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(RADIUS, HEIGHT, RADIUS), LivingEntity::isAlive)) {
            double dx = e.getX() - getX(), dz = e.getZ() - getZ();
            if (dx * dx + dz * dz <= RADIUS * RADIUS) Shots.hurt(e, Shots.source(level, Shots.POISON, this, by), DAMAGE);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        if (tag.hasUUID("Owner")) owner = tag.getUUID("Owner");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        if (owner != null) tag.putUUID("Owner", owner);
    }
}
