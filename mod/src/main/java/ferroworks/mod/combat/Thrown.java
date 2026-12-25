package ferroworks.mod.combat;

import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A grenade or a capsule in the air. */
public final class Thrown extends ThrowableItemProjectile {
    private static final double GRENADE = 5.5, CRATER = 2.2, SLOWS = 7;
    private static final int DAMAGE = 35, PARTS = 7;
    /** Three quarters slower for half a minute. */
    private static final int SLOW_TICKS = 600, SLOW_LEVEL = 4;

    public Thrown(EntityType<? extends Thrown> type, Level level) {
        super(type, level);
    }

    @Override
    protected Item getDefaultItem() {
        return Arsenal.THROWN.get(ThrownItem.Kind.GRENADE).get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.05;
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level) || !(getItem().getItem() instanceof ThrownItem item)) return;
        LivingEntity by = getOwner() instanceof LivingEntity l ? l : null;
        // A little away from the wall, which would shield everything else.
        Vec3 at = hit.getLocation().subtract(getDeltaMovement().normalize().scale(0.2)).add(0, 0.1, 0);
        switch (item.kind) {
            case GRENADE -> Shots.blast(level, this, by, at, GRENADE, DAMAGE, CRATER);
            case CLUSTER_GRENADE -> {
                Shots.blast(level, this, by, at, GRENADE, DAMAGE, CRATER);
                for (int i = 0; i < PARTS; i++) {
                    Thrown t = Arsenal.THROWN_ENTITY.get().create(level);
                    t.setItem(new ItemStack(getDefaultItem()));
                    t.setOwner(by);
                    t.setPos(at.add(0, 0.2, 0));
                    double angle = Math.PI * 2 * i / PARTS;
                    t.setDeltaMovement(Math.cos(angle) * 0.24, 0.42, Math.sin(angle) * 0.24);
                    level.addFreshEntity(t);
                }
            }
            case POISON_CAPSULE -> PoisonCloud.open(level, by, at);
            case SLOWDOWN_CAPSULE -> {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SLOWS), e -> e != by && e.distanceToSqr(at) <= SLOWS * SLOWS)) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, SLOW_LEVEL), by);
                }
                Wreck.douse(level, at, SLOWS);
                level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.5, at.z, 160, SLOWS / 2.5, 0.5, SLOWS / 2.5, 0.05);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1, 0.8F);
            }
        }
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, getItem()), at.x, at.y, at.z, 6, 0.1, 0.1, 0.1, 0.1);
        discard();
    }
}
