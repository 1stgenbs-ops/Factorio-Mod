package ferroworks.mod.swarm;

import ferroworks.core.swarm.Species;
import ferroworks.core.swarm.Worm;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A worm beside a nest. It is rooted in the ground and is saved with its chunk like any animal. */
public final class WormMob extends Monster {
    private static final int PAUSE = 40;
    private static final double SPEED = 1;
    /** Ticks that an attack takes to look at. */
    private static final float STRIKE = 14;

    public final Worm kind;
    private int struck = -100;

    public WormMob(EntityType<? extends WormMob> type, Level level, Worm kind) {
        super(type, level);
        this.kind = kind;
        xpReward = 10 + kind.ordinal() * 10;
        if (level.isClientSide) return;
        goalSelector.addGoal(1, new Spit(this, kind.range, kind.damage, PAUSE, SPEED, () -> false, 20,
                () -> level() instanceof ServerLevel l ? FactoryLevel.get(l).swarm.prey(getEyePosition(), kind.range, false) : null));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, kind.range));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Skitter.class, WormMob.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public static AttributeSupplier.Builder attributes(Worm w) {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, (double) w.health / Species.POINTS)
                .add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.FOLLOW_RANGE, w.range).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) amount = (float) (kind.afterArmour(amount * Species.POINTS) / Species.POINTS);
        return super.hurt(source, amount);
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---- Rooted ----

    @Override
    public void travel(Vec3 wish) {
        setDeltaMovement(0, getDeltaMovement().y, 0);
        super.travel(Vec3.ZERO);
    }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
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

    @Override
    protected SoundEvent getAmbientSound() {
        return Content.voice("worm", "ambient");
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Content.voice("worm", "hurt");
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Content.voice("worm", "death");
    }

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    public float getVoicePitch() {
        return 1.1F - kind.ordinal() * 0.1F + random.nextFloat() * 0.1F;
    }
}
