package ferroworks.mod;

import ferroworks.core.Catalog;
import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.circuit.Circuits;
import ferroworks.core.Pos;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.Stack;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Line;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Combinator;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Filtered;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Part;
import ferroworks.core.node.Port;
import ferroworks.core.power.Battery;
import ferroworks.core.power.Coupler;
import ferroworks.core.power.Solar;
import ferroworks.core.save.RegionStore;
import ferroworks.core.swarm.Cell;
import ferroworks.core.swarm.Pollution;
import ferroworks.mod.block.DepositBlock;
import ferroworks.mod.block.MachineBlock.BeltShape;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.robot.RobotLevel;
import ferroworks.mod.block.MachineItem;
import ferroworks.mod.link.Plumbing;
import ferroworks.mod.link.Stranger;
import ferroworks.mod.link.Wiring;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.ResearchData;
import ferroworks.mod.swarm.SwarmLevel;
import ferroworks.mod.worldgen.DepositMap;
import ferroworks.mod.worldgen.Outposts;
import ferroworks.mod.worldgen.WorldRules;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Connects the factory of one dimension with its blocks, its save files and the players who watch it. */
public final class FactoryLevel {
    private static final Map<ServerLevel, FactoryLevel> ALL = new HashMap<>();
    /** Ticks between copies of belt lines whose items were changed by something other than movement. */
    private static final int LINE_SYNC = 5;
    /** Every line is copied at least this often, to repair differences. */
    private static final int LINE_REFRESH = 100;
    /** Ticks between two looks at the blocks of a big machine that is not complete. */
    private static final int RECHECK = 40;
    /** Blocks from a new machine or a dead nest at which players have had a part in it. */
    public static final double NEAR = 64;
    /** Pollution from a reactor that melts, in units. */
    private static final long MELTDOWN_DIRT = 5_000;

    public final Factory factory;
    public final SwarmLevel swarm;
    public final RobotLevel robots;
    private final ServerLevel level;
    private final RegionStore store;
    private final Plumbing plumbing;
    private final Wiring wiring;

    /** Nodes by the chunk. */
    private final Long2ObjectMap<Set<Node>> byChunk = new Long2ObjectOpenHashMap<>();
    private final LongSet loaded = new LongOpenHashSet();
    /** Chunks that were loaded since the last tick and have to be compared with the factory. */
    private final LongList unchecked = new LongArrayList();
    /** Used-up deposit cells by chunk, whose blocks have not been replaced yet. */
    private final Long2ObjectMap<LongList> emptied = new Long2ObjectOpenHashMap<>();
    private final LongSet emptiedNow = new LongLinkedOpenHashSet();
    /** Blocks whose look may depend on a changed neighbour. */
    private final LongSet restyle = new LongLinkedOpenHashSet();
    /** Set while blocks are changed to follow the factory instead of the other way round. */
    private boolean quiet;

    // News for clients, by chunk.
    private final Map<Long, List<Node>> added = new LinkedHashMap<>();
    private final Map<Long, LongList> gone = new LinkedHashMap<>();
    private final Map<Long, List<Node>> turned = new LinkedHashMap<>();
    /** What clients were last told about each big machine, by the id of its control block. */
    private final Map<Long, Packets.Big.Info> shown = new HashMap<>();
    /** Big machines that are complete. */
    private final Set<Body> finished = new HashSet<>();
    /** Reactors that have just become too hot. */
    private final Set<Reactor> melting = new LinkedHashSet<>();
    /** False until the first tick, while machines from the save find their blocks again. */
    private boolean started;

    private FactoryLevel(ServerLevel level) {
        this.level = level;
        Catalog c = Content.newCatalog();
        MachineRecipe.load(c, level.getServer().getRecipeManager());
        factory = new Factory(c);
        factory.research = ResearchData.get(level.getServer()).research;
        plumbing = new Plumbing(level, factory, restyle::add);
        wiring = new Wiring(level, factory);
        factory.spill = (pos, item) -> pop(BlockPos.of(pos), item, 1);
        factory.watcher = new Factory.Watcher() {
            @Override
            public void inserterTurned(Inserter i) {
                if (loaded.contains(chunk(i))) turned.computeIfAbsent(chunk(i), k -> new ArrayList<>()).add(i);
            }

            @Override
            public void portsChanged(Node n) {
                if (n instanceof Big b && b.body() != null) b.body().ports().forEach(FactoryLevel.this::opened);
                else opened(n);
            }

            @Override
            public void melted(Reactor r) {
                melting.add(r);
            }

            @Override
            public void reshaped(Body b) {
                b.ports().forEach(FactoryLevel.this::opened);
                if (!b.complete()) finished.remove(b);
                else if (finished.add(b) && started) {
                    BlockPos middle = BlockPos.containing(Bodies.box(b).getCenter());
                    level.playSound(null, middle, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 0.7F);
                    level.playSound(null, middle, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1.0F, 0.6F);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, middle.getX() + 0.5, middle.getY() + 0.5, middle.getZ() + 0.5, 40, 1.2, 1.0, 1.2, 0.05);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLASH, middle.getX() + 0.5, middle.getY() + 0.8, middle.getZ() + 0.5, 1, 0, 0, 0, 0);
                    (b.shape == Shape.JOINED ? Guide.JOINED : Guide.BIG_MACHINE).reach(level, middle, NEAR);
                    if (b.shape == Shape.REACTOR) Guide.NUCLEAR_REACTOR.reach(level, middle, NEAR);
                }
            }

