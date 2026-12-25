package ferroworks.mod.combat;

import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What happens when a player shoots. What becomes of blocks is in {@link Wreck}. */
public final class Shots {
    private Shots() {}

    public static final ResourceKey<DamageType> SHOT = type("shot"), BLAST = type("blast"), FLAME = type("flame"), POISON = type("poison");
    /** Part of an explosion that reaches the player who caused it, in percent. */
    private static final int OWN_FAULT = 40;
    private static final int BURNS = 100;
    /** Blocks that one bullet can break and fly through. */
    private static final int THROUGH = 4;

    private static ResourceKey<DamageType> type(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Ferroworks.id(name));
    }

    static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, Entity direct, Entity by) {
        return new DamageSource(level.registryAccess().holderOrThrow(type), direct, by);
    }

    static void fire(ServerLevel level, Player p, Gun gun, Item item) {
        Ammo ammo = Arsenal.ammo(item);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        // Bullets leave from the eye, so that they hit what the cross is on, but seem to come out of the gun.
        boolean right = p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT == (p.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND);
        Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + (right ? 90 : -90));
        // The longer a gun is, the closer its end is to the middle of the view.
        double aside = switch (gun) {
            case PISTOL -> 0.52;
            case SUBMACHINE_GUN -> 0.38;
            default -> 0.32;
        };
        Vec3 muzzle = eye.add(look.scale(0.9)).add(side.scale(aside)).add(0, -0.22, 0);
        int damage = ammo.damage() * gun.power / 100;
        switch (gun.ammo) {
            case MAGAZINE, SHELLS -> {
                for (int i = 0; i < ammo.pellets(); i++) shoot(level, p, eye, muzzle, stray(look, gun.spread, p.getRandom()), gun.range, damage);
                boolean shells = gun.ammo == Ammo.Type.SHELLS;
                sound(level, p, shells ? SoundEvents.GENERIC_EXPLODE.value() : SoundEvents.FIREWORK_ROCKET_BLAST, shells ? 0.45F : 0.7F, shells ? 1.9F : 1.5F);
                show(level, Arsenal.FLASH.get(), muzzle, Vec3.ZERO);
            }
            case ROCKET -> {
                Rocket.launch(level, p, item, muzzle, eye.add(look.scale(gun.range)), gun.range);
                sound(level, p, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1.2F, 0.7F);
            }
            case FUEL -> {
                flame(level, p, eye, muzzle, look, gun.range, damage);
                if (p.tickCount % 6 < gun.pause) sound(level, p, SoundEvents.FIRECHARGE_USE, 0.35F, 0.6F);
            }
        }
    }

    private static void sound(ServerLevel level, Player p, SoundEvent s, float volume, float pitch) {
        level.playSound(null, p.getX(), p.getEyeY(), p.getZ(), s, SoundSource.PLAYERS, volume, pitch + p.getRandom().nextFloat() * 0.15F);
    }

    /** One particle that flies, also for players who are far away. */
    private static void show(ServerLevel level, ParticleOptions type, Vec3 at, Vec3 speed) {
        for (ServerPlayer p : level.players()) level.sendParticles(p, type, true, at.x, at.y, at.z, 0, speed.x, speed.y, speed.z, 1);
    }

    /** Turns a direction by up to this many degrees. */
    private static Vec3 stray(Vec3 look, double degrees, RandomSource r) {
        if (degrees == 0) return look;
        double far = Math.tan(Math.toRadians(degrees)) * Math.sqrt(r.nextDouble()), angle = r.nextDouble() * Math.PI * 2;
        Vec3 a = look.cross(Math.abs(look.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), b = look.cross(a);
        return look.add(a.scale(Math.cos(angle) * far)).add(b.scale(Math.sin(angle) * far)).normalize();
    }

    private static boolean target(Entity e, Entity by) {
        return e != by && e.isAlive() && !e.isSpectator() && e.canBeHitByProjectile() && !(e instanceof Player o && by instanceof Player p && !p.canHarmPlayer(o))
                && !e.isPassengerOfSameVehicle(by);
    }

    /** Hurts without the short protection after each hit, which would swallow most bullets. */
    static boolean hurt(Entity e, DamageSource source, double points) {
        e.invulnerableTime = 0;
        return e.hurt(source, (float) (points / Species.POINTS));
    }

    private static void shoot(ServerLevel level, Player p, Vec3 from, Vec3 muzzle, Vec3 dir, int range, int damage) {
        BlockHitResult block;
        Vec3 end;
        EntityHitResult hit;
        int through = 0;
        do {
            block = level.clip(new ClipContext(from, from.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            end = block.getLocation();
            hit = ProjectileUtil.getEntityHitResult(level, p, from, end, new AABB(from, end).inflate(1), e -> target(e, p), 0.1F);
        } while (hit == null && block.getType() == HitResult.Type.BLOCK && through++ < THROUGH && Wreck.shoot(level, p, block.getBlockPos(), damage));
        if (hit != null) {
            end = from.add(dir.scale(Math.sqrt(hit.getEntity().getBoundingBox().distanceToSqr(from))));
            hurt(hit.getEntity(), source(level, SHOT, p, p), damage);
        } else if (block.getType() == HitResult.Type.BLOCK) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(block.getBlockPos())), end.x, end.y, end.z, 3, 0.05, 0.05, 0.05, 0.1);
            if (level.getBlockState(block.getBlockPos()).is(Content.NEST)) FactoryLevel.get(level).swarm.shootNest(block.getBlockPos(), damage, p);
        }
        show(level, Arsenal.TRACER.get(), muzzle, end.subtract(muzzle));
    }

    private static void flame(ServerLevel level, Player p, Vec3 from, Vec3 muzzle, Vec3 dir, int range, int damage) {
        BlockHitResult block = level.clip(new ClipContext(from, from.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        double far = block.getLocation().distanceTo(from);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, block.getLocation()).inflate(1.5), e -> target(e, p))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(from);
            double along = to.dot(dir);
            // The flame gets wider on its way.
            double wide = 0.4 + along * 0.1 + e.getBbWidth() / 2;
            if (along < 0 || along > far + e.getBbWidth() || to.subtract(dir.scale(along)).length() > wide || !p.hasLineOfSight(e)) continue;
            if (hurt(e, source(level, FLAME, p, p), damage) && !e.fireImmune()) e.igniteForTicks(BURNS);
        }
        if (block.getType() == HitResult.Type.BLOCK && level.getBlockState(block.getBlockPos()).is(Content.NEST)) {
            FactoryLevel.get(level).swarm.shootNest(block.getBlockPos(), damage, p);
        }
        Wreck.burn(level, p, from, dir, Math.min(far, range), block, damage);
        for (int i = 0; i < 5; i++) {
            Vec3 speed = stray(dir, 5, p.getRandom()).scale(Math.min(far, range) * (0.055 + p.getRandom().nextDouble() * 0.02));
            // The smoke starts further away, or it would cover the view.
            if (i == 4) show(level, ParticleTypes.SMOKE, muzzle.add(speed.scale(6)), speed);
            else show(level, ParticleTypes.FLAME, muzzle.add(speed.scale(0.8 + p.getRandom().nextDouble())), speed);
        }
    }

    /**
     * An explosion that hurts everything around it and tears a hole into the ground.
     *
     * @param by     the player who caused it, or null
     * @param crater how hard it hits blocks. TNT has 4
     */
    static void blast(ServerLevel level, Entity direct, LivingEntity by, Vec3 at, double radius, int damage, double crater) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), e -> e.isAlive() && !e.isSpectator())) {
            if (e.getBoundingBox().distanceToSqr(at) > radius * radius || Explosion.getSeenPercent(at, e) == 0) continue;
            if (e != by && by instanceof Player p && e instanceof Player o && !p.canHarmPlayer(o)) continue;
            hurt(e, source(level, BLAST, direct, by), e == by ? damage * OWN_FAULT / 100.0 : damage);
        }
        FactoryLevel.get(level).swarm.blastNests(at, radius, damage, by);
        // Last, because walls protect whoever stands behind them.
        Wreck.crater(level, direct, by, at, crater, damage);
        show(level, radius > 3 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, at, Vec3.ZERO);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, (int) (radius * 5), radius / 3, radius / 5, radius / 3, 0.02);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, radius > 3 ? 2.5F : 1.6F, 1 + level.random.nextFloat() * 0.3F);
    }
}
