package ferroworks.mod.swarm;

import ferroworks.core.swarm.FlowField;
import ferroworks.core.swarm.Hive;
import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * An enemy. It lives at a nest, or walks with a group to a factory. In a group it follows the shared direction
 * map, so hundreds of them need no path of their own. Half of the species bite, the others spit acid.
 */
public final class Skitter extends Monster {
    /** Ticks without getting anywhere after which one leaves its group. */
    private static final int LOST = 600;
    /** Ticks that an attack takes to look at. */
    private static final float STRIKE = 11;

    public final Species species;
    /** Where it belongs, or 0. At most one of them is set. */
    private long nest, group;
    /** Set together with one of them. */
    private SwarmLevel swarm;
    private int bite, struck = -100;
    /** Only for one that spits. */
    private Spit spit;

    public Skitter(EntityType<? extends Skitter> type, Level level, Species species) {
        super(type, level);
        this.species = species;
        xpReward = 1 + species.size() * 4;
        // Not with the other goals, because those are made before the species is known.
        if (level.isClientSide) return;
        if (species.spits()) {
            spit = new Spit(this, species.range, species.damage, species.attackTicks, 0.8, () -> group == 0, 6,
                    () -> group == 0 ? null : swarm.prey(getEyePosition(), species.range, true));
            goalSelector.addGoal(1, spit);
        } else {
            goalSelector.addGoal(1, new Bite());
        }
    }

