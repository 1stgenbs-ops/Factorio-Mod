package ferroworks.mod;

import ferroworks.core.Catalog;
import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Proto.Kind;
import ferroworks.core.Stack;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Line;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Filtered;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Pole;
import ferroworks.core.node.Port;
import ferroworks.core.power.Coupler;
import ferroworks.core.power.PowerNet;
import ferroworks.core.save.RegionStore;
import ferroworks.mod.block.DepositBlock;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.block.MachineBlock.BeltShape;
import ferroworks.mod.link.Plumbing;
import ferroworks.mod.link.Stranger;
import ferroworks.mod.link.Wiring;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.ResearchData;
import ferroworks.mod.swarm.SwarmLevel;
import ferroworks.mod.worldgen.DepositMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Connects the factory of one dimension with its blocks, its save files and the players who watch it. */
public final class FactoryLevel {
    private static final Map<ServerLevel, FactoryLevel> ALL = new HashMap<>();
    /** Ticks between copies of belt lines whose items were changed by something other than movement. */
    private static final int LINE_SYNC = 5;
    /** Every line is copied at least this often, to repair differences. */
    private static final int LINE_REFRESH = 100;

    public final Factory factory;
    public final SwarmLevel swarm;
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
    private final Map<Long, List<Inserter>> turned = new LinkedHashMap<>();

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
                restyleAround(n);
                plumbing.look(n.pos);
                level.invalidateCapabilities(BlockPos.of(n.pos));
            }
        };
        factory.outside = (pos, side) -> new Stranger(level, c, pos, side);
        factory.deposits.source = this::lookForDeposit;
        factory.deposits.listener = emptiedNow::add;
        store = new RegionStore(DimensionType.getStorageFolder(level.dimension(),
                level.getServer().getWorldPath(LevelResource.ROOT)).resolve(Ferroworks.ID));
        load();
        swarm = new SwarmLevel(level, this, factory);
    }

    public static FactoryLevel get(ServerLevel level) {
        return ALL.computeIfAbsent(level, FactoryLevel::new);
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
    }

    private boolean create(MachineBlock block, BlockState s, BlockPos pos) {
        Dir dir = MachineBlock.dir(s);
        if (factory.at(pos.asLong()) != null) return false;
        Node n = factory.place(block.proto.name(), pos.asLong(), dir, s.hasProperty(MachineBlock.EXIT) && s.getValue(MachineBlock.EXIT));
        index(n);
        added.computeIfAbsent(chunk(n), k -> new ArrayList<>()).add(n);
        restyleAround(n);
        plumbing.look(n.pos);
        level.invalidateCapabilities(pos);
        return true;
    }

    /** The machine block at this place is gone. */
    public void removed(BlockPos pos) {
        Node n = factory.at(pos.asLong());
        if (!quiet && n != null) discard(n);
    }

    private void discard(Node n) {
        restyleAround(n);
        BlockPos at = BlockPos.of(n.pos);
        factory.remove(n, (item, count) -> pop(at, item, count));
        Set<Node> there = byChunk.get(chunk(n));
        if (there != null) there.remove(n);
        List<Node> news = added.get(chunk(n));
        if (news != null) news.remove(n);
        gone.computeIfAbsent(chunk(n), k -> new LongArrayList()).add(n.id);
        plumbing.look(n.pos);
        level.invalidateCapabilities(at);
    }

    /** A block next to this one is different now. */
    public void neighborChanged(BlockPos pos) {
        Node n = factory.at(pos.asLong());
        if (n != null && n.boxes().length > 0) plumbing.look(n.pos);
    }

    /** Damage by enemies. Returns true when the machine is destroyed. Only what was inside is left of it. */
    public boolean hurt(Node n, int damage) {
        BlockPos pos = BlockPos.of(n.pos);
        boolean gone = factory.hurt(n, damage);
        showDamage(n, gone);
        if (gone) level.destroyBlock(pos, false);
        return gone;
    }

    /** Returns false when there was nothing to repair. */
    public boolean repair(BlockPos pos, int points) {
        Node n = factory.at(pos.asLong());
        if (n == null || n.damage == 0) return false;
        n.damage = Math.max(0, n.damage - points);
        showDamage(n, n.damage == 0);
        return true;
    }

    private void showDamage(Node n, boolean none) {
        BlockPos pos = BlockPos.of(n.pos);
        level.destroyBlockProgress(SwarmLevel.crack(pos), pos, none ? -1 : n.damage * 10 / n.proto.health());
    }

    private void pop(BlockPos pos, int item, int count) {
        Content.stacks(factory.catalog, item, count, s -> Block.popResource(level, pos, s));
    }

    public static ItemStack machineItemAt(LevelReader level, BlockPos pos) {
        Factory f = level instanceof ServerLevel s ? get(s).factory : ClientHooks.factory.get();
        Node n = f == null ? null : f.at(pos.asLong());
        return n == null ? ItemStack.EMPTY : Content.MACHINES.get(n.proto.name()).toStack();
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
        return new Stack(Content.id(factory.catalog, d.gives.get()), DepositMap.of(level).amount(p));
    }

    private void queueEmptied(long pos) {
        emptied.computeIfAbsent(ChunkPos.asLong(BlockPos.of(pos)), k -> new LongArrayList()).add(pos);
    }

    private void replaceEmptied(LongList cells) {
        for (long c : cells) {
            BlockPos p = BlockPos.of(c);
            if (level.getBlockState(p).getBlock() instanceof DepositBlock) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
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
                discard(n);
                lost++;
            }
        } finally {
            quiet = false;
        }
        if (made + cleared + lost > 0) {
            Ferroworks.LOG.info("Chunk {}: {} machines added, {} loose blocks cleared and {} machines without a block removed",
                    chunk.getPos(), made, cleared, lost);
        }
    }

    private boolean shows(MachineBlock m, BlockState s, BlockPos pos) {
        Node n = factory.at(pos.asLong());
        return n != null && n.proto == m.proto && n.dir == MachineBlock.dir(s) && n.pos == pos.asLong();
    }

    private void restyleAround(Node n) {
        if (!(n instanceof BeltNode) && n.boxes().length == 0) return;
        for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) restyle.add(Pos.add(n.pos, x, y, z));
    }

    private void restyle(long cell) {
        Node n = factory.at(cell);
        if (n == null || n.proto.kind() != Kind.BELT && n.proto.kind() != Kind.PIPE) return;
        BlockPos pos = BlockPos.of(cell);
        if (!level.hasChunkAt(pos)) return;
        BlockState s = level.getBlockState(pos), now = s;
        if (!(s.getBlock() instanceof MachineBlock)) return;
        if (n instanceof BeltNode b) {
            now = s.setValue(MachineBlock.SHAPE, shape(b.belt));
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

    /** Lights machines up while they work. Slow on purpose, because each change rebuilds a piece of the world mesh. */
    private void showActivity() {
        List<Node> nodes = factory.nodes();
        for (int i = (int) (factory.time() % 20); i < nodes.size(); i += 20) {
            Node n = nodes.get(i);
            if (!(n instanceof Machine) || !loaded.contains(chunk(n))) continue;
            BlockPos pos = BlockPos.of(n.pos);
            BlockState s = level.getBlockState(pos);
            boolean on = n.status == Node.Status.WORKING || n.status == Node.Status.LOW_POWER;
            if (s.hasProperty(MachineBlock.ACTIVE) && s.getValue(MachineBlock.ACTIVE) != on) {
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
            factory.tick();
            wiring.tick();
            swarm.tick();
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
        sync();
    }

    // ---- Clients ----

    private void watched(ServerPlayer player, ChunkPos pos) {
        Set<Node> nodes = byChunk.get(pos.toLong());
        if (nodes == null || nodes.isEmpty()) return;
        PacketDistributor.sendToPlayer(player, Packets.Nodes.of(factory, nodes, new LongArrayList()));
        factory.belts.lines();
        for (Node n : nodes) if (n instanceof BeltNode b) b.belt.line().touched = true;
    }

    private void sync() {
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
        if (level.players().isEmpty() || factory.time() % LINE_SYNC != 0) return;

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

    public InteractionResult use(Player player, BlockPos pos) {
        Node n = factory.masterAt(pos.asLong());
        if (n == null) return InteractionResult.PASS;
        if (NodeMenu.hasMenu(n.proto)) {
            player.openMenu(new SimpleMenuProvider((id, inv, p) -> new NodeMenu(id, inv, factory, n),
                    Content.MACHINES.get(n.proto.name()).get().getName()), buf -> buf.writeUtf(n.proto.name()));
            return InteractionResult.CONSUME;
        }
        if (n instanceof Coupler c) {
            c.turn(!c.gives());
            level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(MachineBlock.EXIT, c.gives()));
            level.invalidateCapabilities(pos);
        }
        Component info = describe(n);
        if (info == null) return InteractionResult.PASS;
        player.displayClientMessage(info, true);
        return InteractionResult.CONSUME;
    }

    private Component describe(Node n) {
        factory.nets();
        return switch (n) {
            case Pole p when p.net != null -> {
                PowerNet net = p.net;
                yield Component.translatable("message.ferroworks.network", net.demand * 20 / 1000, net.capacity * 20 / 1000,
                        net.satisfaction * 100L / Machine.FULL);
            }
            case Coupler c -> Component.translatable(c.net == null ? "message.ferroworks.coupler.no_pole" : c.gives() ? "message.ferroworks.coupler.gives"
                    : "message.ferroworks.coupler.takes");
            case Port p when p.control() == null -> Component.translatable("message.ferroworks.port.alone");
            case Filtered i -> i.filter() == 0 ? status(n) : Component.translatable("message.ferroworks.filter",
                    Content.item(factory.catalog, i.filter()).getDescription(), status(n));
            case Pumpjack p -> Component.translatable("message.ferroworks.pumpjack", status(n), p.yield(factory) / Pumpjack.PER_PERCENT,
                    String.format(Locale.ROOT, "%.1f", p.yield(factory) / (double) Pumpjack.PER_PERCENT / 10));
            case FluidNode f -> {
                var seg = f.boxes()[f.boxes().length - 1].segment;
                yield Component.translatable("message.ferroworks.fluid",
                        Component.translatable("fluid.ferroworks." + (seg.fluid == 0 ? "none" : factory.catalog.fluids.name(seg.fluid))),
                        seg.amount / FluidNode.UNIT, seg.capacity / FluidNode.UNIT);
            }
            default -> null;
        };
    }

    public static Component status(Node n) {
        return Component.translatable("status.ferroworks." + n.status.name().toLowerCase(Locale.ROOT));
    }

    /** Clicking an inserter, input or output block with an item makes it move only that item; clicking with the same item again clears it. */
    public void setFilter(Player player, BlockPos pos, ItemStack stack) {
        Node n = factory.at(pos.asLong());
        if (!(n instanceof Filtered i)) return;
        int item = Content.id(factory.catalog, stack.getItem());
        i.setFilter(i.filter() == item ? 0 : item);
        player.displayClientMessage(describe(n), true);
    }
}
