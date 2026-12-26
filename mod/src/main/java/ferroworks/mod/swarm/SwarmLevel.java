package ferroworks.mod.swarm;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.node.Node;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.Turret;
import net.minecraft.core.particles.ParticleTypes;
import ferroworks.core.swarm.Cell;
import ferroworks.core.swarm.Hive;
import ferroworks.core.swarm.Species;
import ferroworks.core.swarm.Terrain;
import ferroworks.core.swarm.Worm;
import ferroworks.mod.Compass;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Guide;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.net.Packets;
import ferroworks.mod.worldgen.DepositMap;
import ferroworks.mod.worldgen.WorldRules;
import ferroworks.mod.worldgen.WildLand;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Pollution, nests, enemies and what turrets shoot at, for one dimension. */
public final class SwarmLevel implements Factory.Foes, Hive.World {
    /** Blocks besides machines that enemies break when they are in the way. */
    public static final TagKey<Block> BREAKS = TagKey.create(Registries.BLOCK, Ferroworks.id("enemies_break"));
    /** Ground on which a nest may grow. */
    private static final TagKey<Block> NEST_GROUND = TagKey.create(Registries.BLOCK, Ferroworks.id("nest_ground"));
    public static final ResourceKey<DamageType> BULLET = ResourceKey.create(Registries.DAMAGE_TYPE, Ferroworks.id("bullet"));
    /** Whether nests appear in new land, and whether they send groups to factories. */
    public static final GameRules.Key<GameRules.BooleanValue> NESTS = GameRules.register("ferroworksNests", GameRules.Category.SPAWNING, GameRules.BooleanValue.create(true));
    public static final GameRules.Key<GameRules.BooleanValue> ATTACKS = GameRules.register("ferroworksAttacks", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));

    /** Decided at once about squares of this many chunks. */
    private static final int REGION = 8;
    /** Nests do not appear this close to machines, in cells, or where players have spent this many ticks. */
    private static final int KEEP_AWAY = 5, LIVED_IN = 12_000;
    /** Enemies of groups that walk around at once. The others wait for their turn. */
    private static final int MOST = 200, PER_SECOND = 12;
    /** Blocks from the target at which a group turns into real enemies. */
    private static final int APPEAR = 72;
    private static final int GUARDS = 7, CROWD = 6, GUARD_RANGE = 64;
    private static final int WATCH = 8;
    /** Blocks from the start, beyond the land without nests, at which worms are as strong as they get. */
    private static final int WORM_COUNTRY = 5000;
    private static final int ALARM = 1200;
    private static final int NEST_EXPERIENCE = 30;
    private static final ResourceKey<LootTable> NEST_LOOT = ResourceKey.create(Registries.LOOT_TABLE, Ferroworks.id("gameplay/nest"));

    /** Damage to a block, for as long as clients show the cracks. */
    private record Wear(BlockState of, int sum, long at) {
        private static final int SHOWN = 400;

        boolean old(long now) {
            return now - at > SHOWN || now < at;
        }
    }

    public final Hive hive;
    private final ServerLevel level;
    private final FactoryLevel home;
    private final Factory factory;
    private final Map<Long, Ground> grounds = new HashMap<>();
    /** Damage to blocks that are not machines. Forgotten when the game stops. */
    private final Map<Long, Wear> worn = new HashMap<>();
    /** Set while nests are built to follow the records. */
    private boolean quiet;
    private long alarm = -ALARM, warning = -ALARM;

    // For turrets.
    private List<LivingEntity> enemies = List.of();
    private long enemiesAt = -1;
    private final Map<Turret, Packets.Aims.Info> aims = new HashMap<>();

    /** Makes the game rules known. They have to exist before any world is loaded. */
    public static void init() {}

    public SwarmLevel(ServerLevel level, FactoryLevel home, Factory factory) {
        this.level = level;
        this.home = home;
        this.factory = factory;
        hive = new Hive(factory.pollution, this);
        factory.pollution.ground = this::absorbs;
        factory.foes = this;
        level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, (tag, registries) -> new Data().read(tag)), "ferroworks_swarm");
        // Only now, because loading goes through the same calls.
        factory.pollution.reached = c -> explore(Math.floorDiv(Cell.x(c) * 2, REGION), Math.floorDiv(Cell.z(c) * 2, REGION));
    }

    private final class Data extends SavedData {
        Data read(CompoundTag tag) {
            try {
                hive.load(new DataInputStream(new ByteArrayInputStream(tag.getByteArray("data"))));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return this;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try {
                hive.save(new DataOutputStream(bytes));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            tag.putByteArray("data", bytes.toByteArray());
            return tag;
        }

        /** Something changes every second. */
        @Override
        public boolean isDirty() {
            return true;
        }
    }

    // ---- The land ----

    private Holder<Biome> biome(int x, int z) {
        return level.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(100), QuartPos.fromBlock(z));
    }

    /** Works for land that does not exist yet, because it only asks for biomes. */
    private int absorbs(long cell) {
        int sum = 0;
        for (int i = 0; i < 4; i++) {
            Holder<Biome> b = biome((Cell.x(cell) << Cell.SHIFT) + 8 + (i & 1) * 16, (Cell.z(cell) << Cell.SHIFT) + 8 + (i >> 1) * 16);
            if (b.is(BiomeTags.IS_FOREST) || b.is(BiomeTags.IS_TAIGA) || b.is(BiomeTags.IS_JUNGLE)) sum += 12_000;
            else if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER)) sum += 1_500;
            else if (b.is(WildLand.RUST_FLATS)) sum += 100;
            else if (b.is(BiomeTags.HAS_DESERT_PYRAMID) || b.is(BiomeTags.IS_BADLANDS)) sum += 900;
            else sum += 1_100;
        }
        return sum / 4;
    }

    @Override
    public boolean land(long cell) {
        return !biome(Cell.middle(Cell.x(cell)), Cell.middle(Cell.z(cell))).is(BiomeTags.IS_OCEAN);
    }

    /** Nothing is destroyed while nobody is around. */
    @Override
    public boolean watched(long cell) {
        BlockPos middle = new BlockPos(Cell.middle(Cell.x(cell)), 0, Cell.middle(Cell.z(cell)));
        return level.isPositionEntityTicking(middle) && level.players().stream()
                .anyMatch(p -> !p.isSpectator() && Cell.distance(Cell.at(p.getBlockX(), p.getBlockZ()), cell) <= WATCH);
    }

    @Override
    public boolean free(long cell) {
        int x = Cell.middle(Cell.x(cell)), z = Cell.middle(Cell.z(cell));
        return !nearStart(x, z) && factory.nodes().stream().noneMatch(n -> Cell.distance(Cell.at(n.pos), cell) <= KEEP_AWAY);
    }

    private boolean nearStart(int x, int z) {
        BlockPos a = DepositMap.of(level).centre(), b = level.getSharedSpawnPos();
        int safe = WorldRules.safe(level.getGameRules());
        return Math.hypot(x - a.getX(), z - a.getZ()) < safe || Math.hypot(x - b.getX(), z - b.getZ()) < safe;
    }

    private boolean peaceful() {
        return level.getDifficulty() == Difficulty.PEACEFUL;
    }

    /** Decides about the nests in one square, once. The further from the start, the more there are. */
    private void explore(int rx, int rz) {
        if (level.dimension() != Level.OVERWORLD || peaceful() || !level.getGameRules().getBoolean(NESTS)) return;
        if (!hive.seen.add(Pos.of(rx, 0, rz))) return;
        BlockPos start = DepositMap.of(level).centre();
        int size = REGION * 16;
        double far = Math.hypot(rx * size + size / 2.0 - start.getX(), rz * size + size / 2.0 - start.getZ());
        Random r = new Random(DepositMap.hash(level.getSeed(), rx, rz, 77));
        if (r.nextDouble() > WorldRules.nests(level.getGameRules()) * Math.min(0.65, 0.2 + (far - WorldRules.safe(level.getGameRules())) / 3000)) return;
        int count = 2 + r.nextInt((int) Math.min(13, 1 + far / 250));
        int cx = 2 + r.nextInt(REGION - 4), cz = 2 + r.nextInt(REGION - 4);
        for (int i = 0; i < count; i++) {
            // One per chunk at most, close to the middle of the group.
            int chunkX = rx * REGION + Math.clamp(cx + r.nextInt(5) - 2, 0, REGION - 1), chunkZ = rz * REGION + Math.clamp(cz + r.nextInt(5) - 2, 0, REGION - 1);
            int x = chunkX * 16 + 4 + r.nextInt(8), z = chunkZ * 16 + 4 + r.nextInt(8);
            long cell = Cell.at(x, z);
            if (nearStart(x, z) || !land(cell) || !free(cell)) continue;
            if (hive.nestsIn(cell).stream().anyMatch(n -> n.x >> 4 == chunkX && n.z >> 4 == chunkZ)) continue;
            hive.found(x, z);
            build(level.getChunkSource().getChunkNow(chunkX, chunkZ));
        }
    }

    /** Compares the nests in a freshly loaded chunk with the records. */
    public void check(LevelChunk chunk) {
        explore(Math.floorDiv(chunk.getPos().x, REGION), Math.floorDiv(chunk.getPos().z, REGION));
        build(chunk);
    }

    private void build(LevelChunk chunk) {
        if (chunk == null) return;
        ChunkPos c = chunk.getPos();
        for (Hive.Nest n : List.copyOf(hive.nestsIn(Cell.at(c.getMinBlockX(), c.getMinBlockZ())))) {
            if (n.x >> 4 != c.x || n.z >> 4 != c.z) continue;
            if (n.y == Hive.NO_HEIGHT) {
                if (peaceful()) continue;
                if (chunk.getInhabitedTime() > LIVED_IN || !raise(n)) hive.remove(n, false);
            } else if (!level.getBlockState(new BlockPos(n.x, n.y, n.z)).is(Content.NEST)) {
                hive.remove(n, false);
            }
        }
    }

    /** Builds the mound of a nest. Returns false when this is no place for one. */
    private boolean raise(Hive.Nest n) {
        int[] tops = new int[25];
        int middle = ground(n.x, n.z);
        for (int i = 0; i < 25; i++) {
            tops[i] = ground(n.x + i % 5 - 2, n.z + i / 5 - 2);
            if (tops[i] == Hive.NO_HEIGHT || Math.abs(tops[i] - middle) > 3) return false;
        }
        quiet = true;
        try {
            BlockState crust = Content.NEST_CRUST.get().defaultBlockState();
            for (int i = 0; i < 25; i++) {
                int dx = i % 5 - 2, dz = i / 5 - 2, away = Math.abs(dx) + Math.abs(dz);
                if (away == 4) continue;
                int height = away == 0 ? 1 : away <= 2 && (dx == 0 || dz == 0 || (dx + dz & 2) == 0) ? 1 : 0;
                for (int y = tops[i]; y <= middle + height || y == tops[i]; y++) level.setBlockAndUpdate(new BlockPos(n.x + dx, y, n.z + dz), crust);
            }
            n.y = middle + 2;
            level.setBlockAndUpdate(new BlockPos(n.x, n.y, n.z), Content.NEST.get().defaultBlockState());
        } finally {
            quiet = false;
        }
        return true;
    }

    /** Height of the natural ground, or NO_HEIGHT where something else is. */
    private int ground(int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i < 24 && level.getBlockState(p).is(BlockTags.LOGS); i++) p.move(0, -1, 0);
        return level.getBlockState(p).is(NEST_GROUND) ? p.getY() : Hive.NO_HEIGHT;
    }

    private Hive.Nest nestAt(BlockPos p) {
        for (Hive.Nest n : hive.nestsIn(Cell.at(p.getX(), p.getZ()))) if (n.x == p.getX() && n.y == p.getY() && n.z == p.getZ()) return n;
        return null;
    }

    void nestPlaced(BlockPos p) {
        if (quiet || nestAt(p) != null) return;
        Hive.Nest n = hive.found(p.getX(), p.getZ());
        n.y = p.getY();
        // One that somebody has put down stays alone.
        n.worms = true;
    }

    void nestGone(BlockPos p) {
        Hive.Nest n = nestAt(p);
        if (quiet || n == null) return;
        hive.remove(n, true);
        reward(p);
    }

    /** What a dead nest leaves behind. */
    private void reward(BlockPos p) {
        Guide.NEST.reach(level, p, FactoryLevel.NEAR);
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) return;
        Vec3 at = Vec3.atCenterOf(p);
        ExperienceOrb.award(level, at, NEST_EXPERIENCE);
        LootParams with = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at).create(LootContextParamSets.CHEST);
        for (ItemStack s : level.getServer().reloadableRegistries().getLootTable(NEST_LOOT).getRandomItems(with)) Block.popResource(level, p, s);
    }

    // ---- Every tick ----

    public void tick() {
        long time = factory.time();
        if (time % 20 == 0) second();
        grounds.values().removeIf(g -> time - g.lastUsed > 200);
        for (Ground g : grounds.values()) g.tick(time);
        if (time % 3 == 0 && !aims.isEmpty()) {
            Map<Long, List<Packets.Aims.Info>> byChunk = new HashMap<>();
            aims.forEach((t, a) -> byChunk.computeIfAbsent(ChunkPos.asLong(BlockPos.of(t.pos)), k -> new ArrayList<>()).add(a));
            byChunk.forEach((c, list) -> PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(c), new Packets.Aims(list)));
            aims.clear();
        }
    }

    private void second() {
        boolean attacks = !peaceful() && level.getGameRules().getBoolean(ATTACKS);
        hive.second(!level.players().isEmpty(), attacks);
        if (peaceful()) {
            // They are gone, but come back with the others.
            for (Hive.Nest n : hive.nests()) n.worms = false;
            return;
        }
        if (level.players().isEmpty()) return;
        for (Hive.Nest n : List.copyOf(hive.nests())) {
            if (n.y == Hive.NO_HEIGHT) continue;
            if (!n.worms) worms(n);
            guard(n);
        }
        for (Hive.Group g : List.copyOf(hive.groups())) lead(g);
    }

    /** Gives a nest its worms, once. The further from the start and the more evolved the enemies, the stronger they are. */
    private void worms(Hive.Nest n) {
        if (!level.isPositionEntityTicking(new BlockPos(n.x, 0, n.z))) return;
        n.worms = true;
        BlockPos start = DepositMap.of(level).centre();
        double far = (Math.hypot(n.x - start.getX(), n.z - start.getZ()) - WorldRules.safe(level.getGameRules())) / WORM_COUNTRY;
        double danger = Math.min(1, Math.max(far, hive.evolution()));
        int count = level.random.nextInt(danger < 0.3 ? 2 : 3) - level.getEntitiesOfClass(WormMob.class, new AABB(new BlockPos(n.x, n.y, n.z)).inflate(10)).size();
        for (int i = 0; i < 16 && count > 0; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2, away = 5 + level.random.nextDouble() * 4;
            int x = n.x + (int) Math.round(Math.cos(angle) * away), z = n.z + (int) Math.round(Math.sin(angle) * away);
            if (!level.isPositionEntityTicking(new BlockPos(x, 0, z))) continue;
            int y = ground(x, z);
            if (y == Hive.NO_HEIGHT || Math.abs(y - n.y) > 5) continue;
            WormMob w = Content.WORMS.get(Worm.pick(danger, level.random::nextLong)).get().create(level);
            w.moveTo(x + 0.5, y + 1, z + 0.5, level.random.nextFloat() * 360, 0);
            if (!level.noCollision(w)) continue;
            level.addFreshEntity(w);
            count--;
        }
    }

    private void guard(Hive.Nest n) {
        if (n.cooldown > 0) n.cooldown -= 20;
        if (n.cooldown > 0 || n.guards >= GUARDS || !level.isPositionEntityTicking(new BlockPos(n.x, 0, n.z))) return;
        Vec3 at = new Vec3(n.x + 0.5, n.y, n.z + 0.5);
        if (level.getNearestPlayer(at.x, at.y, at.z, GUARD_RANGE, false) == null) return;
        if (level.getEntitiesOfClass(Skitter.class, new AABB(at, at).inflate(8)).size() >= CROWD) return;
        for (int i = 0; i < 8; i++) {
            int x = n.x + level.random.nextInt(9) - 4, z = n.z + level.random.nextInt(9) - 4;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - n.y) > 4) continue;
            Skitter s = spawn(Species.pick(hive.evolution(), level.random::nextLong), x, y, z);
            if (s == null) continue;
            s.livesAt(this, n);
            level.addFreshEntity(s);
            // From six seconds down to two and a half.
            n.cooldown = (int) (120 - 70 * hive.evolution());
            return;
        }
    }

    /** Makes one that is not yet in the world, or returns null when it does not fit. */
    private Skitter spawn(Species species, int x, int y, int z) {
        Skitter s = Content.SKITTERS.get(species).get().create(level);
        s.moveTo(x + 0.5, y, z + 0.5, level.random.nextFloat() * 360, 0);
        return level.noCollision(s) ? s : null;
    }

    private void lead(Hive.Group g) {
        if (java.util.Arrays.stream(g.waiting).sum() == 0 || !watched(g.target)) return;
        double d = Math.hypot(g.x - Cell.middle(Cell.x(g.target)), g.z - Cell.middle(Cell.z(g.target)));
        if (d > APPEAR || !level.isPositionEntityTicking(new BlockPos(g.x, 0, g.z))) {
            hive.walk(g);
            return;
        }
        Ground ground = ground(g.target);
        if (!ground.ready()) return;
        if (ground.goals.length == 0) {
            hive.disband(g);
            return;
        }
        int walking = hive.groups().stream().mapToInt(o -> java.util.Arrays.stream(o.out).sum()).sum();
        boolean any = false;
        for (int i = 0; i < PER_SECOND * 3 && walking < MOST; i++) {
            int x = g.x + level.random.nextInt(13) - 6, z = g.z + level.random.nextInt(13) - 6;
            if (!ground.field.reachable(x, z) || ground.floor(x, z) == Terrain.NO_GROUND || ground.obstacle(x, z) > 0) continue;
            Species next = g.release();
            if (next == null) return;
            Skitter s = spawn(next, x, ground.floor(x, z) + 1, z);
            if (s == null) {
                g.back(next, false);
                continue;
            }
            s.joins(this, g);
            level.addFreshEntity(s);
            if (!any) warn(g);
            any = true;
            walking++;
            if (i >= PER_SECOND) break;
        }
        // No room here, so they come out a little further on.
        if (!any && walking < MOST) {
            if (d > 24) hive.walk(g);
            else hive.disband(g);
        }
    }

    Ground ground(long target) {
        Ground g = grounds.computeIfAbsent(target, t -> new Ground(level, factory, Cell.middle(Cell.x(t)), Cell.middle(Cell.z(t))));
        g.lastUsed = factory.time();
        return g;
    }

    // ---- Damage ----

    /** An enemy bites into a machine or another block. */
    void bite(BlockPos p, int damage) {
        BlockState s = level.getBlockState(p);
        Node n = factory.at(p.asLong());
        boolean gone;
        if (n != null) {
            gone = home.hurt(n, damage);
            alarm(p);
        } else if (Ground.breakable(level, p, s)) {
            gone = wear(p, s, damage);
            if (gone) level.destroyBlock(p, true);
        } else {
            gone = true;
        }
        if (!gone) level.playSound(null, p, s.getSoundType(level, p, null).getHitSound(), SoundSource.HOSTILE, 0.7F, 0.8F);
        if (gone) changed(p);
    }

    /** Damages a block that is not a machine, and shows it. Returns true when it has had enough. */
    public boolean wear(BlockPos p, BlockState s, int damage) {
        long now = level.getGameTime();
        if (worn.size() > 500) worn.values().removeIf(w -> w.old(now));
        Wear before = worn.get(p.asLong());
        int health = Ground.blockHealth(level, p, s), sum = damage + (before == null || before.old(now) || !before.of.is(s.getBlock()) ? 0 : before.sum);
        boolean gone = sum >= health;
        level.destroyBlockProgress(crack(p), p, gone ? -1 : sum * 10 / health);
        if (gone) worn.remove(p.asLong());
        else worn.put(p.asLong(), new Wear(s, sum, now));
        return gone;
    }

    /** Enemies find their way anew after a block is gone. */
    public void changed(BlockPos p) {
        for (Ground g : grounds.values()) g.changed(p.getX(), p.getZ());
    }

    /** The number under which clients keep the cracks of a block. No player or animal has a negative one. */
    public static int crack(BlockPos p) {
        return p.hashCode() | Integer.MIN_VALUE;
    }

    /** Tells from where a group comes, before it reaches the factory. */
    private void warn(Hive.Group g) {
        if (factory.time() - warning < ALARM) return;
        warning = factory.time();
        Component from = Compass.towards(g.x - Cell.middle(Cell.x(g.target)), g.z - Cell.middle(Cell.z(g.target)));
        for (ServerPlayer player : level.players()) player.sendSystemMessage(Component.translatable("message.ferroworks.warning", from).withStyle(ChatFormatting.GOLD));
    }

    private void alarm(BlockPos p) {
        if (factory.time() - alarm < ALARM) return;
        alarm = factory.time();
        Component what = level.getBlockState(p).getBlock().getName();
        for (ServerPlayer player : level.players()) {
            int away = (int) Math.sqrt(player.blockPosition().distSqr(p));
            player.sendSystemMessage((away < 12 ? Component.translatable("message.ferroworks.attack.here", what)
                    : Component.translatable("message.ferroworks.attack", what, away, Compass.towards(player.blockPosition(), p), p.getX(), p.getY(), p.getZ())).withStyle(ChatFormatting.RED));
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 1, 0.7F);
        }
    }

    // ---- Turrets ----

    /** Turrets shoot over machines and walls, but not through anything else. */
    private boolean sees(Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()) {
            @Override
            public VoxelShape getBlockShape(BlockState s, BlockGetter l, BlockPos p) {
                return s.getBlock() instanceof MachineBlock || s.is(Content.NEST) || s.is(Content.NEST_CRUST) ? Shapes.empty() : super.getBlockShape(s, l, p);
            }
        }).getType() == HitResult.Type.MISS;
    }

    private static Vec3 muzzle(long pos) {
        return new Vec3(Pos.x(pos) + 0.5, Pos.y(pos) + 0.8, Pos.z(pos) + 0.5);
    }

    /** The nearest building in sight that spitters or worms may spit at, or null. */
    BlockPos prey(Vec3 from, int range, boolean turretsOnly) {
        List<Vec3> near = new ArrayList<>();
        for (Node n : turretsOnly ? factory.turrets() : factory.nodes()) {
            Vec3 at = Vec3.atCenterOf(BlockPos.of(n.pos));
            if (at.distanceToSqr(from) <= range * range) near.add(at);
        }
        near.sort(Comparator.comparingDouble(at -> at.distanceToSqr(from)));
        for (int i = 0; i < Math.min(6, near.size()); i++) if (sees(from, near.get(i))) return BlockPos.containing(near.get(i));
        return null;
    }

    public static boolean hostile(Entity e) {
        return e instanceof Enemy && !(e instanceof NeutralMob);
    }

    @Override
    public int find(long pos, int range) {
        long time = factory.time();
        if (time - enemiesAt >= 5 || time < enemiesAt) {
            enemiesAt = time;
            enemies = new ArrayList<>();
            for (Entity e : level.getAllEntities()) if (e instanceof LivingEntity l && l.isAlive() && hostile(e)) enemies.add(l);
        }
        Vec3 from = muzzle(pos);
        double reach = range * range;
        List<LivingEntity> near = new ArrayList<>();
        for (LivingEntity e : enemies) if (e.isAlive() && e.distanceToSqr(from) <= reach) near.add(e);
        near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
        for (int i = 0; i < Math.min(6, near.size()); i++) if (sees(from, near.get(i).getBoundingBox().getCenter())) return near.get(i).getId();
        long cell = Cell.at(pos);
        for (int i = 0; i < 9; i++) {
            for (Hive.Nest n : hive.nestsIn(Cell.of(Cell.x(cell) + i % 3 - 1, Cell.z(cell) + i / 3 - 1))) {
                if (n.y != Hive.NO_HEIGHT && valid(-(int) n.id, pos, range)) return -(int) n.id;
            }
        }
        return 0;
    }

    /** The place to aim at, or null when the enemy is dead or not loaded. */
    private Vec3 place(int foe) {
        if (foe > 0) return level.getEntity(foe) instanceof LivingEntity e && e.isAlive() ? e.getBoundingBox().getCenter() : null;
        Hive.Nest n = hive.nest(-foe);
        return n == null || !level.isLoaded(new BlockPos(n.x, n.y, n.z)) ? null : new Vec3(n.x + 0.5, n.y + 0.5, n.z + 0.5);
    }

    @Override
    public boolean valid(int foe, long pos, int range) {
        Vec3 from = muzzle(pos), to = place(foe);
        return to != null && to.distanceToSqr(from) <= (range + 1) * (range + 1) && sees(from, to);
    }

    @Override
    public void hit(int foe, int damage, Turret by) {
        Vec3 to = place(foe);
        if (to == null) {
            by.lost();
            return;
        }
        aims.put(by, new Packets.Aims.Info(by.id, Math.max(foe, 0), to));
        if (by instanceof FlameTurret flame) {
            spray(flame, to, damage);
            return;
        }
        if (by instanceof LaserTurret laser) {
            // The beam hums now and then, not on every tick, and sparks fly where it hits.
            if (laser.shots() % 20 == 1) {
                level.playSound(null, BlockPos.of(by.pos), SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.5F, 1.8F);
            }
            if (laser.shots() % 4 == 0) level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 2, 0.12, 0.12, 0.12, 0.05);
        } else if (by.rounds() % 2 == 0) {
            level.playSound(null, BlockPos.of(by.pos), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 0.5F, 1.7F);
        }
        if (foe > 0) {
            LivingEntity e = (LivingEntity) level.getEntity(foe);
            e.invulnerableTime = 0;
            Vec3 speed = e.getDeltaMovement();
            e.hurt(new DamageSource(level.registryAccess().holderOrThrow(BULLET)), (float) damage / Species.POINTS);
            e.setDeltaMovement(speed);
            if (!e.isAlive()) by.lost();
        } else {
            if (hurt(hive.nest(-foe), damage)) by.lost();
        }
    }


    /** How wide the cone of a flamethrower turret is, as the cosine of half its angle: about 25 degrees to each side. */
    private static final double CONE = Math.cos(Math.toRadians(25));

    /**
     * Burns every enemy and nest in the cone towards the target, and sets enemies on fire. Blocks are never set on fire
     * or broken, so a flamethrower turret cannot burn down the factory.
     */
    private void spray(FlameTurret by, Vec3 to, int damage) {
        Vec3 from = muzzle(by.pos);
        Vec3 axis = to.subtract(from);
        double length = axis.length();
        if (length < 1E-3) return;
        axis = axis.scale(1 / length);
        BlockPos at = BlockPos.of(by.pos);
        // The stream roars while it burns; the flames themselves are drawn and spawned on the clients.
        if (by.rounds() % 16 == 1) level.playSound(null, at, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.7F, 0.8F);
        double reach = by.proto.reach() + 1;
        boolean lost = false;
        for (LivingEntity e : List.copyOf(enemies)) {
            if (!e.isAlive() || !inCone(from, axis, e.getBoundingBox().getCenter(), reach)) continue;
            e.invulnerableTime = 0;
            Vec3 speed = e.getDeltaMovement();
            e.hurt(new DamageSource(level.registryAccess().holderOrThrow(ferroworks.mod.combat.Shots.FLAME)), (float) damage / Species.POINTS);
            e.setDeltaMovement(speed);
            e.igniteForSeconds(5);
            if (!e.isAlive() && e.getBoundingBox().getCenter().distanceToSqr(to) < 1) lost = true;
        }
        long cell = Cell.at(by.pos);
        for (int i = 0; i < 9; i++) {
            for (Hive.Nest n : List.copyOf(hive.nestsIn(Cell.of(Cell.x(cell) + i % 3 - 1, Cell.z(cell) + i / 3 - 1)))) {
                Vec3 p = new Vec3(n.x + 0.5, n.y + 0.5, n.z + 0.5);
                if (n.y == Hive.NO_HEIGHT || !level.isLoaded(BlockPos.containing(p)) || !inCone(from, axis, p, reach)) continue;
                if (hurt(n, damage)) lost = true;
            }
        }
        if (lost) by.lost();
    }

    private boolean inCone(Vec3 from, Vec3 axis, Vec3 p, double reach) {
        Vec3 way = p.subtract(from);
        double d = way.length();
        if (d > reach) return false;
        if (d > 1.5 && way.scale(1 / d).dot(axis) < CONE) return false;
        return sees(from, p);
    }

    /** Returns true when the nest is destroyed. */
    private boolean hurt(Hive.Nest n, int damage) {
        n.health -= damage;
        BlockPos p = new BlockPos(n.x, n.y, n.z);
        level.destroyBlockProgress(crack(p), p, n.health <= 0 ? -1 : 9 - n.health * 9 / Hive.NEST_HEALTH);
        if (n.health > 0) return false;
        level.destroyBlock(p, false);
        return true;
    }

    // ---- Weapons of players ----

    /** Damages the machine in this block, if there is one. */
    public void shootMachine(BlockPos p, int damage) {
        Node n = factory.at(p.asLong());
        if (n != null && home.hurt(n, damage)) changed(p);
    }

    /** One explosion that reaches all of these blocks. A machine that takes up many of them is hurt only once. */
    public void blastMachines(Collection<BlockPos> blocks, int damage) {
        Map<Node, BlockPos> hit = new LinkedHashMap<>();
        for (BlockPos p : blocks) {
            Node n = factory.whole(factory.at(p.asLong()));
            if (n != null) hit.putIfAbsent(n, p);
        }
        hit.forEach((n, p) -> {
            if (factory.at(n.pos) == n && home.hurt(n, damage)) changed(p);
        });
    }

    /** Hurts the nest in this block, if there is one, and makes everything that lives around it angry. */
    public void shootNest(BlockPos p, int damage, LivingEntity by) {
        Hive.Nest n = nestAt(p);
        if (n == null) return;
        hurt(n, damage);
        if (by == null || !by.canBeSeenAsEnemy()) return;
        for (Skitter s : level.getEntitiesOfClass(Skitter.class, new AABB(p).inflate(12))) if (!s.marches() && s.getTarget() == null) s.setTarget(by);
    }

    /** The nearest nest that can be seen from here, or null. */
    public BlockPos nestNear(Vec3 from, double range) {
        long cell = Cell.at((int) Math.floor(from.x), (int) Math.floor(from.z));
        BlockPos best = null;
        double least = range * range;
        for (int i = 0; i < 9; i++) {
            for (Hive.Nest n : hive.nestsIn(Cell.of(Cell.x(cell) + i % 3 - 1, Cell.z(cell) + i / 3 - 1))) {
                BlockPos p = new BlockPos(n.x, n.y, n.z);
                double far = n.y == Hive.NO_HEIGHT || !level.isLoaded(p) ? least : Vec3.atCenterOf(p).distanceToSqr(from);
                if (far >= least || !sees(from, Vec3.atCenterOf(p))) continue;
                least = far;
                best = p;
            }
        }
        return best;
    }

    /** Hurts all nests in reach of an explosion. */
    public void blastNests(Vec3 at, double radius, int damage, LivingEntity by) {
        long cell = Cell.at((int) Math.floor(at.x), (int) Math.floor(at.z));
        for (int i = 0; i < 9; i++) {
            for (Hive.Nest n : List.copyOf(hive.nestsIn(Cell.of(Cell.x(cell) + i % 3 - 1, Cell.z(cell) + i / 3 - 1)))) {
                BlockPos p = new BlockPos(n.x, n.y, n.z);
                if (n.y != Hive.NO_HEIGHT && level.isLoaded(p) && new AABB(p).distanceToSqr(at) <= radius * radius) shootNest(p, damage, by);
            }
        }
    }
}
