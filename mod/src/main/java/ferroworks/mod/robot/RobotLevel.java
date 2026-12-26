package ferroworks.mod.robot;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.robot.Fleet;
import ferroworks.core.robot.Flight;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Robot;
import ferroworks.core.robot.Site;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Giants;
import ferroworks.mod.Guide;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.net.Packets;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Connects the robots of one dimension with its blocks and with the players who see them. */
public final class RobotLevel implements Site, Fleet.Listener {
    /** Blocks from which players see robots, and from which they lose sight of them. */
    private static final int NEAR = 96, FAR = 112;
    /** Ticks between two looks for robots that a player has come close to. */
    private static final int LOOK = 20;

    private final ServerLevel level;
    private final FactoryLevel home;
    private final Factory factory;
    private final Fleet fleet;

    /**
     * Everything about an order that only the world understands.
     *
     * @param state what to build
     * @param by    the player who wants it, or nobody for what enemies have destroyed
     */
    private record Plan(BlockState state, Blueprint.Settings settings, Optional<UUID> by, String name) {
        static final Codec<Plan> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("state").forGetter(Plan::state),
                Blueprint.Settings.CODEC.optionalFieldOf("settings", Blueprint.Settings.NONE).forGetter(Plan::settings),
                UUIDUtil.CODEC.optionalFieldOf("by").forGetter(Plan::by),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Plan::name)).apply(i, Plan::new));

        static Plan of(BlockState state, Blueprint.Settings settings, Player by) {
            return new Plan(state, settings, Optional.ofNullable(by).map(Player::getUUID), by == null ? "" : by.getGameProfile().getName());
        }

        byte[] bytes() {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try {
                NbtIo.write((CompoundTag) CODEC.encodeStart(NbtOps.INSTANCE, this).getOrThrow(), new DataOutputStream(bytes));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return bytes.toByteArray();
        }

        /** Null when it cannot be read any more, for example because another mod is gone. */
        static Plan read(byte[] bytes) {
            try {
                return CODEC.parse(NbtOps.INSTANCE, NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)), NbtAccounter.unlimitedHeap())).result().orElse(null);
            } catch (IOException e) {
                return null;
            }
        }
    }

    /** Reading a plan takes long, and robots look at it often. */
    private final Map<Order, Plan> plans = new WeakHashMap<>();
    /** Orders by the chunk and the place. */
    private final Map<Long, Map<Long, Order>> byChunk = new HashMap<>();
    /** True while a robot changes the world, so that nobody else needs to look at what it does. */
    private boolean working;

    // News for clients.
    private final Map<Long, List<Order>> added = new LinkedHashMap<>();
    private final Map<Long, LongList> gone = new LinkedHashMap<>();
    private final Set<Robot> moved = new LinkedHashSet<>();
    private final LongList landed = new LongArrayList();
    /** The robots that each player knows. */
    private final Map<UUID, LongSet> known = new HashMap<>();

    public RobotLevel(ServerLevel level, FactoryLevel home, Factory factory) {
        this.level = level;
        this.home = home;
        this.factory = factory;
        fleet = factory.fleet;
        for (Order o : fleet.orders()) index(o);
        fleet.site = this;
        fleet.listener = this;
    }

    private static long chunk(Order o) {
        return ChunkPos.asLong(Pos.x(o.pos) >> 4, Pos.z(o.pos) >> 4);
    }

    private void index(Order o) {
        byChunk.computeIfAbsent(chunk(o), k -> new LinkedHashMap<>()).put(o.pos, o);
    }

    private Plan plan(Order o) {
        return plans.computeIfAbsent(o, k -> Plan.read(k.plan));
    }

    private int id(Item item) {
        return Content.id(factory.catalog, item);
    }

    // ---- Giving orders ----

    /** True when construction robots come here, from a roboport or from the armour of a player. */
    public boolean reach(BlockPos pos) {
        return fleet.builds(pos.asLong()) || Crew.reaches(level, pos);
    }

    /** Orders in a square around a block that nobody is working on. */
    List<Order> open(BlockPos at, int range) {
        List<Order> found = new ArrayList<>();
        for (int x = at.getX() - range >> 4; x <= at.getX() + range >> 4; x++) for (int z = at.getZ() - range >> 4; z <= at.getZ() + range >> 4; z++) {
            for (Order o : byChunk.getOrDefault(ChunkPos.asLong(x, z), Map.of()).values()) {
                if (o.open(factory.time()) && Crew.within(at, BlockPos.of(o.pos), range)) found.add(o);
            }
        }
        return found;
    }

    public void build(BlockPos pos, BlockState state, Blueprint.Settings settings, Player by) {
        Order old = fleet.order(pos.asLong());
        Plan was = old == null || old.kind != Order.Kind.BUILD ? null : plan(old);
        // A robot may be on its way already.
        if (was != null && was.state == state && was.settings.equals(settings)) return;
        ItemStack cost = Blueprint.cost(state);
        fleet.add(new Order(Order.Kind.BUILD, pos.asLong(), id(cost.getItem()), cost.getCount(), Plan.of(state, settings, by).bytes()));
    }

    /** Builds a machine again that was destroyed. */
    public void rebuild(BlockPos pos, BlockState state, Blueprint.Settings settings) {
        BlockState again = Blueprint.asBuilt(state);
        if (again != null && reach(pos)) build(pos, again, settings, null);
    }

    /** False when nothing here can be taken away. */
    public boolean remove(BlockPos any, Player by) {
        Node n = factory.whole(factory.at(any.asLong()));
        BlockPos pos = n == null ? any : BlockPos.of(n.pos);
        BlockState s = level.getBlockState(pos);
        if (!removable(pos, s)) return false;
        Order old = fleet.order(pos.asLong());
        if (old == null || old.kind != Order.Kind.REMOVE) {
            fleet.add(new Order(Order.Kind.REMOVE, pos.asLong(), id(s.getBlock().asItem()), 1, Plan.of(s, Blueprint.Settings.NONE, by).bytes()));
        }
        return true;
    }

    /** Robots only carry plain items, so they leave alone what can hold anything else. */
    private boolean removable(BlockPos pos, BlockState s) {
        if (s.getBlock() instanceof MachineBlock) return true;
        return !s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity() && s.getDestroySpeed(level, pos) >= 0 && s.getBlock().asItem() != Items.AIR;
    }

    public void upgrade(BlockPos pos, MachineBlock to, Player by) {
        Order old = fleet.order(pos.asLong());
        int item = id(to.asItem());
        if (old != null && old.kind == Order.Kind.UPGRADE && old.item == item) return;
        fleet.add(new Order(Order.Kind.UPGRADE, pos.asLong(), item, 1, Plan.of(to.defaultBlockState(), Blueprint.Settings.NONE, by).bytes()));
    }

    /** Lets robots bring the upgrade cards that this machine still needs. */
    public void fill(BlockPos pos, Blueprint.Settings settings, Player by) {
        fill(pos.asLong(), new Plan(level.getBlockState(pos), settings, Optional.ofNullable(by).map(Player::getUUID), by == null ? "" : by.getGameProfile().getName()));
    }

    private void fill(long pos, Plan plan) {
        if (!(factory.at(pos) instanceof Machine m) || m.proto.slots() == 0 || plan.settings.cards().isEmpty()) return;
        factory.nets();
        Object[] first = new Object[2];
        if (m.cardSlots() > 0) {
            plan.settings.applyCards(factory, m, (item, n) -> {
                if (first[0] == null) {
                    first[0] = item;
                    first[1] = n;
                }
                return 0;
            });
        } else {
            // A big machine takes them as soon as it is complete.
            Map.Entry<String, Integer> any = plan.settings.cards().entrySet().iterator().next();
            first[0] = Content.item(factory.catalog, factory.catalog.items.id(any.getKey()));
            first[1] = any.getValue();
        }
        if (first[0] != null) fleet.add(new Order(Order.Kind.FILL, pos, id((Item) first[0]), (int) first[1], plan.bytes()));
    }

    public boolean cancel(BlockPos pos) {
        return fleet.cancel(pos.asLong());
    }

    /** Somebody else has put a block here. It gets the settings of the one that was ordered. */
    public void placed(BlockPos pos) {
        Order o = working ? null : fleet.order(pos.asLong());
        if (o == null || o.kind != Order.Kind.BUILD) return;
        Plan p = plan(o);
        BlockState there = level.getBlockState(pos);
        if (p == null || !there.is(p.state.getBlock())) return;
        fleet.cancel(o.pos);
        settle(o.pos, p, s -> Block.popResource(level, pos, s));
    }

    /** The machine here is gone. */
    public void removed(BlockPos pos) {
        Order o = working ? null : fleet.order(pos.asLong());
        if (o != null && o.kind != Order.Kind.BUILD) fleet.cancel(o.pos);
    }

    private void settle(long pos, Plan p, java.util.function.Consumer<ItemStack> back) {
        Node n = factory.at(pos);
        if (n == null) return;
        p.settings.apply(factory, n, back);
        home.show(n);
        fill(pos, p);
    }

    // ---- Carrying them out ----

    @Override
    public boolean there(long pos) {
        return level.isLoaded(BlockPos.of(pos));
    }

    @Override
    public void drop(long pos, int item, int count) {
        home.pop(BlockPos.of(pos), item, count);
    }

    @Override
    public Result look(Order o) {
        BlockPos pos = BlockPos.of(o.pos);
        if (!level.isLoaded(pos)) return Result.LATER;
        Plan p = plan(o);
        BlockState there = level.getBlockState(pos);
        if (p == null || level.isOutsideBuildHeight(pos)) return Result.POINTLESS;
        return switch (o.kind) {
            case BUILD -> Blueprint.built(there, p.state) ? Result.POINTLESS
                    : there.canBeReplaced() && p.state.canSurvive(level, pos) && level.isUnobstructed(p.state, pos, CollisionContext.empty())
                            && Giants.fits(level, p.state, pos, null) ? Result.DONE : Result.LATER;
            case REMOVE -> removable(pos, there) && id(there.getBlock().asItem()) == o.item ? Result.DONE : Result.POINTLESS;
            case UPGRADE -> p.state.getBlock() instanceof MachineBlock to && factory.at(o.pos) != null && to.proto.replaces(factory.at(o.pos).proto) ? Result.DONE : Result.POINTLESS;
            case FILL -> {
                if (!(factory.at(o.pos) instanceof Machine m) || m.proto.slots() == 0) yield Result.POINTLESS;
                factory.nets();
                yield m.cardSlots() == 0 ? Result.LATER : m.cards.total() < m.cardSlots() ? Result.DONE : Result.POINTLESS;
            }
        };
    }

    @Override
    public Result work(Order o, Node.ItemSink back) {
        Result now = look(o);
        if (now != Result.DONE) return now;
        working = true;
        try {
            return switch (o.kind) {
                case BUILD -> build(o, plan(o), back);
                case REMOVE -> remove(o, plan(o), back);
                case UPGRADE -> upgrade(o, plan(o), back);
                case FILL -> fill(o, plan(o), back);
            };
        } finally {
            working = false;
        }
    }

    /** Stands for whoever gave the order when mods that protect land ask. */
    private ServerPlayer worker(Plan p) {
        return FakePlayerFactory.get(level, new GameProfile(p.by.get(), p.name));
    }

    private Result build(Order o, Plan p, Node.ItemSink back) {
        BlockPos pos = BlockPos.of(o.pos);
        if (!BlueprintItem.build(level, p.by.isEmpty() ? null : worker(p), pos, p.state)) return Result.POINTLESS;
        SoundType sound = p.state.getSoundType(level, pos, null);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        settle(o.pos, p, s -> back.accept(id(s.getItem()), s.getCount()));
        Guide.ROBOT_BUILDS.reach(level, pos, NEAR);
        return Result.DONE;
    }

    private Result remove(Order o, Plan p, Node.ItemSink back) {
        BlockPos pos = BlockPos.of(o.pos);
        BlockState s = level.getBlockState(pos);
        if (p.by.isPresent() && NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, s, worker(p))).isCanceled()) return Result.POINTLESS;
        Node n = factory.at(o.pos);
        if (n != null) {
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(s));
            home.take(n, back);
            return Result.DONE;
        }
        List<ItemStack> drops = Block.getDrops(s, level, pos, null, null, new ItemStack(Items.NETHERITE_PICKAXE));
        level.destroyBlock(pos, false);
        for (ItemStack d : drops) {
            if (d.isComponentsPatchEmpty()) back.accept(id(d.getItem()), d.getCount());
            else Block.popResource(level, pos, d);
        }
        return Result.DONE;
    }

    private Result upgrade(Order o, Plan p, Node.ItemSink back) {
        BlockPos pos = BlockPos.of(o.pos);
        if (p.by.isPresent() && EventHooks.onBlockPlace(worker(p), BlockSnapshot.create(level.dimension(), level, pos), Direction.UP)) return Result.POINTLESS;
        Node n = factory.at(o.pos);
        int old = id(Content.MACHINES.get(n.proto.name()).asItem());
        home.replace(n, (MachineBlock) p.state.getBlock(), back);
        back.accept(old, 1);
        SoundType sound = p.state.getSoundType(level, pos, null);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        return Result.DONE;
    }

    private Result fill(Order o, Plan p, Node.ItemSink back) {
        Machine m = (Machine) factory.at(o.pos);
        int put = m.addCards(factory, o.item, o.count);
        if (put < o.count) back.accept(o.item, o.count - put);
        fill(o.pos, p);
        return Result.DONE;
    }

    // ---- News ----

    @Override
    public void ordered(Order o) {
        index(o);
        added.computeIfAbsent(chunk(o), k -> new ArrayList<>()).add(o);
    }

    @Override
    public void closed(Order o) {
        Map<Long, Order> there = byChunk.get(chunk(o));
        if (there != null && there.remove(o.pos) != null && there.isEmpty()) byChunk.remove(chunk(o));
        List<Order> news = added.get(chunk(o));
        if (news != null) news.remove(o);
        gone.computeIfAbsent(chunk(o), k -> new LongArrayList()).add(o.pos);
        plans.remove(o);
    }

    @Override
    public void mended(Node n) {
        home.showDamage(n, n.damage == 0);
    }

    @Override
    public void flew(Robot r) {
        moved.add(r);
    }

    @Override
    public void landed(Robot r) {
        moved.remove(r);
        landed.add(r.id);
    }

    private Packets.Orders packet(Collection<Order> orders, LongList gone) {
        List<Packets.Orders.Info> list = new ArrayList<>(orders.size());
        for (Order o : orders) {
            Plan p = plan(o);
            if (p != null && o.kind != Order.Kind.FILL) list.add(new Packets.Orders.Info(o.pos, o.kind, p.state));
        }
        return new Packets.Orders(list, gone.toLongArray());
    }

    /** A player sees this chunk from now on. */
    public void watched(ServerPlayer player, ChunkPos pos) {
        Map<Long, Order> there = byChunk.get(pos.toLong());
        if (there != null) PacketDistributor.sendToPlayer(player, packet(there.values(), new LongArrayList()));
    }

    public void sync() {
        Set<Long> chunks = new LinkedHashSet<>(gone.keySet());
        chunks.addAll(added.keySet());
        for (long c : chunks) {
            PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(c), packet(added.getOrDefault(c, List.of()), gone.getOrDefault(c, new LongArrayList())));
        }
        added.clear();
        gone.clear();
        boolean all = factory.time() % LOOK == 0;
        if (all) known.keySet().retainAll(level.players().stream().map(Player::getUUID).toList());
        if (all || !moved.isEmpty() || !landed.isEmpty()) for (ServerPlayer p : level.players()) tell(p, all);
        moved.clear();
        landed.clear();
    }

    private void tell(ServerPlayer p, boolean all) {
        LongSet knows = known.computeIfAbsent(p.getUUID(), k -> new LongOpenHashSet());
        List<Packets.Flights.Info> news = new ArrayList<>();
        LongList lost = new LongArrayList();
        for (long id : landed) if (knows.remove(id)) lost.add(id);
        for (Robot r : all ? fleet.robots() : moved) {
            boolean knew = knows.contains(r.id);
            if (near(p, r.flight(), knew ? FAR : NEAR)) {
                if (knew && !moved.contains(r)) continue;
                knows.add(r.id);
                news.add(Packets.Flights.of(factory, r));
            } else if (knew) {
                knows.remove(r.id);
                lost.add(r.id);
            }
        }
        if (!news.isEmpty() || !lost.isEmpty()) PacketDistributor.sendToPlayer(p, new Packets.Flights(news, lost.toLongArray()));
    }

    /** Whether any part of the way, seen from above, is this close to a player. */
    private static boolean near(Player p, Flight w, double range) {
        double dx = w.x1() - w.x0(), dz = w.z1() - w.z0(), far = dx * dx + dz * dz, px = p.getX() - w.x0(), pz = p.getZ() - w.z0();
        double at = far < 1E-6 ? 0 : Math.clamp((px * dx + pz * dz) / far, 0, 1), x = px - dx * at, z = pz - dz * at;
        return x * x + z * z < range * range;
    }
}