            @Override
            public void rocketStarted(ferroworks.core.node.RocketSilo silo) {
                BlockPos middle = BlockPos.containing(Bodies.box(silo.body()).getCenter());
                level.playSound(null, middle, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3.0F, 0.5F);
                level.playSound(null, middle, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 4.0F, 0.5F);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLASH, middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + 0.5, 3, 0.5, 0.5, 0.5, 0);
            }

            @Override
            public void rocketLanded(ferroworks.core.node.RocketSilo silo, boolean satellite, boolean first) {
                BlockPos middle = BlockPos.containing(Bodies.box(silo.body()).getCenter());
                level.playSound(null, middle, SoundEvents.FIREWORK_ROCKET_BLAST_FAR, SoundSource.BLOCKS, 4.0F, 0.8F);
                if (satellite) level.playSound(null, middle, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1.0F, 1.2F);
                if (!first) return;
                Component text = Component.translatable("message.ferroworks.silo.victory").withStyle(ChatFormatting.GOLD);
                for (ServerPlayer p : level.players()) if (p.blockPosition().distSqr(middle) < 256 * 256) p.sendSystemMessage(text);
            }
        };
        factory.outside = new Factory.Outside() {
            @Override
            public Node at(long pos, Dir side) {
                return new Stranger(level, c, pos, side);
            }

            @Override
            public boolean free(long pos) {
                BlockPos p = BlockPos.of(pos);
                return !level.hasChunkAt(p) || level.getBlockState(p).canBeReplaced();
            }
        };
        factory.deposits.source = this::lookForDeposit;
        factory.deposits.listener = emptiedNow::add;
        store = new RegionStore(DimensionType.getStorageFolder(level.dimension(),
                level.getServer().getWorldPath(LevelResource.ROOT)).resolve(Ferroworks.ID));
        load();
        swarm = new SwarmLevel(level, this, factory);
        robots = new RobotLevel(level, this, factory);
    }

    /** The fluid openings of this node are different now. */
    private void opened(Node n) {
        restyleAround(n);
        plumbing.look(n.pos);
        level.invalidateCapabilities(BlockPos.of(n.pos));
    }

    public static FactoryLevel get(ServerLevel level) {
        return ALL.computeIfAbsent(level, FactoryLevel::new);
    }

    /** The labs of all dimensions that have electricity. */
    public static List<Lab> labs(MinecraftServer server) {
        List<Lab> all = new ArrayList<>();
        for (Map.Entry<ServerLevel, FactoryLevel> e : ALL.entrySet()) {
            if (e.getKey().getServer() == server) for (Lab l : e.getValue().factory.labs()) if (l.strength() > 0) all.add(l);
        }
        return all;
    }

    /** Lets every inserter look again, because new recipes may be allowed now. */
    public static void wakeAll() {
        ALL.values().forEach(l -> l.factory.wakeAll());
    }

    static void register(IEventBus bus) {
        bus.addListener((LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel l) get(l);
        });
        bus.addListener((LevelEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel l && ALL.containsKey(l)) get(l).save();
        });
        bus.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel l) ALL.remove(l);
        });
        bus.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel l) get(l).tick();
        });
        bus.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel l && e.getChunk() instanceof LevelChunk) get(l).unchecked.add(e.getChunk().getPos().toLong());
        });
        bus.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel l && ALL.containsKey(l)) get(l).loaded.remove(e.getChunk().getPos().toLong());
        });
        bus.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent e) -> {
            // Machines only come after this event, see below.
            if (e.getLevel() instanceof ServerLevel l && !(e.getPlacedBlock().getBlock() instanceof MachineBlock)) get(l).robots.placed(e.getPos());
        });
        bus.addListener((ChunkWatchEvent.Sent e) -> get(e.getLevel()).watched(e.getPlayer(), e.getPos()));
        bus.addListener((OnDatapackSyncEvent e) -> {
            // Without a player this is a reload of all datapacks.
            if (e.getPlayer() == null) ALL.values().forEach(FactoryLevel::reloadRecipes);
        });
    }

    // ---- Saving ----

    private void load() {
        try {
            RegionStore.Report r = store.load(factory);
            if (r.usedFallback()) Ferroworks.LOG.warn("The last factory save of {} is damaged, using the one before", level.dimension().location());
            for (String p : r.problems()) Ferroworks.LOG.warn("Factory save of {}: {}", level.dimension().location(), p);
        } catch (IOException e) {
            // Starting with an empty factory would overwrite what might still be repaired.
            throw new IllegalStateException("Cannot read the factory of " + level.dimension().location()
                    + ". Restore the folder \"ferroworks\" of that dimension from a backup, or delete it to start over", e);
        }
        for (Node n : factory.nodes()) index(n);
        for (Map.Entry<Long, Stack> d : factory.deposits.all()) {
            if (d.getValue().count() == 0) queueEmptied(d.getKey());
        }
    }

    private void save() {
        try {
            store.save(factory);
        } catch (IOException e) {
            Ferroworks.LOG.error("Could not save the factory of {}; the last good save is untouched", level.dimension().location(), e);
        }
    }

    private void reloadRecipes() {
        MachineRecipe.load(factory.catalog, level.getServer().getRecipeManager());
        factory.prepareSave();
        try {
            // Saving and loading a machine matches what it holds with the new version of its recipe.
            for (Node n : factory.nodes()) {
                if (!(n instanceof Crafter c)) continue;
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                c.save(factory, new DataOutputStream(bytes));
                c.load(factory, new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())), RegionStore.VERSION);
                c.changed();
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- Blocks to factory ----

    private static long chunk(Node n) {
        return ChunkPos.asLong(Pos.x(n.pos) >> 4, Pos.z(n.pos) >> 4);
    }

    private void index(Node n) {
        byChunk.computeIfAbsent(chunk(n), k -> new LinkedHashSet<>()).add(n);
    }

    /** A machine block has appeared, however that happened. */
    public void placed(MachineBlock block, BlockState s, BlockPos pos) {
        if (quiet || factory.at(pos.asLong()) != null) return;
        if (!create(block, s, pos)) {
            level.destroyBlock(pos, true);
            return;
        }
        Node n = factory.at(pos.asLong());
        if (n.proto.isBrought() && factory.whole(n) == n) {
            // Nothing works on its own that belongs to a larger machine.
            level.removeBlock(pos, false);
            return;
        }
        Body b = wholeBody(n);
        if (b != null) {
            if (Giants.obstacle(level, block.proto, pos, n.dir, null) != null) {
                level.destroyBlock(pos, true);
                return;
            }
            bring(b);
        }
        robots.placed(pos);
    }

    // ---- Machines that are a single item ----

    /** The body of a machine that is a single item, for its control block only. */
    private static Body wholeBody(Node n) {
        return n instanceof Big b && b.body() != null && b.body().shape.isWhole() ? b.body() : null;
    }

    /** Puts down the blocks that come with this control block, as far as they are missing and there is room. */
    private void bring(Body b) {
        boolean was = quiet;
        quiet = true;
        try {
            for (long p : b.brought()) {
                BlockPos pos = BlockPos.of(p);
                if (!level.isLoaded(pos)) continue;
                BlockState wanted = Giants.state(b.cell(p), b.control.dir), there = level.getBlockState(pos);
                MachineBlock block = (MachineBlock) wanted.getBlock();
                if (there != wanted) {
                    if (!there.canBeReplaced()) continue;
                    level.setBlock(pos, wanted, Block.UPDATE_ALL);
                }
                if (factory.at(p) == null) create(block, wanted, pos);
            }
        } finally {
            quiet = was;
        }
        factory.expect(b.control);
    }

    /** Takes away the blocks that came with a control block. They leave nothing behind. */
    private void clear(Body b) {
        boolean was = quiet;
        quiet = true;
        try {
            for (long p : b.brought()) {
                Node n = factory.at(p);
                if (n == null || !n.proto.isBrought()) continue;
                discard(n);
                BlockPos pos = BlockPos.of(p);
                // Those in chunks that are not loaded go as soon as they are.
                if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof MachineBlock m && m.proto.isBrought()) level.removeBlock(pos, false);
            }
        } finally {
            quiet = was;
        }
    }

    private boolean create(MachineBlock block, BlockState s, BlockPos pos) {
        Dir dir = MachineBlock.dir(s);
        if (factory.at(pos.asLong()) != null) return false;
        came(factory.place(block.proto.name(), pos.asLong(), dir, s.hasProperty(MachineBlock.EXIT) && s.getValue(MachineBlock.EXIT)));
        return true;
    }

    private void came(Node n) {
        index(n);
        // Clients do not need to know the walls of big machines one by one.
        if (!(n instanceof Part)) added.computeIfAbsent(chunk(n), k -> new ArrayList<>()).add(n);
        look(n);
    }

    private void look(Node n) {
        restyleAround(n);
        plumbing.look(n.pos);
        level.invalidateCapabilities(BlockPos.of(n.pos));
    }

    /** The machine block at this place is gone. */
    public void removed(BlockPos pos) {
        Node n = factory.at(pos.asLong());
        if (quiet) return;
        if (n instanceof ferroworks.core.rail.Rail) {
            // The rolling stock on a rail that is broken is left as items, together with what is in it.
            ferroworks.core.rail.RollingStock car = factory.railway.onRail(pos.asLong());
            if (car != null) pop(pos, Content.id(factory.catalog, net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Ferroworks.id(car.proto.name()))), 1);
        }
        Node control = factory.whole(n);
        Body b = wholeBody(control);
        if (b != null) {
            // One block takes the whole machine with it. The item comes from the block that was broken.
            clear(b);
            if (control != n) level.removeBlock(BlockPos.of(control.pos), false);
            else discard(n);
        } else if (n != null) {
            discard(n);
        }
        robots.removed(pos);
    }

    /** Takes a machine away, block and all, together with what is in it. */
    public void take(Node any, Node.ItemSink sink) {
        Node n = factory.whole(any);
        if (wholeBody(n) != null) clear(wholeBody(n));
        BlockPos at = BlockPos.of(n.pos);
        look(n);
        factory.remove(n, sink);
        went(n);
        sink.accept(Content.id(factory.catalog, Content.MACHINES.get(n.proto.name()).asItem()), 1);
        quiet = true;
        try {
            level.removeBlock(at, false);
        } finally {
            quiet = false;
        }
    }

    private void discard(Node n) {
        BlockPos at = BlockPos.of(n.pos);
        look(n);
        factory.remove(n, (item, count) -> pop(at, item, count));
        went(n);
    }

    private void went(Node n) {
        Set<Node> there = byChunk.get(chunk(n));
        if (there != null) there.remove(n);
        List<Node> news = added.get(chunk(n));
        if (news != null) news.remove(n);
        if (!(n instanceof Part)) gone.computeIfAbsent(chunk(n), k -> new LongArrayList()).add(n.id);
        shown.remove(n.id);
        look(n);
    }

    /** The block of this machine looks another way now, however that happened. Other mods have tools that do so. */
    public void turned(BlockState s, BlockPos pos) {
        Node n = factory.at(pos.asLong());
        if (quiet || n == null) return;
        Dir dir = MachineBlock.dir(s);
        if (n.dir != dir && (n.proto.isBrought() || wholeBody(n) != null)) {
            // It is too large to turn on the spot.
            quiet = true;
            try {
                level.setBlock(pos, s.setValue(MachineBlock.FACING, MachineBlock.direction(n.dir)), Block.UPDATE_ALL);
            } finally {
                quiet = false;
            }
            return;
        }
        boolean exit = s.hasProperty(MachineBlock.EXIT) && s.getValue(MachineBlock.EXIT);
        if (n.dir != dir || n instanceof BeltNode b && b.isExit() != exit) swap(n, n.proto, dir, exit, (item, count) -> pop(pos, item, count));
    }

    /**
     * Puts another kind of machine in the place of this one. It keeps the settings and whatever fits of what was inside.
     * The rest goes to the sink.
     */
    public void replace(Node old, MachineBlock with, Node.ItemSink sink) {
        BlockPos pos = BlockPos.of(old.pos);
        BlockState was = level.getBlockState(pos), s = with.defaultBlockState().setValue(MachineBlock.FACING, was.getValue(MachineBlock.FACING));
        boolean exit = old instanceof BeltNode b && b.isExit();
        if (s.hasProperty(MachineBlock.EXIT)) s = s.setValue(MachineBlock.EXIT, exit);
        swap(old, with.proto, old.dir, exit, sink);
        quiet = true;
        try {
            level.setBlock(pos, s, Block.UPDATE_ALL);
        } finally {
            quiet = false;
        }
    }

    private void swap(Node old, Proto p, Dir dir, boolean exit, Node.ItemSink sink) {
        look(old);
        Node now = factory.swap(old, p, dir, exit, sink);
        went(old);
        came(now);
    }

    /** A block next to this one is different now. */
    public void neighborChanged(BlockPos pos) {
        Node n = factory.at(pos.asLong());
        if (n != null && n.boxes().length > 0) plumbing.look(n.pos);
    }

    /** Damage by enemies. Returns true when the machine is destroyed. Only what was inside is left of it. */
    public boolean hurt(Node any, int damage) {
        Node n = factory.whole(any);
        BlockPos pos = BlockPos.of(n.pos);
        // Robots will want to know what it was.
        BlockState was = level.getBlockState(pos);
        Blueprint.Settings settings = n.damage + damage < n.proto.health() ? Blueprint.Settings.NONE : Blueprint.Settings.of(factory, n);
        boolean gone = factory.hurt(n, damage);
        showDamage(n, gone);
        if (gone) {
            level.destroyBlock(pos, false);
            robots.rebuild(pos, was, settings);
        }
        return gone;
    }

    /** Returns false when there was nothing to repair. */
    public boolean repair(BlockPos pos, int points) {
        Node n = factory.whole(factory.at(pos.asLong()));
        if (n == null || n.damage == 0) return false;
        n.damage = Math.max(0, n.damage - points);
        showDamage(n, n.damage == 0);
        return true;
    }

    public void showDamage(Node n, boolean none) {
        BlockPos pos = BlockPos.of(n.pos);
        level.destroyBlockProgress(SwarmLevel.crack(pos), pos, none ? -1 : n.damage * 10 / n.proto.health());
    }

    public void pop(BlockPos pos, int item, int count) {
        Content.stacks(factory.catalog, item, count, s -> Block.popResource(level, pos, s));
    }

    /** True when an underground pipe placed here should look back at one that already waits for it. */
    public boolean completesTunnel(MachineBlock block, BlockPos pos, Dir dir) {
        for (int i = 1; i <= block.proto.reach(); i++) {
            Node n = factory.at(Pos.step(pos.asLong(), dir, -i));
            if (n != null && n.proto == block.proto && (n.dir == dir || n.dir == dir.opposite())) return n.dir == dir;
        }
        return false;
    }

    /** True when an underground belt placed here should be the exit of one that already waits for it. */
    public boolean completesUnderground(MachineBlock block, BlockPos pos, Dir dir) {
        for (int i = 1; i <= block.proto.reach() + 1; i++) {
            Node n = factory.at(Pos.step(pos.asLong(), dir, -i));
            if (n instanceof BeltNode b && b.proto == block.proto && b.dir == dir) return !b.isExit() && b.belt.out() == null;
        }
        return false;
    }

    // ---- Factory to blocks ----

    private Stack lookForDeposit(long pos) {
        BlockPos p = BlockPos.of(pos);
        if (!level.hasChunkAt(p)) return null;
        if (level.getBlockState(p).is(Content.OIL_SEEP)) return new Stack(factory.catalog.oil, DepositMap.of(level).oil.yield(p));
        if (!(level.getBlockState(p).getBlock() instanceof DepositBlock d)) return null;
        if (Outposts.kindOf(d) >= 0) return new Stack(Content.id(factory.catalog, d.gives.get()), Outposts.amount(level, p, d));
        return new Stack(Content.id(factory.catalog, d.gives.get()), DepositMap.of(level).amount(p));
    }

    private void queueEmptied(long pos) {
        emptied.computeIfAbsent(ChunkPos.asLong(BlockPos.of(pos)), k -> new LongArrayList()).add(pos);
    }

    private void replaceEmptied(LongList cells) {
        for (long c : cells) {
            BlockPos p = BlockPos.of(c);
            Block b = level.getBlockState(p).getBlock();
            if (b instanceof DepositBlock) level.setBlockAndUpdate(p, Outposts.kindOf(b) >= 0 ? Outposts.spent(b) : Blocks.STONE.defaultBlockState());
            factory.deposits.forget(c);
        }
    }

    /**
     * Compares a freshly loaded chunk with the factory. They are saved separately, so after a crash one of
     * them can be older than the other.
     */
    private void check(LevelChunk chunk) {
        int made = 0, cleared = 0, lost = 0;
        quiet = true;
        try {
            LevelChunkSection[] sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                if (!sections[i].maybeHas(s -> s.getBlock() instanceof MachineBlock)) continue;
                int y0 = level.getSectionYFromSectionIndex(i) << 4;
                for (int k = 0; k < 4096; k++) {
                    int x = k & 15, y = k >> 8, z = k >> 4 & 15;
                    BlockState s = sections[i].getBlockState(x, y, z);
                    BlockPos pos = chunk.getPos().getBlockAt(x, y0 + y, z);
                    if (s.getBlock() instanceof MachineBlock m && !shows(m, s, pos)) {
                        if (create(m, s, pos)) {
                            made++;
                        } else {
                            level.removeBlock(pos, false);
                            cleared++;
                        }
                    }
                }
            }
            for (Node n : List.copyOf(byChunk.getOrDefault(chunk.getPos().toLong(), Set.of()))) {
                BlockPos pos = BlockPos.of(n.pos);
                BlockState s = level.getBlockState(pos);
                if (s.getBlock() instanceof MachineBlock m && shows(m, s, pos)) continue;
                if (wholeBody(n) != null) clear(wholeBody(n));
                // It may have gone together with its control block.
                if (factory.at(n.pos) == n) discard(n);
                lost++;
            }
            for (Node n : List.copyOf(byChunk.getOrDefault(chunk.getPos().toLong(), Set.of()))) {
                if (!n.proto.isBrought() || factory.whole(n) != n) continue;
                discard(n);
                level.removeBlock(BlockPos.of(n.pos), false);
                cleared++;
            }
            for (Body b : List.copyOf(factory.bodies())) if (b.shape.isWhole() && reaches(b, chunk.getPos())) bring(b);
        } finally {
            quiet = false;
        }
        if (made + cleared + lost > 0) {
            Ferroworks.LOG.info("Chunk {}: {} machines added, {} loose blocks cleared and {} machines without a block removed",
                    chunk.getPos(), made, cleared, lost);
        }
    }

    private static boolean reaches(Body b, ChunkPos chunk) {
        for (long p : b.brought()) if (Pos.x(p) >> 4 == chunk.x && Pos.z(p) >> 4 == chunk.z) return true;
        return false;
    }

    private boolean shows(MachineBlock m, BlockState s, BlockPos pos) {
        Node n = factory.at(pos.asLong());
        return n != null && n.proto == m.proto && n.dir == MachineBlock.dir(s) && n.pos == pos.asLong();
    }

    private void restyleAround(Node n) {
        if (!(n instanceof BeltNode) && !(n instanceof ferroworks.core.rail.Rail) && n.boxes().length == 0) return;
        for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) restyle.add(Pos.add(n.pos, x, y, z));
    }

    private void restyle(long cell) {
        Node n = factory.at(cell);
        if (n == null || n.proto.kind() != Kind.BELT && n.proto.kind() != Kind.PIPE && n.proto.kind() != Kind.HEAT_PIPE && n.proto.kind() != Kind.RAIL) return;
        BlockPos pos = BlockPos.of(cell);
        if (!level.hasChunkAt(pos)) return;
        BlockState s = level.getBlockState(pos), now = s;
        if (!(s.getBlock() instanceof MachineBlock)) return;
        if (n instanceof BeltNode b) {
            now = s.setValue(MachineBlock.SHAPE, shape(b.belt));
        } else if (n instanceof ferroworks.core.rail.Rail) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                now = now.setValue(MachineBlock.side(d), factory.railway.rail(Pos.step(cell, Dir.valueOf(d.name()))));
            }
        } else if (n instanceof FluidNode f) {
            factory.segments();
            for (Direction d : Direction.values()) {
                now = now.setValue(MachineBlock.side(d), f.connects(factory, Dir.valueOf(d.name())) || plumbing.connects(cell, Dir.valueOf(d.name())));
            }
        }
        if (now != s) level.setBlock(pos, now, Block.UPDATE_CLIENTS);
    }

    private static BeltShape shape(Belt b) {
        if (b.out() != null && Pos.y(b.out().pos) > Pos.y(b.pos)) return BeltShape.UP;
        for (Belt in : b.ins()) if (Pos.y(in.pos) > Pos.y(b.pos)) return BeltShape.DOWN;
        if (b.ins().size() != 1 || b.ins().get(0).dir == b.dir) return BeltShape.STRAIGHT;
        return b.ins().get(0).dir == b.dir.left() ? BeltShape.RIGHT : BeltShape.LEFT;
    }

    /** Switches the lamps of rail signals in the same tick, because trains and players go by them. */
    private void showSignals() {
        for (ferroworks.core.rail.RailSignal rs : factory.railway.signals()) {
            if (rs.lit == rs.green || !loaded.contains(chunk(rs))) continue;
            rs.lit = rs.green;
            BlockPos pos = BlockPos.of(rs.pos);
            BlockState s = level.getBlockState(pos);
            if (s.hasProperty(MachineBlock.ACTIVE)) level.setBlock(pos, s.setValue(MachineBlock.ACTIVE, rs.green), Block.UPDATE_CLIENTS);
        }
    }

    /** Machines that were found at rest once but still look busy. */
    private final LongSet resting = new LongOpenHashSet();

    /** Lights machines up while they work. Slow on purpose, because each change rebuilds a piece of the world mesh. */
    private void showActivity() {
        List<Node> nodes = factory.nodes();
        for (int i = (int) (factory.time() % 20); i < nodes.size(); i += 20) {
            Node n = nodes.get(i);
            boolean heat = n.proto.kind() == Kind.HEAT_PIPE, fuel = n instanceof Part p && p.cell == Shape.Cell.FUEL;
            if (!(n instanceof Machine || n instanceof Reactor || n instanceof Cooler || n instanceof Combinator || n instanceof ferroworks.core.rail.RailSignal || fuel) || !loaded.contains(chunk(n))) continue;
            BlockPos pos = BlockPos.of(n.pos);
            BlockState s = level.getBlockState(pos);
            // Glass and leaves let the light through.
            if (n instanceof Solar p) p.setOpen(level.canSeeSky(pos.above()));
            if (n instanceof Battery b && s.hasProperty(MachineBlock.CHARGE)) {
                int quarters = (int) Math.ceilDiv(b.charge() * 4, b.capacity());
                if (s.getValue(MachineBlock.CHARGE) != quarters) level.setBlock(pos, s.setValue(MachineBlock.CHARGE, quarters), Block.UPDATE_CLIENTS);
            }
            // Furnaces that are joined burn while the whole machine works.
            Node worker = n.master() instanceof Crafter c && c.proto.shape() == Shape.JOINED ? c : n;
            boolean on = worker.status == Node.Status.WORKING || worker.status == Node.Status.LOW_POWER;
            // A laser turret glows while its capacitor can start the beam, a flamethrower turret while it has oil.
            if (n instanceof LaserTurret laser) on = laser.firing() || laser.charge() >= LaserTurret.START;
            if (n instanceof FlameTurret flame) on = flame.status != Node.Status.NO_FUEL;
            if (n instanceof ferroworks.core.rail.RailSignal rs) on = rs.green;
            if (n instanceof Combinator c) {
                if (c.directional()) on = !factory.circuits.output(c).isEmpty();
                else {
                    Circuits.Setup s2 = factory.circuits.setting(c.pos);
                    on = s2 == null || s2.on;
                }
            }
            if (fuel) on = ((Part) n).control() instanceof Reactor r && r.made() > 0;
            if (heat) {
                factory.segments();
                on = Heat.degrees(n.boxes()[0].segment) >= Heat.BOILING;
            }
            if (on) resting.remove(n.id);
            if (s.hasProperty(MachineBlock.ACTIVE) && s.getValue(MachineBlock.ACTIVE) != on) {
                // A short wait for the next ingredient should not make lights flicker.
                if (!on && !(n instanceof ferroworks.core.rail.RailSignal) && resting.add(n.id)) continue;
                resting.remove(n.id);
                level.setBlock(pos, s.setValue(MachineBlock.ACTIVE, on), Block.UPDATE_CLIENTS);
            }
        }
    }

    // ---- Every tick ----

    private void tick() {
        if (!unchecked.isEmpty()) {
            for (long c : unchecked.toLongArray()) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c));
                if (chunk == null) continue;
                unchecked.rem(c);
                loaded.add(c);
                check(chunk);
                swarm.check(chunk);
                LongList cells = emptied.remove(c);
                if (cells != null) replaceEmptied(cells);
            }
            // Chunks that were unloaded again before their turn come back with a new event.
            unchecked.clear();
        }
        if (level.tickRateManager().runsNormally()) {
            plumbing.tick();
            // Blocks that are not ours may have been in the way.
            if (factory.time() % RECHECK == 0) {
                for (Body b : factory.bodies()) if (!b.complete() && loaded.contains(chunk(b.control))) factory.recheck(b);
            }
            factory.meltdown = level.getGameRules().getBoolean(WorldRules.MELTDOWN);
            factory.sun = sun();
            factory.tick();
            started = true;
            melting.forEach(this::melt);
            melting.clear();
            wiring.tick();
            swarm.tick();
            if (factory.time() % RECHECK == 0) {
                for (ServerPlayer p : level.players()) if (!Guide.POWER.reached(p) && powered()) Guide.POWER.reach(p);
            }
        }
        if (!emptiedNow.isEmpty()) {
            LongList here = new LongArrayList();
            for (long c : emptiedNow) {
                if (level.hasChunkAt(BlockPos.of(c))) here.add(c);
                else queueEmptied(c);
            }
            emptiedNow.clear();
            replaceEmptied(here);
        }
        if (!restyle.isEmpty()) {
            long[] cells = restyle.toLongArray();
            restyle.clear();
            for (long c : cells) restyle(c);
        }
        showActivity();
        showSignals();
        sync();
    }

    /** Whether any machine gets electricity. */
    private boolean powered() {
        return factory.nets().stream().anyMatch(n -> n.supply > 0);
    }

    /** How bright the sun shines, in thousandths. Rain takes some of it, and thunder more. */
    public int sun() {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) return 0;
        float high = Mth.clamp(Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI) * 2 + 0.5F, 0, 1);
        return (int) (1000 * high * (1 - 0.4F * level.getRainLevel(1)) * (1 - 0.4F * level.getThunderLevel(1)));
    }

    /** Nothing is left of the core, and around it not much. */
    private void melt(Reactor r) {
        Vec3 middle = Bodies.box(r.body()).getCenter();
        BlockPos control = BlockPos.of(r.pos);
        int width = r.body().size().width();
        // Nobody finds the fuel again.
        r.setCells(0);
        r.setUsed(0);
        for (ServerPlayer p : level.getPlayers(p -> p.position().closerThan(middle, 128))) {
            p.sendSystemMessage(Component.translatable("message.ferroworks.melted", control.getX(), control.getY(), control.getZ()).withStyle(ChatFormatting.RED));
        }
        factory.pollution.add(Cell.at(r.pos), MELTDOWN_DIRT * Pollution.UNIT);
        level.destroyBlock(control, false);
        level.explode(null, middle.x, middle.y, middle.z, Math.min(16, width + 3), true, Level.ExplosionInteraction.BLOCK);
    }

    // ---- Clients ----

    /** Circuit wires of copies whose blocks are not all built yet. */
    private final List<long[]> waitingWires = new ArrayList<>();

    /** Joins two blocks with a circuit wire, or waits until both are built. */
    public void circuitWire(long a, int sideA, long b, int sideB, int color) {
        if (factory.at(a) != null && factory.at(b) != null) factory.circuits.connect(a, sideA, b, sideB, color);
        else if (waitingWires.size() < 65536) waitingWires.add(new long[]{a, sideA, b, sideB, color, factory.time()});
    }

    private void joinWaitingWires() {
        if (waitingWires.isEmpty()) return;
        waitingWires.removeIf(w -> {
            if (factory.at(w[0]) != null && factory.at(w[2]) != null) {
                factory.circuits.connect(w[0], (int) w[1], w[2], (int) w[3], (int) w[4]);
                return true;
            }
            // Give up after ten minutes.
            return factory.time() - w[5] > 20 * 600;
        });
    }

    private Packets.Rockets sentRockets;

    /** Tells clients which rocket silos are formed, how far their rocket is built, and which are launching one. */
    private void syncRockets() {
        if (level.players().isEmpty()) return;
        List<Packets.Rockets.Info> list = new ArrayList<>();
        for (ferroworks.core.node.RocketSilo s : factory.silos()) {
            if (!s.body().complete()) continue;
            ferroworks.core.Dir front = s.dir, right = front.right();
            // The middle of the launch bay: two blocks behind the control block, on the floor of the bay.
            long middle = ferroworks.core.Pos.add(s.pos, -front.dx * 2, 1, -front.dz * 2);
            list.add(new Packets.Rockets.Info(s.pos, middle, s.launching() ? s.launchTicks() : -1, right.dx, right.dz, s.launching() ? 1000 : s.progress()));
        }
        Packets.Rockets now = new Packets.Rockets(list);
        if (!now.equals(sentRockets)) {
            sentRockets = now;
            PacketDistributor.sendToPlayersInDimension(level, now);
        }
    }

    /** Smoke, flames and a rumble while a rocket rises. */
    private void rocketEffects() {
        for (ferroworks.core.node.RocketSilo s : factory.silos()) {
            if (!s.launching() || !loaded.contains(chunk(s))) continue;
            ferroworks.core.Dir front = s.dir;
            BlockPos middle = BlockPos.of(ferroworks.core.Pos.add(s.pos, -front.dx * 2, 1, -front.dz * 2));
            double x = middle.getX() + 0.5, y = middle.getY() + 0.2, z = middle.getZ() + 0.5;
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, x, y, z, 6, 1.2, 0.2, 1.2, 0.01);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, x, y, z, 8, 0.6, 0.2, 0.6, 0.02);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, x, y, z, 4, 1.0, 0.2, 1.0, 0.01);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.LAVA, x, y, z, 3, 0.8, 0.1, 0.8, 0.0);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + 0.4, z, 2, 1.0, 0.1, 1.0, 0.01);
            if (s.launchTicks() % 10 == 0) level.playSound(null, middle, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 3.0F, 0.4F);
        }
    }

    private long sentCircuits = -1;
    private Packets.Trains sentTrains;

    /** Tells clients where the rolling stock is, and players what the train window that they have open shows. */
    private void syncTrains() {
        if (level.players().isEmpty()) return;
        List<Packets.Trains.Info> cars = new ArrayList<>();
        for (ferroworks.core.rail.RollingStock c : factory.railway.stock()) {
            double[] at = factory.railway.pose(c, 0);
            int kind = c.locomotive() ? 0 : c.cargo() ? 1 : 2;
            int fill = c.fluidWagon() ? (int) (c.fluidAmount * 100 / Math.max(1, c.capacity())) : 0;
            cars.add(new Packets.Trains.Info(c.id, kind, (int) Math.round(at[0] * 64), (int) Math.round(at[1] * 64), (int) Math.round(at[2] * 64),
                    (int) Math.round(at[3]), factory.railway.moving(c), fill));
        }
        Packets.Trains now = new Packets.Trains(cars);
        if (!now.equals(sentTrains)) {
            sentTrains = now;
            PacketDistributor.sendToPlayersInDimension(level, now);
        }
        for (ServerPlayer p : level.players()) {
            if (!(p.containerMenu instanceof ferroworks.mod.menu.TrainMenu menu)) continue;
            Packets.TrainState state = trainState(menu);
            if (!state.equals(sentTrainStates.get(p))) {
                sentTrainStates.put(p, state);
                PacketDistributor.sendToPlayer(p, state);
            }
        }
        sentTrainStates.keySet().removeIf(p -> p.isRemoved() || !(p.containerMenu instanceof ferroworks.mod.menu.TrainMenu));
    }

    private final Map<ServerPlayer, Packets.TrainState> sentTrainStates = new java.util.IdentityHashMap<>();

    private Packets.TrainState trainState(ferroworks.mod.menu.TrainMenu menu) {
        List<String> stops = new ArrayList<>();
        if (menu.kind == ferroworks.mod.menu.TrainMenu.STOP) {
            ferroworks.core.rail.TrainStop s = menu.stop();
            String train = "";
            if (s != null) for (long rail : factory.railway.railsOf(s)) {
                ferroworks.core.rail.RollingStock c = factory.railway.at(rail);
                if (c != null) {
                    train = Component.translatable(c.parked() ? "message.ferroworks.train.stop_parked" : "message.ferroworks.train.stop_passing",
                            c.train.cars.size()).getString();
                    break;
                }
            }
            if (train.isEmpty()) train = Component.translatable("message.ferroworks.train.stop_none").getString();
            return new Packets.TrainState(s == null ? "" : s.name(), "", stops, new int[0], new int[0], train);
        }
        ferroworks.core.rail.RollingStock car = menu.car();
        if (car == null) return new Packets.TrainState("", "", stops, new int[0], new int[0], "");
        ferroworks.core.rail.Train t = car.train;
        int[] waits = new int[t.schedule.size()], seconds = new int[t.schedule.size()];
        for (int i = 0; i < t.schedule.size(); i++) {
            stops.add(t.schedule.get(i).name());
            waits[i] = t.schedule.get(i).condition().ordinal();
            seconds[i] = t.schedule.get(i).seconds();
        }
        String status = Component.translatable("message.ferroworks.train.state." + t.state.name().toLowerCase(java.util.Locale.ROOT)).getString();
        return new Packets.TrainState("", status, stops, waits, seconds, "");
    }

    private final Map<ServerPlayer, Packets.CircuitState> sentStates = new java.util.IdentityHashMap<>();

    /** Tells clients about circuit wires when they change, and players about the circuits of the machine whose window they have open. */
    private void syncCircuits() {
        long revision = factory.circuits.revision();
        if (revision != sentCircuits) {
            sentCircuits = revision;
            PacketDistributor.sendToPlayersInDimension(level, Packets.CircuitWires.of(factory));
        }
        sentStates.keySet().removeIf(p -> p.isRemoved() || !(p.containerMenu instanceof NodeMenu));
        for (ServerPlayer p : level.players()) {
            if (!(p.containerMenu instanceof NodeMenu menu) || !menu.showsCircuits()) continue;
            Packets.CircuitState now = menu.circuitState();
            if (!now.equals(sentStates.get(p))) {
                sentStates.put(p, now);
                PacketDistributor.sendToPlayer(p, now);
            }
        }
    }

    private void watched(ServerPlayer player, ChunkPos pos) {
        PacketDistributor.sendToPlayer(player, Packets.CircuitWires.of(factory));
        robots.watched(player, pos);
        Set<Node> nodes = byChunk.get(pos.toLong());
        if (nodes == null || nodes.isEmpty()) return;
        List<Node> known = nodes.stream().filter(n -> !(n instanceof Part)).toList();
        if (known.isEmpty()) return;
        PacketDistributor.sendToPlayer(player, Packets.Nodes.of(factory, known, new LongArrayList()));
        List<Packets.Big.Info> big = known.stream().map(n -> shown.get(n.id)).filter(Objects::nonNull).toList();
        if (!big.isEmpty()) PacketDistributor.sendToPlayer(player, new Packets.Big(big));
        factory.belts.lines();
        for (Node n : nodes) if (n instanceof BeltNode b) b.belt.line().touched = true;
    }

    private void sync() {
        robots.sync();
        syncTrains();
        syncRockets();
        rocketEffects();
        Set<Long> chunks = new LinkedHashSet<>(gone.keySet());
        chunks.addAll(added.keySet());
        for (long c : chunks) {
            PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(c),
                    Packets.Nodes.of(factory, added.getOrDefault(c, List.of()), gone.getOrDefault(c, new LongArrayList())));
        }
        added.clear();
        gone.clear();
        turned.forEach((c, arms) ->
                PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(c), Packets.Arms.of(factory, arms)));
        turned.clear();
        joinWaitingWires();
        syncCircuits();
        if (level.players().isEmpty() || factory.time() % LINE_SYNC != 0) return;
        for (Body b : factory.bodies()) {
            if (!loaded.contains(chunk(b.control))) continue;
            Packets.Big.Info now = Packets.Big.of(factory, b);
            if (!now.equals(shown.put(b.control.id, now))) {
                PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(chunk(b.control)), new Packets.Big(List.of(now)));
            }
        }

        Map<Long, List<Line>> lines = new LinkedHashMap<>();
        for (Line line : factory.belts.lines()) {
            Belt front = line.front();
            boolean turn = (front.id * LINE_SYNC + factory.time()) % LINE_REFRESH == 0;
            if (!line.touched && !turn) continue;
            line.touched = false;
            long c = ChunkPos.asLong(BlockPos.of(front.pos));
            if (loaded.contains(c)) lines.computeIfAbsent(c, k -> new ArrayList<>()).add(line);
        }
        lines.forEach((c, l) ->
                PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(c), Packets.Lines.of(factory, l)));
    }

    // ---- Players ----

    /** Makes one machine of the blocks around here, if they fit, and says how that went. */
    /** Tells this player to show or toggle the hologram of the larger machine at this place. */
    public void preview(Player player, BlockPos pos, boolean toggle) {
        if (!(player instanceof net.minecraft.server.level.ServerPlayer sp)) return;
        Node control = factory.controlFor(pos.asLong());
        if (control == null) return;
        PacketDistributor.sendToPlayer(sp, new ferroworks.mod.net.Packets.Preview(control.pos, toggle));
    }

    public Component join(BlockPos pos) {
        return Bodies.join(factory, pos.asLong());
    }

    /** True for the control block of a larger machine whose blocks are all there but not joined. */
    public boolean isApart(BlockPos pos) {
        factory.nets();
        Node n = factory.at(pos.asLong());
        return n != null && n.proto.isControl() && Bodies.isApart(factory, n);
    }

    /** What is wrong with the larger machine of this control block, or null. */
    public Component fault(BlockPos pos) {
        return Bodies.fault(factory, factory.whole(factory.at(pos.asLong())));
    }

    public InteractionResult use(Player player, BlockPos pos) {
        Node n = factory.whole(factory.at(pos.asLong()));
        if (n == null) return InteractionResult.PASS;
        n = n.master();
        if (n instanceof Port p && player.isSecondaryUseActive()) turn(p);
        // Machines in the hand are for building, so the other hand holds those that make a filter.
        if (MachineBlock.takesFilter(n.proto) && player.getOffhandItem().getItem() instanceof MachineItem) {
            setFilter(player, pos, player.getOffhandItem());
            return InteractionResult.CONSUME;
        }
        if (n instanceof Big big && big.body() != null && !big.body().complete() && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, new ferroworks.mod.net.Packets.Preview(big.body().control.pos, false));
            Component problem = Bodies.fault(factory, n);
            if (problem != null) player.displayClientMessage(problem, true);
        }
        if (n instanceof ferroworks.core.rail.Rail) {
            ferroworks.core.rail.RollingStock car = factory.railway.at(n.pos);
            if (car == null) return InteractionResult.PASS;
            if (player.isSecondaryUseActive()) {
                // Sneaking takes the locomotive or wagon back.
                pop(pos, Content.id(factory.catalog, net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Ferroworks.id(car.proto.name()))), 1);
                factory.railway.remove(car, (item, count) -> pop(pos, item, count));
                return InteractionResult.CONSUME;
            }
            ferroworks.mod.menu.TrainMenu.open(player, factory, car.locomotive() || !(car.train.locomotive() != null) ? car : car);
            return InteractionResult.CONSUME;
        }
        if (n instanceof ferroworks.core.rail.TrainStop stop) {
            ferroworks.mod.menu.TrainMenu.open(player, factory, stop);
            return InteractionResult.CONSUME;
        }
        if (NodeMenu.hasMenu(n.proto)) {
            NodeMenu.open(player, factory, n);
            return InteractionResult.CONSUME;
        }
        if (n instanceof Coupler c) {
            c.turn(!c.gives());
            level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(MachineBlock.EXIT, c.gives()));
            level.invalidateCapabilities(pos);
        }
        if (n instanceof BeltNode b && b.isSplitter() && b.belt.paired()) {
            b.belt.setFirst(b.belt.first() + 1);
            show(b);
        }
        Component info = Readout.line(factory, n);
        if (info == null) return InteractionResult.PASS;
        player.displayClientMessage(info, true);
        return InteractionResult.CONSUME;
    }

    /** Lets the input block of a big machine take the next fluid of the recipe. */
    private void turn(Port p) {
        if (p.gives() || !(p.control() instanceof Crafter c) || c.body() == null || c.recipe() == null) return;
        Stack[] fluids = c.recipe().fluidIn();
        for (int i = 0; i < fluids.length; i++) {
            if (fluids[i].item() != p.box().only()) continue;
            p.setFluid(factory, fluids[(i + 1) % fluids.length].item());
            return;
        }
    }

    /** Puts cards of this stack into a machine and returns how many fitted. The caller takes them from the stack. */
    public int addCards(Machine m, ItemStack stack) {
        return m.addCards(factory, Content.id(factory.catalog, stack.getItem()), stack.getCount());
    }

    /** Tells the players around about new settings of a splitter. They can have changed the block beside it, too. */
    public void show(Node n) {
        if (!(n instanceof BeltNode b) || !b.isSplitter()) return;
        for (long pos : new long[]{n.pos, Pos.step(n.pos, n.dir.left()), Pos.step(n.pos, n.dir.right())}) {
            if (factory.at(pos) instanceof BeltNode s && s.isSplitter()) turned.computeIfAbsent(chunk(s), k -> new ArrayList<>()).add(s);
        }
    }

    /**
     * Clicking an inserter, input or output block with an item makes it move only that item; clicking with the same
     * item again clears it. On half of a splitter only that item leaves there, and all others leave on the other half.
     */
    public void setFilter(Player player, BlockPos pos, ItemStack stack) {
        Node n = factory.at(pos.asLong());
        if (!(n instanceof Filtered i)) return;
        int item = Content.id(factory.catalog, stack.getItem());
        i.setFilter(i.filter() == item ? 0 : item);
        show(n);
        player.displayClientMessage(Readout.line(factory, n), true);
    }
}
