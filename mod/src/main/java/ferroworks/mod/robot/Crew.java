package ferroworks.mod.robot;

import ferroworks.core.Factory;
import ferroworks.core.node.Node;
import ferroworks.core.robot.Flight;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Site;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.armor.Armory;
import ferroworks.mod.armor.Charge;
import ferroworks.mod.armor.Grid;
import ferroworks.mod.armor.SuitItem;
import ferroworks.mod.net.Packets;
import ferroworks.mod.swarm.RepairItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The construction robots of a player with a personal roboport. They come out of the inventory, take what they build with
 * them, and bring back what they have taken away. The robots of roboports in the world belong to the fleet of the factory.
 */
public final class Crew {
    private static final int LOOK = 10, STARTS = 4, RETRY = 40;
    /** Kilojoules for a job, and for each block of the way there. */
    private static final int JOB = 100, BLOCK = 20;
    private static final int MEND_TIME = 10;
    /** After so many tries to catch up with the player, or from so far away, a robot is just there. */
    private static final int TRIES = 8;
    private static final double LOST = 64;

    /** Robots of the fleet count upwards from 1, so these never meet them. */
    private static long lastId;

    private enum Step { SITE, MEND, HOME }

    private static final class Bot {
        final long id = --lastId;
        final Order order;
        final long mend;
        /** In creative mode everything comes from nowhere. */
        final boolean free;
        final Map<Item, Integer> cargo = new LinkedHashMap<>();
        Step step;
        Flight flight;
        int tries;

        Bot(Order order, long mend, boolean free) {
            this.order = order;
            this.mend = mend;
            this.free = free;
            step = mend == 0 ? Step.SITE : Step.MEND;
        }

        void put(Item item, int n) {
            if (item != net.minecraft.world.item.Items.AIR && n > 0) cargo.merge(item, n, Integer::sum);
        }
    }

    private final List<Bot> bots = new ArrayList<>();
    /** What was in the air when the player was saved. */
    private final List<ItemStack> owed = new ArrayList<>();
    private ServerLevel level;
    private int reach;

    public static Crew of(Player p) {
        return p.getData(Armory.CREW.get());
    }

    /** True when the robots of a player come to this block. */
    static boolean reaches(ServerLevel level, BlockPos pos) {
        for (ServerPlayer p : level.players()) {
            int reach = of(p).reach;
            if (reach > 0 && within(p.blockPosition(), pos, reach)) return true;
        }
        return false;
    }

    static boolean within(BlockPos at, BlockPos pos, int range) {
        return Math.abs(at.getX() - pos.getX()) <= range && Math.abs(at.getZ() - pos.getZ()) <= range && Math.abs(at.getY() - pos.getY()) <= range * 2;
    }

    public int flying() {
        return bots.size();
    }

    // ---- Saving ----

    public static final IAttachmentSerializer<ListTag, Crew> SAVED = new IAttachmentSerializer<>() {
        @Override
        public Crew read(IAttachmentHolder holder, ListTag tag, HolderLookup.Provider registries) {
            Crew c = new Crew();
            for (Tag t : tag) ItemStack.parse(registries, t).ifPresent(c.owed::add);
            return c;
        }

        @Override
        public ListTag write(Crew c, HolderLookup.Provider registries) {
            List<ItemStack> all = new ArrayList<>(c.owed);
            for (Bot b : c.bots) all.addAll(contents(b));
            if (all.isEmpty()) return null;
            ListTag tag = new ListTag();
            for (ItemStack s : all) tag.add(s.save(registries));
            return tag;
        }
    };

