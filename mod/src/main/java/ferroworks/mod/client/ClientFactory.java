package ferroworks.mod.client;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Research;
import ferroworks.core.belt.Belt;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.mod.ClientHooks;
import ferroworks.mod.Content;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.Technology;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;

import java.util.LinkedHashSet;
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

    /** What the server last told about research. */
    final Research research = new Research();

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
            if (n instanceof Inserter arm) {
                arm.show(i.held(), i.phase());
                inserters.add(arm);
            }
        }
    }

    private void forget(Node n) {
        if (n == null) return;
        factory.remove(n, (item, count) -> {});
        Set<Node> there = byChunk.get(chunk(n));
        if (there != null) there.remove(n);
        if (n instanceof Inserter arm) inserters.remove(arm);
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
            if (factory().byId(i.id()) instanceof Inserter arm) arm.show(i.held(), i.phase());
        }
    }

    void tick() {
        if (factory == null) return;
        factory.belts.tick();
        for (Inserter i : inserters) i.swing();
    }
}
