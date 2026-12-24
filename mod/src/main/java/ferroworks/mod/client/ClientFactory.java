package ferroworks.mod.client;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Research;
import ferroworks.core.belt.Belt;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Turret;
import ferroworks.mod.ClientHooks;
import ferroworks.mod.Content;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.Technology;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * The part of the server's factory that this client can see. Belts and arms move here by themselves, and the
 * server only sends corrections. Machines do not run. Items are registry numbers, not ids of the catalog.
 */
final class ClientFactory implements ClientHooks.Receiver {
    static final ClientFactory INSTANCE = new ClientFactory();

    private Factory factory;
    private final Long2ObjectMap<Set<Node>> byChunk = new Long2ObjectOpenHashMap<>();
    final Set<Inserter> inserters = new LinkedHashSet<>();
    final Set<BeltNode> splitters = new LinkedHashSet<>();
    final Set<Turret> turrets = new LinkedHashSet<>();
    final Set<Pumpjack> pumpjacks = new LinkedHashSet<>();

    /** What the server last told about research. */
    final Research research = new Research();

    /** What a turret on this client points at. */
    static final class Aim {
        int entity;
        Vec3 at;
        /** Client tick of the last shot. */
        long shot;
    }

    final Map<Turret, Aim> aims = new LinkedHashMap<>();
    long ticks;

    @Override
    public void aims(Packets.Aims p) {
        for (Packets.Aims.Info i : p.aims()) {
            if (!(factory().byId(i.turret()) instanceof Turret t)) continue;
            Aim a = aims.computeIfAbsent(t, k -> new Aim());
            a.entity = i.entity();
            a.at = i.at();
            a.shot = ticks;
        }
    }

    @Override
    public void meter(Packets.Meter p) {
        Minecraft.getInstance().setScreen(new MeterScreen(p));
    }

    @Override
    public void research(Packets.ResearchState p, RegistryAccess registries) {
        Technology.load(research, registries);
        research.restore(p.done(), p.progress(), p.queue());
    }

    Factory factory() {
        if (factory == null) factory = new Factory(Content.newCatalog());
        return factory;
    }

    void clear() {
        factory = null;
        byChunk.clear();
        inserters.clear();
        splitters.clear();
        turrets.clear();
        pumpjacks.clear();
        aims.clear();
    }

    private static long chunk(Node n) {
        return ChunkPos.asLong(Pos.x(n.pos) >> 4, Pos.z(n.pos) >> 4);
    }

    @Override
    public void nodes(Packets.Nodes p) {
        Factory f = factory();
        for (long id : p.gone()) forget(f.byId(id));
        for (Packets.Nodes.Info i : p.added()) {
            forget(f.byId(i.id()));
            Node n = f.create(i.id(), f.catalog.protos.get(i.proto()), i.pos(), i.dir(), i.exit());
            forget(f.at(n.pos));
            f.add(n);
            byChunk.computeIfAbsent(chunk(n), k -> new LinkedHashSet<>()).add(n);
            if (n instanceof Turret t) turrets.add(t);
            if (n instanceof Pumpjack j) pumpjacks.add(j);
            if (n instanceof Inserter arm) {
                arm.show(i.held(), i.phase());
                inserters.add(arm);
            }
            if (n instanceof BeltNode b && b.isSplitter()) {
                set(b, i.held(), i.phase());
                splitters.add(b);
            }
        }
    }

    private static void set(BeltNode splitter, int filter, int first) {
        splitter.setFilter(filter);
        splitter.belt.setFirst(first);
    }

    private void forget(Node n) {
        if (n == null) return;
        factory.remove(n, (item, count) -> {});
        Set<Node> there = byChunk.get(chunk(n));
        if (there != null) there.remove(n);
        if (n instanceof Inserter arm) inserters.remove(arm);
        if (n instanceof BeltNode b) splitters.remove(b);
        if (n instanceof Pumpjack j) pumpjacks.remove(j);
        if (n instanceof Turret t) {
            turrets.remove(t);
            aims.remove(t);
        }
    }

    void unload(ChunkPos pos) {
        Set<Node> there = byChunk.remove(pos.toLong());
        if (there != null) for (Node n : there) forget(n);
    }

    @Override
    public void lines(Packets.Lines p) {
        Factory f = factory();
        for (Packets.Lines.Info i : p.lines()) {
            Belt front = f.belts.at(i.front());
            if (front != null) f.belts.showLine(front, i.tiles(), i.lanes());
        }
    }

    @Override
    public void arms(Packets.Arms p) {
        for (Packets.Arms.Info i : p.arms()) {
            Node n = factory().byId(i.id());
            if (n instanceof Inserter arm) arm.show(i.held(), i.phase());
            if (n instanceof BeltNode b) set(b, i.held(), i.phase());
        }
    }

    void tick() {
        ticks++;
        if (factory == null) return;
        factory.belts.tick();
        for (Inserter i : inserters) i.swing();
    }
}
