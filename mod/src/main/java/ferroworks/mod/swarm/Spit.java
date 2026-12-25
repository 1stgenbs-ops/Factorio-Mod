package ferroworks.mod.swarm;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Stands still and spits acid at players and buildings. */
final class Spit extends Goal {
    /** Ticks between two looks for a building. */
    private static final int SEARCH = 20;

    private final Mob mob;
    private final int range, damage, pause;
    private final double speed;
    /** Whether it may walk up to its target. */
    private final BooleanSupplier hunts;
    private final Supplier<BlockPos> buildings;
    private BlockPos building;
    private long ready;

    Spit(Mob mob, int range, int damage, int pause, double speed, BooleanSupplier hunts, Supplier<BlockPos> buildings) {
        this.mob = mob;
        this.range = range;
        this.damage = damage;
        this.pause = pause;
        this.speed = speed;
        this.hunts = hunts;
        this.buildings = buildings;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean reaches(LivingEntity t) {
        return mob.distanceToSqr(t) <= range * range && mob.getSensing().hasLineOfSight(t);
    }

    private LivingEntity living() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive() && (hunts.getAsBoolean() || reaches(t)) ? t : null;
    }

    @Override
    public boolean canUse() {
        if (living() != null) return true;
        // Two in three calls are skipped by the game itself.
        if (mob.getRandom().nextInt(reducedTickDelay(SEARCH)) != 0) return false;
        building = buildings.get();
        return building != null;
    }

    @Override
    public boolean canContinueToUse() {
        if (living() != null) return true;
        if (building != null && mob.tickCount % SEARCH == 0) building = buildings.get();
        return building != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.getNavigation().stop();
    }

    @Override
    public void stop() {
        building = null;
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity t = living();
        Vec3 at;
        if (t != null) {
            at = t.position().add(0, t.getBbHeight() * 0.4, 0);
            if (!reaches(t)) {
                if (mob.tickCount % 10 == 0) mob.getNavigation().moveTo(t, 1);
                mob.getLookControl().setLookAt(at);
                return;
            }
        } else if (building != null) {
            at = Vec3.atCenterOf(building);
        } else {
            return;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(at.x, at.y, at.z, 30, 60);
        spit(at);
    }

    /** Spits if it is ready to. */
    void spit(Vec3 at) {
        long now = mob.level().getGameTime();
        if (now < ready && ready - now <= pause) return;
        ready = now + pause;
        mob.swing(InteractionHand.MAIN_HAND);
        Acid.spit(mob, at, damage, speed);
    }
}
