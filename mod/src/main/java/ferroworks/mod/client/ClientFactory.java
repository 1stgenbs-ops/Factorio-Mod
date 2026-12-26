package ferroworks.mod.client;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Research;
import ferroworks.core.belt.Belt;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.Turret;
import ferroworks.core.robot.Flight;
import ferroworks.core.robot.Roboport;
import ferroworks.mod.Bodies;
import ferroworks.mod.ClientHooks;
import ferroworks.mod.Content;
import ferroworks.mod.net.Packets;
import ferroworks.mod.research.Technology;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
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
    /** Small centrifuges, whose hub turns while they work. */
    final Set<Crafter> centrifuges = new LinkedHashSet<>();

    /** What the server last told about research. */
    final Research research = new Research();
    /** Labs that have electricity, and what they do together in thousandths of a simple lab. */
    int labs;
    long strength;

    /** Seconds until this technology is finished, by all labs together or by a simple one when there is none. */
    long secondsFor(Research.Tech t) {
        long left = research.total(t) - research.progress().getOrDefault(t.name(), 0L);
        return (long) Math.ceil((double) left / Research.UNIT * t.seconds() * 1000 / (strength > 0 ? strength : 1000));
    }

    /**
     * Flames, embers and smoke along the arc of every flamethrower turret that sprays, and sparks where a laser beam
     * hits, once per client tick.
     */
    private void turretParticles() {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        RandomSource r = level.random;
        for (Turret t : turrets) {
            boolean flame = t instanceof FlameTurret, laser = t instanceof LaserTurret;
            if (!flame && !laser) continue;
            Aim a = aims.get(t);
            if (!FactoryRenderer.streaming(a)) continue;
            Entity e = a.entity == 0 ? null : level.getEntity(a.entity);
            if (e instanceof LivingEntity living && !living.isAlive()) continue;
            Vec3 to = e == null ? a.at : e.getBoundingBox().getCenter();
            Vec3 from = new Vec3(Pos.x(t.pos) + 0.5, Pos.y(t.pos) + 0.82, Pos.z(t.pos) + 0.5);
            Vec3 way = to.subtract(from);
            double far = way.length();
            if (far < 0.8) continue;
            if (laser) {
                // Sparks fly off the spot where the beam hits.
                for (int i = 0; i < 2; i++) {
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, (r.nextDouble() - 0.5) * 0.25,
                            r.nextDouble() * 0.15, (r.nextDouble() - 0.5) * 0.25);
                }
                continue;
            }
            Vec3 dir = way.scale(1 / far);
            double flat = Math.max(1E-3, Math.sqrt(dir.x * dir.x + dir.z * dir.z));
            double sx = -dir.z / flat, sz = dir.x / flat;
            double lob = Math.min(1.6, 0.05 * far * far / 4 + 0.12 * far);
            Vec3 nozzle = from.add(dir.scale(0.7));
            // Flames travel from the nozzle towards the target, a few new ones every tick.
            for (int i = 0; i < 7; i++) {
                double t0 = r.nextDouble();
                double d = 0.7 + (far - 0.7) * t0, arc = 4 * t0 * (1 - t0);
                double off = (r.nextDouble() - 0.5) * 0.25 * t0;
                Vec3 p = from.add(dir.scale(d)).add(sx * off, lob * arc + (r.nextDouble() - 0.5) * 0.15 * t0, sz * off);
                double speed = 0.35 + r.nextDouble() * 0.2;
                Vec3 v = dir.scale(speed);
                level.addParticle(i % 3 == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME, p.x, p.y, p.z,
                        v.x, v.y + 0.02 + 0.08 * (1 - t0), v.z);
            }
            if (r.nextInt(2) == 0) {
                double t0 = 0.3 + r.nextDouble() * 0.7, d = 0.7 + (far - 0.7) * t0;
                Vec3 p = from.add(dir.scale(d)).add(0, lob * 4 * t0 * (1 - t0), 0);
                level.addParticle(ParticleTypes.SMOKE, p.x, p.y + 0.1, p.z, dir.x * 0.05, 0.03, dir.z * 0.05);
            }
            if (r.nextInt(6) == 0) level.addParticle(ParticleTypes.LAVA, nozzle.x, nozzle.y, nozzle.z, dir.x * 0.3, 0.1, dir.z * 0.3);
            // Flames and embers linger where the stream lands.
            for (int i = 0; i < 3; i++) {
                level.addParticle(i == 0 ? ParticleTypes.FLAME : ParticleTypes.SMALL_FLAME, to.x + (r.nextDouble() - 0.5) * 0.8,
                        to.y - 0.3 + r.nextDouble() * 0.5, to.z + (r.nextDouble() - 0.5) * 0.8, (r.nextDouble() - 0.5) * 0.04, 0.03, (r.nextDouble() - 0.5) * 0.04);
            }
            if (r.nextInt(4) == 0) level.addParticle(ParticleTypes.LAVA, to.x, to.y, to.z, 0, 0, 0);
            if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, to.x, to.y + 0.3, to.z, 0, 0.04, 0);
        }
    }

    /** What a turret on this client points at. */
    static final class Aim {
        int entity;
        Vec3 at;
        /** Client tick of the last shot. */
        long shot;
    }

    final Map<Turret, Aim> aims = new LinkedHashMap<>();
    /** The big machines around, by the place of their control block. */
    final Map<Long, BigLook> big = new LinkedHashMap<>();
    /** Those that are complete. Chunks are drawn on other threads, so neither the list nor what is in it ever changes. */
    private volatile List<Body> formed = List.of();
    long ticks;

    /** A robot in the air. */
    static final class Bot {
        final Packets.Flights.Info info;
        /** With a start in ticks of this client. */
        final Flight flight;
        /** Where it looks to. */
        float yaw;

        Bot(Packets.Flights.Info info, Flight flight, float yaw) {
            this.info = info;
            this.flight = flight;
            this.yaw = yaw;
        }
    }

    final Map<Long, Bot> robots = new LinkedHashMap<>();
    /** What construction robots shall do, by chunk and place. */
    final Map<Long, Map<Long, Packets.Orders.Info>> orders = new LinkedHashMap<>();
    final Set<Roboport> roboports = new LinkedHashSet<>();

    public Packets.Trains trains = new Packets.Trains(java.util.List.of());
    public Packets.Rockets rockets = new Packets.Rockets(java.util.List.of());

    @Override
    public void rockets(Packets.Rockets p) {
        rockets = p;
    }
    /** When the last train positions came, in client ticks. */
    public long trainsAt;

    @Override
    public void trains(Packets.Trains p) {
        trains = p;
        trainsAt = ticks;
    }

    @Override
    public void trainState(Packets.TrainState p) {
        TrainScreen.state = p;
    }

    @Override
    public void flights(Packets.Flights p) {
        for (long id : p.gone()) robots.remove(id);
        for (Packets.Flights.Info i : p.flew()) {
            Flight f = i.flight();
            Bot was = robots.get(i.id());
            robots.put(i.id(), new Bot(i, new Flight(f.x0(), f.y0(), f.z0(), f.x1(), f.y1(), f.z1(), f.top(), f.start() + ticks, f.ticks()),
                    was == null ? (float) Math.atan2(f.z1() - f.z0(), f.x1() - f.x0()) : was.yaw));
        }
    }

    @Override
    public void orders(Packets.Orders p) {
        for (long pos : p.gone()) {
            Map<Long, Packets.Orders.Info> there = orders.get(chunk(pos));
            if (there != null && there.remove(pos) != null && there.isEmpty()) orders.remove(chunk(pos));
        }
        for (Packets.Orders.Info i : p.added()) orders.computeIfAbsent(chunk(i.pos()), k -> new LinkedHashMap<>()).put(i.pos(), i);
    }

    @Override
    public void beams(Packets.Beams p) {
        ArmorClient.beams(p);
    }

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
    public void preview(Packets.Preview p) {
        Hologram.accept(p);
    }

    @Override
    public void big(Packets.Big p) {
        for (Packets.Big.Info i : p.machines()) {
            if (!(factory().at(i.control()) instanceof Big b) || b.body() == null) continue;
            b.body().show(i.size(), i.corner());
            BigLook was = big.get(i.control()), now = was;
            if (was == null || !was.info.size().equals(i.size()) || was.info.corner() != i.corner()) now = new BigLook(new Body(b.body().control, i.size(), i.corner()), i);
            boolean changes = was != now || was.info.complete() != i.complete();
            if (was != null && !was.info.complete() && i.complete()) now.since = ticks;
            now.info = i;
            big.put(i.control(), now);
            if (!changes) continue;
            reform();
            if (was != null) redraw(was.body);
            redraw(now.body);
        }
    }

    private void reform() {
        formed = big.values().stream().filter(l -> l.info.complete()).map(l -> l.body).toList();
    }

    /** Blocks of a complete machine look different, so their chunks have to be drawn again. */
    private static void redraw(Body b) {
        AABB box = Bodies.box(b);
        Minecraft.getInstance().levelRenderer.setBlocksDirty((int) box.minX, (int) box.minY, (int) box.minZ, (int) box.maxX, (int) box.maxY, (int) box.maxZ);
    }

    /** The complete machine that this block is a part of, or null. Any thread may ask. */
    Body formedAt(long pos) {
        for (Body b : formed) if (b.covers(pos)) return b;
        return null;
    }

    /** Circuit wires to draw: a, b, and side and colour bits. */
    public long[] circuitWires = new long[0];
    public int circuitRevision;
    /** What the open machine window last heard about circuits. */
    public Packets.CircuitState circuitState;

    @Override
    public void circuitWires(Packets.CircuitWires p) {
        circuitWires = p.wires();
        circuitRevision++;
    }

    @Override
    public void circuitState(Packets.CircuitState p) {
        circuitState = p;
    }

    @Override
    public void meter(Packets.Meter p) {
        Minecraft.getInstance().setScreen(new MeterScreen(p));
    }

    @Override
    public void research(Packets.ResearchState p, RegistryAccess registries) {
        Technology.load(research, registries);
        research.restore(p.done(), p.progress(), p.queue(), p.levels());
        labs = p.labs();
        strength = p.strength();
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
        centrifuges.clear();
        aims.clear();
        big.clear();
        robots.clear();
        orders.clear();
        roboports.clear();
        reform();
    }

    private static long chunk(Node n) {
        return chunk(n.pos);
    }

    private static long chunk(long pos) {
        return ChunkPos.asLong(Pos.x(pos) >> 4, Pos.z(pos) >> 4);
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
            if (n instanceof Pumpjack j && !j.proto.isControl()) pumpjacks.add(j);
            if (n instanceof Crafter k && k.proto.name().equals("centrifuge")) centrifuges.add(k);
            if (n instanceof Roboport r) roboports.add(r);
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
        BigLook look = n instanceof Big ? big.remove(n.pos) : null;
        if (look != null) {
            reform();
            redraw(look.body);
        }
        if (n instanceof Inserter arm) inserters.remove(arm);
        if (n instanceof BeltNode b) splitters.remove(b);
        if (n instanceof Pumpjack j) pumpjacks.remove(j);
        if (n instanceof Crafter k) centrifuges.remove(k);
        if (n instanceof Roboport r) roboports.remove(r);
        if (n instanceof Turret t) {
            turrets.remove(t);
            aims.remove(t);
        }
    }

    void unload(ChunkPos pos) {
        orders.remove(pos.toLong());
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
        turretParticles();
        factory.belts.tick();
        for (Inserter i : inserters) i.swing();
        for (BigLook l : big.values()) l.tick(ticks);
    }
}
