package ferroworks.mod.combat;

import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.swarm.SwarmLevel;
import ferroworks.mod.worldgen.WorldRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What the weapons of players do to blocks. Everything goes through the same events as a player who breaks or places
 * a block by hand, so that mods that protect land can say no. Machines and chests are left alone, unless the world says otherwise.
 */
final class Wreck {
    /** Bullets fly through these and break them, chip away at these, flames melt these, and poison kills these. */
    private static final TagKey<Block> SHATTERS = tag("shots_shatter"), WEARS = tag("shots_wear"), MELTS = tag("flames_melt"), DIES = tag("poison_kills");
    /** Nothing here harms these, and these are no machines, although something is inside. */
    private static final TagKey<Block> SAFE = tag("weapons_spare"), PLAIN = tag("weapons_ruin");
    /** Shots that melt or light a block, one in this many, and flammability at which every shot burns a block away. */
    private static final int MELT = 3, BURN = 300;
    /** Added to the flammability of a block, because a flamethrower is hotter than a fire next to it. */
    private static final int HEAT = 15;
    private static final int DEBRIS = 8;

    private Wreck() {}

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, Ferroworks.id(name));
    }

    private static boolean off(ServerLevel level) {
        return !level.getGameRules().getBoolean(WorldRules.WEAPONS);
    }

    private static boolean machinesToo(ServerLevel level) {
        return level.getGameRules().getBoolean(WorldRules.WEAPONS_MACHINES);
    }

    /** Machines, chests and whatever else has something inside stay whole by default, also those of other mods. */
    private static boolean spared(ServerLevel level, BlockState s) {
        return s.is(SAFE) || !machinesToo(level) && (s.getBlock() instanceof MachineBlock || s.hasBlockEntity() && !s.is(PLAIN));
    }

    /** Whether this player may change this block. */
    private static boolean may(ServerLevel level, Player p, BlockPos at) {
        return p.mayBuild() && level.mayInteract(p, at);
    }

    private static boolean mayBreak(ServerLevel level, Player p, BlockPos at, BlockState s) {
        return may(level, p, at) && !(p instanceof ServerPlayer sp && CommonHooks.fireBlockBreak(level, sp.gameMode.getGameModeForPlayer(), sp, at, s).isCanceled());
    }

    /** Puts something else where a block was. */
    private static void turn(ServerLevel level, BlockPos at, BlockState to) {
        level.setBlockAndUpdate(at, to);
        FactoryLevel.get(level).swarm.changed(at);
    }

    // ---- Bullets ----

    /** A bullet hits a block. Returns true when the block breaks and the bullet flies on. */
    static boolean shoot(ServerLevel level, Player p, BlockPos at, int damage) {
        BlockState s = level.getBlockState(at);
        if (off(level) || s.is(SAFE)) return false;
        SwarmLevel swarm = FactoryLevel.get(level).swarm;
        if (s.getBlock() instanceof MachineBlock) {
            if (machinesToo(level) && may(level, p, at)) swarm.shootMachine(at, damage);
            return false;
        }
        if (s.getBlock() instanceof TntBlock) {
            light(level, p, at, s);
            return false;
        }
        if (spared(level, s) || !may(level, p, at)) return false;
        boolean shatters = s.is(SHATTERS);
        if (!shatters && !(s.is(WEARS) && swarm.wear(at, s, damage)) || !mayBreak(level, p, at, s)) return false;
        level.destroyBlock(at, true, p);
        swarm.changed(at);
        return shatters;
    }

    private static void light(ServerLevel level, Player p, BlockPos at, BlockState tnt) {
        if (!mayBreak(level, p, at, tnt)) return;
        tnt.onCaughtFire(level, at, null, p);
        turn(level, at, Blocks.AIR.defaultBlockState());
    }

    // ---- Flames ----

    /**
     * Sets fire to what a flame meets.
     *
     * @param far how far the flame gets, in blocks
     */
    static void burn(ServerLevel level, Player p, Vec3 from, Vec3 dir, double far, BlockHitResult hit, int damage) {
        if (off(level)) return;
        RandomSource r = p.getRandom();
        // The flame goes through grass and flowers, but not without a trace.
        BlockPos passes = BlockPos.containing(from.add(dir.scale(1 + r.nextDouble() * Math.max(0, far - 1))));
        BlockState plant = level.getBlockState(passes);
        if (plant.getCollisionShape(level, passes).isEmpty() && plant.isFlammable(level, passes, Direction.UP) && mayBreak(level, p, passes, plant)) ignite(level, p, passes, Direction.UP);
        if (hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos at = hit.getBlockPos();
        BlockState s = level.getBlockState(at);
        Direction face = hit.getDirection();
        if (!s.getFluidState().isEmpty() || !may(level, p, at)) return;
        if (s.getBlock() instanceof MachineBlock && machinesToo(level) && !s.is(SAFE)) FactoryLevel.get(level).swarm.shootMachine(at, damage);
        if (s.getBlock() instanceof TntBlock) {
            light(level, p, at, s);
            return;
        }
        if (s.is(MELTS)) {
            if (r.nextInt(MELT) != 0 || !mayBreak(level, p, at, s)) return;
            turn(level, at, s.getBlock() instanceof IceBlock && !level.dimensionType().ultraWarm() ? IceBlock.meltsInto() : Blocks.AIR.defaultBlockState());
            level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3F, 1.8F);
            return;
        }
        if (CampfireBlock.canLight(s) || CandleBlock.canLight(s) || CandleCakeBlock.canLight(s)) {
            level.setBlockAndUpdate(at, s.setValue(BlockStateProperties.LIT, true));
            return;
        }
        int burns = s.getFlammability(level, at, face);
        if (burns > 0 && !spared(level, s) && r.nextInt(BURN) < burns + HEAT && mayBreak(level, p, at, s)) {
            s.onCaughtFire(level, at, face, p);
            ignite(level, p, at, face);
        } else if (burns > 0 || r.nextInt(MELT) == 0) {
            BlockPos before = at.relative(face);
            BlockState there = level.getBlockState(before);
            if (there.isAir() || there.canBeReplaced() && there.isFlammable(level, before, face)) ignite(level, p, before, face);
        }
    }

    /** Fire in the place of a block, or nothing where fire cannot stay. */
    private static void ignite(ServerLevel level, Player p, BlockPos at, Direction face) {
        // Without this rule a fire never goes out.
        boolean stays = level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
        BlockState old = level.getBlockState(at), fire = BaseFireBlock.getState(level, at);
        BlockSnapshot before = BlockSnapshot.create(level.dimension(), level, at);
        if (!old.isAir()) turn(level, at, Blocks.AIR.defaultBlockState());
        if (stays && fire.canSurvive(level, at) && may(level, p, at) && !EventHooks.onBlockPlace(p, before, face)) level.setBlockAndUpdate(at, fire);
    }

    /** Puts out all fires around a place. This works everywhere, because it helps. */
    static void douse(ServerLevel level, Vec3 at, double radius) {
        BlockPos middle = BlockPos.containing(at);
        int r = (int) Math.ceil(radius);
        boolean any = false;
        for (BlockPos b : BlockPos.betweenClosed(middle.offset(-r, -r, -r), middle.offset(r, r, r))) {
            if (Vec3.atCenterOf(b).distanceToSqr(at) > radius * radius || !level.getBlockState(b).is(BlockTags.FIRE)) continue;
            level.removeBlock(b, false);
            any = true;
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), Entity::isOnFire)) e.clearFire();
        if (any) level.playSound(null, middle, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
    }

    // ---- Explosions ----

    /** Tears a hole. Creatures are hurt elsewhere, by the numbers of the weapon. */
    static void crater(ServerLevel level, Entity direct, LivingEntity by, Vec3 at, double power, int damage) {
        if (off(level) || power <= 0 || by instanceof Player p && !p.mayBuild()) return;
        boolean machines = machinesToo(level);
        Set<BlockPos> hit = new HashSet<>();
        Explosion e = new Explosion(level, direct, Shots.source(level, Shots.BLAST, direct, by), new ExplosionDamageCalculator() {
            /** Asked for every block that the explosion gets to. Our machines have health of their own, so getting there is enough. */
            @Override
            public Optional<Float> getBlockExplosionResistance(Explosion e, BlockGetter in, BlockPos pos, BlockState s, FluidState fluid) {
                if (machines && s.getBlock() instanceof MachineBlock) hit.add(pos);
                return super.getBlockExplosionResistance(e, in, pos, s, fluid);
            }

            @Override
            public boolean shouldBlockExplode(Explosion e, BlockGetter in, BlockPos pos, BlockState s, float left) {
                return !(s.getBlock() instanceof MachineBlock) && !spared(level, s);
            }

            @Override
            public boolean shouldDamageEntity(Explosion e, Entity entity) {
                return entity instanceof HangingEntity || entity instanceof Boat;
            }

            @Override
            public float getKnockbackMultiplier(Entity entity) {
                return 0;
            }
        }, at.x, at.y, at.z, (float) power, false, Explosion.BlockInteraction.DESTROY_WITH_DECAY, ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, SoundEvents.GENERIC_EXPLODE);
        if (EventHooks.onExplosionStart(level, e)) return;
        e.explode();
        e.getToBlow().removeIf(b -> level.getBlockState(b).isAir() || by instanceof Player p && !level.mayInteract(p, b));
        List<BlockPos> gone = new ArrayList<>(e.getToBlow());
        for (int i = 0; i < DEBRIS && !gone.isEmpty(); i++) {
            BlockPos b = gone.get(level.random.nextInt(gone.size()));
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(b)), b.getX() + 0.5, b.getY() + 1, b.getZ() + 0.5, 12, 0.4, 0.3, 0.4, 0.3);
        }
        e.finalizeExplosion(false);
        SwarmLevel swarm = FactoryLevel.get(level).swarm;
        gone.forEach(swarm::changed);
        if (by instanceof Player p) hit.removeIf(b -> !level.mayInteract(p, b));
        swarm.blastMachines(hit, damage);
    }

    // ---- Poison ----

    /** Kills plants at a few random places of a cloud. What was green becomes bare earth. */
    static void wither(ServerLevel level, LivingEntity by, Vec3 at, double radius, double height, int places) {
        if (off(level)) return;
        RandomSource r = level.random;
        for (int i = 0; i < places; i++) {
            double angle = r.nextDouble() * Math.PI * 2, far = Math.sqrt(r.nextDouble()) * radius;
            BlockPos b = BlockPos.containing(at.x + Math.cos(angle) * far, at.y - 1.5 + r.nextDouble() * (height + 1.5), at.z + Math.sin(angle) * far);
            BlockState s = level.getBlockState(b);
            if (!s.is(DIES) || by instanceof Player p && !mayBreak(level, p, b, s)) continue;
            BlockState dead = Blocks.DEAD_BUSH.defaultBlockState();
            if (s.is(Blocks.GRASS_BLOCK)) dead = Blocks.DIRT.defaultBlockState();
            else if (s.is(BlockTags.LEAVES) || r.nextInt(5) != 0 || !dead.canSurvive(level, b)) dead = s.getFluidState().createLegacyBlock();
            turn(level, b, dead);
        }
    }
}