    public static AttributeSupplier.Builder attributes(Species s) {
        double speed = new double[]{0.35, 0.38, 0.38, 0.42}[s.size()] * (s.spits() ? 0.85 : 1);
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, (double) s.health / Species.POINTS)
                .add(Attributes.ATTACK_DAMAGE, (double) s.damage / Species.POINTS).add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.FOLLOW_RANGE, 24)
                .add(Attributes.KNOCKBACK_RESISTANCE, s.size() * 0.3).add(Attributes.SAFE_FALL_DISTANCE, 6);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new March());
        goalSelector.addGoal(5, new RandomStrollGoal(this, 0.6));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Skitter.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    void livesAt(SwarmLevel swarm, Hive.Nest n) {
        this.swarm = swarm;
        nest = n.id;
        n.guards++;
    }

    void joins(SwarmLevel swarm, Hive.Group g) {
        this.swarm = swarm;
        group = g.id;
    }

    public boolean marches() {
        return group != 0;
    }

    // ---- Coming and going ----

    /** Nests and groups remember how many they have, so these are not saved with the chunk. */
    @Override
    public boolean shouldBeSaved() {
        return nest == 0 && group == 0 && super.shouldBeSaved();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return group == 0;
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        leave(getRemovalReason() == null || getRemovalReason().shouldDestroy());
    }

    private void leave(boolean died) {
        if (nest != 0) {
            Hive.Nest n = swarm.hive.nest(nest);
            if (n != null) n.guards--;
        }
        if (group != 0) {
            Hive.Group g = swarm.hive.group(group);
            if (g != null) g.back(species, died);
        }
        nest = group = 0;
    }

    // ---- Fighting ----

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) amount = (float) (species.afterArmour(amount * Species.POINTS) / Species.POINTS);
        return super.hurt(source, amount);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        // Every bite counts, also when many of them attack at once.
        target.invulnerableTime = 0;
        return super.doHurtTarget(target);
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        if (bite > 0) bite--;
        super.aiStep();
    }

    private void bite(BlockPos p) {
        getLookControl().setLookAt(Vec3.atCenterOf(p));
        if (spit != null) {
            spit.spit(Vec3.atCenterOf(p));
            return;
        }
        if (bite > 0) return;
        snap();
        swarm.bite(p, species.damage);
    }

    private void snap() {
        bite = species.attackTicks;
        swing(InteractionHand.MAIN_HAND);
        playSound(voice("attack"), getSoundVolume(), getVoicePitch());
    }

    private final class Bite extends MeleeAttackGoal {
        Bite() {
            super(Skitter.this, 1, false);
        }

        /** Players near the way are attacked, but nobody can hold up a group from the top of a pillar. */
        private boolean worthIt() {
            LivingEntity t = getTarget();
            return group == 0 || t != null && Math.abs(t.getY() - getY()) < 2.5 && distanceToSqr(t) < 100;
        }

        @Override
        public boolean canUse() {
            return worthIt() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return worthIt() && super.canContinueToUse();
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (bite > 0 || !isWithinMeleeAttackRange(target) || !getSensing().hasLineOfSight(target)) return;
            snap();
            doHurtTarget(target);
        }
    }

    /** Follows the direction map to the factory and breaks what is in the way. */
    private final class March extends Goal {
        private int still;
        private Vec3 last = Vec3.ZERO;

        March() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return group != 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            getNavigation().stop();
            still = 0;
        }

        @Override
        public void tick() {
            Hive.Group g = swarm.hive.group(group);
            Ground ground = g == null ? null : swarm.ground(g.target);
            if (ground == null || ground.ready() && ground.goals.length == 0) {
                // The factory is gone. From now on it roams.
                leave(true);
                return;
            }
            if (!ground.ready()) return;
            if (tickCount % 20 == 0) {
                still = position().distanceToSqr(last) < 1 ? still + 20 : 0;
                last = position();
            }
            int x = getBlockX(), z = getBlockZ(), d = ground.field.direction(x, z);
            if (d >= 0) {
                int tx = x + FlowField.DX[d], tz = z + FlowField.DZ[d];
                BlockPos block = ground.obstacle(tx, tz) > 0 ? ground.obstacleAt(tx, tz) : null;
                if (block == null && still >= 40) block = near(ground, x, z);
                if (block != null) {
                    still = Math.min(still, 40);
                    bite(block);
                } else {
                    getMoveControl().setWantedPosition(tx + 0.5, getY(), tz + 0.5, 1);
                }
            } else if (still > LOST) {
                leave(true);
            } else if (Math.abs(x - ground.field.x0 - Ground.SIZE / 2) >= Ground.SIZE / 2 || Math.abs(z - ground.field.z0 - Ground.SIZE / 2) >= Ground.SIZE / 2) {
                getMoveControl().setWantedPosition(ground.field.x0 + Ground.SIZE / 2.0, getY(), ground.field.z0 + Ground.SIZE / 2.0, 1);
            } else if (still >= 40) {
                BlockPos block = near(ground, x, z);
                if (block != null) bite(block);
            }
        }

        /** Something breakable next to it, for one that is stuck between things. */
        private BlockPos near(Ground ground, int x, int z) {
            for (int i = 0; i < 8; i++) {
                int tx = x + FlowField.DX[i], tz = z + FlowField.DZ[i];
                BlockPos p = ground.obstacle(tx, tz) > 0 ? ground.obstacleAt(tx, tz) : null;
                if (p != null) return p;
            }
            return null;
        }
    }

    // ---- Dying ----

    /** It lies there for a while, and is gone without the usual white puff. */
    @Override
    protected void tickDeath() {
        if (++deathTime < Remains.TICKS || level().isClientSide || isRemoved()) return;
        level().broadcastEntityEvent(this, EntityEvent.POOF);
        remove(RemovalReason.KILLED);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == EntityEvent.POOF) Remains.scatter(this, 12);
        else super.handleEntityEvent(event);
        if (event == EntityEvent.DEATH) Remains.scatter(this, 6);
    }

    /** Nobody aims at a dead one that lies in front of a living one. */
    @Override
    public boolean isPickable() {
        return isAlive() && super.isPickable();
    }

    // ---- Attacks as seen by players ----

    @Override
    public void swing(InteractionHand hand, boolean all) {
        super.swing(hand, all);
        struck = tickCount;
    }

    /** How far its last attack has got, from 0 to 1, and 0 again when it is over. */
    public float strike(float partial) {
        float t = (tickCount - struck + partial) / STRIKE;
        return t >= 0 && t < 1 ? t : 0;
    }

    // ---- Sounds ----

    private SoundEvent voice(String what) {
        return Content.voice(species.spits() ? "spitter" : "skitter", what);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return voice("ambient");
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return voice("hurt");
    }

    @Override
    protected SoundEvent getDeathSound() {
        return voice("death");
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(voice("step"), 0.5F + species.size() * 0.2F, getVoicePitch());
    }

    /** Many of them live side by side, so each one is rarely heard. */
    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F + species.size() * 0.15F;
    }

    @Override
    public float getVoicePitch() {
        return 1.2F - species.size() * 0.15F + random.nextFloat() * 0.15F;
    }
}
