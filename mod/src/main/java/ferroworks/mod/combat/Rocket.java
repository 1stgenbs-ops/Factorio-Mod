package ferroworks.mod.combat;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Flies straight on, faster and faster, and explodes on whatever it meets. */
public final class Rocket extends ThrowableItemProjectile {
    private static final double START = 0.8, FASTEST = 2.4, GAIN = 1.15;

    private int range = 60;
    private double flown;

    public Rocket(EntityType<? extends Rocket> type, Level level) {
        super(type, level);
    }

    static void launch(ServerLevel level, Player by, Item item, Vec3 from, Vec3 to, int range) {
        Rocket r = Arsenal.ROCKET.get().create(level);
        r.setItem(new ItemStack(item));
        r.setOwner(by);
        r.setPos(from);
        r.range = range;
        r.shoot(to.x - from.x, to.y - from.y, to.z - from.z, (float) START, 0);
        level.addFreshEntity(r);
    }

    @Override
    protected Item getDefaultItem() {
        return Arsenal.plain(Ammo.Type.ROCKET);
    }

    @Override
    protected double getDefaultGravity() {
        return 0;
    }

    @Override
    public void tick() {
        // Not the one of thrown things, which slows them down.
        baseTick();
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) {
            hitTargetOrDeflectSelf(hit);
            if (isRemoved()) return;
        }
        Vec3 v = getDeltaMovement();
        updateRotation();
        // Not in the face of whoever shot it.
        if (level().isClientSide && flown > 2) {
            for (int i = 0; i < 3; i++) {
                Vec3 at = position().add(v.scale(i / 3.0));
                level().addParticle(i == 0 ? ParticleTypes.FLAME : ParticleTypes.SMOKE, at.x, at.y + 0.1, at.z, v.x * -0.05, v.y * -0.05, v.z * -0.05);
            }
        }
        setPos(position().add(v));
        flown += v.length();
        if (v.length() < FASTEST) setDeltaMovement(v.scale(GAIN));
        if (flown > range && !level().isClientSide) explode(position(), null);
    }

    @Override
    protected void onHit(HitResult hit) {
        if (!level().isClientSide) explode(hit.getLocation().subtract(getDeltaMovement().normalize().scale(0.2)), hit);
    }

    private void explode(Vec3 at, HitResult hit) {
        ServerLevel level = (ServerLevel) level();
        Ammo a = Arsenal.ammo(getItem().getItem());
        LivingEntity by = getOwner() instanceof LivingEntity l ? l : null;
        if (a != null) {
            if (a.damage() > 0 && hit instanceof EntityHitResult e) Shots.hurt(e.getEntity(), Shots.source(level, Shots.BLAST, this, by), a.damage());
            Shots.blast(level, this, by, at, a.radius(), a.blast(), a.crater());
        }
        discard();
    }
}
