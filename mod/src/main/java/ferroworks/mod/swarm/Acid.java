package ferroworks.mod.swarm;

import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A blob of acid from a spitter or a worm. It flies in an arc, so whoever keeps moving is not hit. */
public final class Acid extends Projectile {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Ferroworks.id("acid"));
    private static final DustParticleOptions DROPS = new DustParticleOptions(new Vector3f(0.55F, 0.62F, 0.16F), 1.1F);
    private static final double FALL = 0.05, SPLASH = 1.3;
    private static final int SLOWED = 40;

    /** In points. */
    private int damage;

    public Acid(EntityType<? extends Acid> type, Level level) {
        super(type, level);
    }

    /** @param speed blocks per tick along the ground */
    static void spit(Mob by, Vec3 at, int damage, double speed) {
        Acid a = Content.ACID.get().create(by.level());
        Vec3 from = by.getEyePosition().add(by.getViewVector(1).scale(by.getBbWidth() * 0.6));
        double dx = at.x - from.x, dz = at.z - from.z;
        int ticks = Math.max(2, (int) Math.round(Math.hypot(dx, dz) / speed));
        a.setOwner(by);
        a.damage = damage;
        a.setPos(from);
        a.setDeltaMovement(dx / ticks, (at.y - from.y) / ticks + FALL * (ticks - 1) / 2, dz / ticks);
        by.level().addFreshEntity(a);
        by.level().playSound(null, by, Content.voice(by instanceof WormMob ? "worm" : "spitter", "attack"), SoundSource.HOSTILE, 1, by.getVoicePitch());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) hitTargetOrDeflectSelf(hit);
        Vec3 v = getDeltaMovement();
        if (level().isClientSide) level().addParticle(DROPS, getX(), getY() + 0.15, getZ(), 0, 0, 0);
        setPos(position().add(v));
        setDeltaMovement(v.x, v.y - FALL, v.z);
        if (tickCount > 200) discard();
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        return super.canHitEntity(e) && !SwarmLevel.hostile(e);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 at = hit.getLocation();
        DamageSource source = new DamageSource(level.registryAccess().holderOrThrow(DAMAGE), this, getOwner());
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().move(at.subtract(position())).inflate(SPLASH), this::canHitEntity)) {
            // Every blob counts, also when many of them hit at once.
            e.invulnerableTime = 0;
            if (e.hurt(source, (float) damage / Species.POINTS)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWED, 1));
        }
        if (hit instanceof BlockHitResult b) FactoryLevel.get(level).swarm.bite(b.getBlockPos(), damage);
        level.sendParticles(DROPS, at.x, at.y + 0.2, at.z, 14, 0.5, 0.2, 0.5, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE, 0.4F, 1.6F);
        discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Damage", damage);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        damage = tag.getInt("Damage");
    }
}