    /** The robot itself and everything that it carries. */
    private static List<ItemStack> contents(Bot b) {
        List<ItemStack> all = new ArrayList<>();
        if (b.free) return all;
        all.add(Robots.CONSTRUCTION.toStack());
        b.cargo.forEach((item, n) -> {
            for (int left = n; left > 0; left -= item.getDefaultMaxStackSize()) all.add(new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize())));
        });
        return all;
    }

    // ---- Inventory ----

    private static boolean plain(ItemStack s, Item item) {
        return s.is(item) && s.isComponentsPatchEmpty();
    }

    private static int count(Player p, Item item) {
        int n = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (plain(inv.getItem(i), item)) n += inv.getItem(i).getCount();
        return n;
    }

    private static void take(Player p, Item item, int n) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            if (!plain(inv.getItem(i), item)) continue;
            int some = Math.min(n, inv.getItem(i).getCount());
            inv.getItem(i).shrink(some);
            n -= some;
        }
        inv.setChanged();
    }

    private static void give(ServerPlayer p, List<ItemStack> all) {
        for (ItemStack s : all) if (!p.getInventory().add(s) || !s.isEmpty()) p.drop(s, false);
    }

    private static ItemStack kit(Player p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).getItem() instanceof RepairItem) return inv.getItem(i);
        return ItemStack.EMPTY;
    }

    // ---- Work ----

    public void tick(ServerPlayer p, ItemStack suit, Grid grid) {
        if (!owed.isEmpty()) {
            List<ItemStack> all = List.copyOf(owed);
            owed.clear();
            give(p, all);
        }
        if (level != p.serverLevel()) {
            home(p);
            level = p.serverLevel();
        }
        reach = grid.robots() == 0 ? 0 : grid.reach();
        if (bots.isEmpty() && reach == 0) return;
        long now = level.getGameTime();
        for (Bot b : List.copyOf(bots)) if (now >= b.flight.end()) arrive(p, b, now);
        if (reach > 0 && p.tickCount % LOOK == 0 && p.mayBuild()) start(p, suit, grid, now);
    }

    private void start(ServerPlayer p, ItemStack suit, Grid grid, long now) {
        FactoryLevel home = FactoryLevel.get(level);
        Factory f = home.factory;
        boolean free = p.hasInfiniteMaterials();
        int most = Math.min(STARTS, grid.robots() - bots.size());
        if (!free) most = Math.min(most, count(p, Robots.CONSTRUCTION.get()));
        if (most <= 0) return;
        List<Order> orders = home.robots.open(p.blockPosition(), reach);
        orders.sort(Comparator.comparingDouble(o -> BlockPos.of(o.pos).distSqr(p.blockPosition())));
        // Counting the inventory again for each of thousands of orders would take long.
        Set<Integer> missing = new HashSet<>();
        for (Order o : orders) {
            if (most == 0) return;
            boolean brings = o.kind != Order.Kind.REMOVE;
            Item item = Content.item(f.catalog, o.item);
            if (brings && !free) {
                if (missing.contains(o.item)) continue;
                if (count(p, item) < o.count) {
                    missing.add(o.item);
                    continue;
                }
            }
            Site.Result can = home.robots.look(o);
            if (can == Site.Result.POINTLESS) f.fleet.cancel(o.pos);
            if (can != Site.Result.DONE) continue;
            Vec3 at = above(o.pos);
            if (!pay(p, suit, at)) return;
            Bot b = new Bot(o, 0, free);
            if (brings) {
                if (!free) take(p, item, o.count);
                b.put(item, o.count);
            }
            send(p, b, at, now);
            o.hold(f.time() + b.flight.ticks() + RETRY);
            most--;
        }
        if (most == 0 || !free && kit(p).isEmpty()) return;
        for (Node n : List.copyOf(f.fleet.damaged())) {
            if (most == 0) return;
            if (!within(p.blockPosition(), BlockPos.of(n.pos), reach) || !pay(p, suit, above(n.pos))) continue;
            if (!f.fleet.claim(n)) continue;
            send(p, new Bot(null, n.id, free), above(n.pos), now);
            most--;
        }
    }

    private static Vec3 above(long pos) {
        return Vec3.atCenterOf(BlockPos.of(pos)).add(0, 0.9, 0);
    }

    private static Vec3 port(Player p) {
        return p.position().add(0, p.getBbHeight() * 0.8, 0);
    }

    private static boolean pay(ServerPlayer p, ItemStack suit, Vec3 to) {
        Charge c = SuitItem.charge(suit);
        int cost = JOB + (int) (BLOCK * to.distanceTo(p.position()));
        if (c.energy() < cost) return false;
        suit.set(Armory.CHARGE.get(), c.energy(c.energy() - cost));
        return true;
    }

    private void send(ServerPlayer p, Bot b, Vec3 to, long now) {
        if (!b.free) take(p, Robots.CONSTRUCTION.get(), 1);
        bots.add(b);
        fly(p, b, port(p), to, now);
        level.playSound(null, p.blockPosition(), SoundEvents.BEEHIVE_EXIT, SoundSource.PLAYERS, 0.5F, 1.6F);
    }

    private void fly(ServerPlayer p, Bot b, Vec3 from, Vec3 to, long now) {
        double speed = FactoryLevel.get(level).factory.fleet.builderSpeed() * (1 + b.tries * 0.7);
        int ticks = Math.max(6, (int) Math.ceil(from.distanceTo(to) / speed));
        double top = Math.max(from.y, to.y) + Math.min(2, from.distanceTo(to) / 6);
        b.flight = new Flight(from.x, from.y, from.z, to.x, to.y, to.z, top, now, ticks);
        tell(p, b);
    }

    private void tell(ServerPlayer p, Bot b) {
        Flight f = b.flight;
        int load = b.cargo.isEmpty() ? 0 : BuiltInRegistries.ITEM.getId(b.cargo.keySet().iterator().next());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Packets.Flights(List.of(new Packets.Flights.Info(b.id, true, false, load,
                new Flight(f.x0(), f.y0(), f.z0(), f.x1(), f.y1(), f.z1(), f.top(), 0, f.ticks()))), new long[0]));
    }

    private void arrive(ServerPlayer p, Bot b, long now) {
        FactoryLevel home = FactoryLevel.get(level);
        Factory f = home.factory;
        Vec3 here = new Vec3(b.flight.x1(), b.flight.y1(), b.flight.z1());
        switch (b.step) {
            case SITE -> work(home, b);
            case MEND -> {
                Node n = f.byId(b.mend);
                ItemStack kit = kit(p);
                if (n != null && n.damage > 0 && (b.free || !kit.isEmpty()) && home.repair(BlockPos.of(n.pos), RepairItem.POINTS)) {
                    if (!b.free) kit.hurtAndBreak(1, level, p, i -> {});
                    if (n.damage > 0) {
                        b.flight = new Flight(here.x, here.y, here.z, here.x, here.y, here.z, here.y, now, MEND_TIME);
                        return;
                    }
                    level.playSound(null, BlockPos.of(n.pos), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.4F, 1.3F);
                }
                f.fleet.release(b.mend);
            }
            case HOME -> {
                if (port(p).distanceTo(here) < 2.5 || b.tries > TRIES) {
                    land(p, b);
                    return;
                }
                b.tries++;
            }
        }
        b.step = Step.HOME;
        if (port(p).distanceTo(here) > LOST) land(p, b);
        else fly(p, b, here, port(p), now);
    }

    private void work(FactoryLevel home, Bot b) {
        Factory f = home.factory;
        Order o = b.order;
        if (f.fleet.order(o.pos) != o || o.taken()) return;
        Site.Result result = home.robots.work(o, (item, n) -> b.put(Content.item(f.catalog, item), n));
        if (result == Site.Result.DONE && o.kind != Order.Kind.REMOVE) {
            b.cargo.computeIfPresent(Content.item(f.catalog, o.item), (item, n) -> n > o.count ? n - o.count : null);
        }
        if (result == Site.Result.LATER) o.hold(f.time() + RETRY);
        // It may have been followed by another order for the same block.
        else if (f.fleet.order(o.pos) == o) f.fleet.cancel(o.pos);
    }

    private void land(ServerPlayer p, Bot b) {
        bots.remove(b);
        PacketDistributor.sendToPlayersInDimension(level, new Packets.Flights(List.of(), new long[]{b.id}));
        give(p, contents(b));
    }

    /** All robots are back at once, wherever they are. */
    public void home(ServerPlayer p) {
        if (bots.isEmpty()) return;
        Factory f = FactoryLevel.get(level).factory;
        for (Bot b : List.copyOf(bots)) {
            if (b.step == Step.SITE) b.order.hold(0);
            if (b.step == Step.MEND) f.fleet.release(b.mend);
            land(p, b);
        }
    }
}
