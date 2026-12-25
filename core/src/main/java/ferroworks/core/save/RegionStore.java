package ferroworks.core.save;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Stack;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Node;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.CRC32;

/**
 * Saves a factory as one file per 512x512 blocks plus a manifest that lists the current files.
 *
 * <p>Region files are never overwritten. A save writes the changed regions under new names, then replaces
 * the manifest in one atomic step, so a crash at any moment leaves either the old or the new save, never a
 * mixture. The save before the last one is kept as a fallback for damaged files.
 */
public class RegionStore {
    private static final int MAGIC = 0x46455257;
    public static final int VERSION = 14;
    private static final int SHIFT = 9;
    private static final String MANIFEST = "manifest.bin", FALLBACK = "manifest.old.bin";

    private record Entry(long generation, int crc) {}

    /** Outcome of a load, for the log. */
    public record Report(boolean usedFallback, List<String> problems) {}

    private final Path dir;
    /** Regions in the current manifest, by packed region position. */
    private Map<Long, Entry> current = new TreeMap<>();
    private long generation;

    public RegionStore(Path dir) {
        this.dir = dir;
    }

    private static long region(long pos) {
        return Pos.of(Pos.x(pos) >> SHIFT, 0, Pos.z(pos) >> SHIFT);
    }

    private static String fileName(long region, long generation) {
        return "r." + Pos.x(region) + "." + Pos.z(region) + "." + generation + ".bin";
    }

    private static int crc(byte[] data) {
        CRC32 c = new CRC32();
        c.update(data);
        return (int) c.getValue();
    }

    // ---- Saving ----

    public void save(Factory f) throws IOException {
        Files.createDirectories(dir);
        f.prepareSave();
        long next = generation + 1;
        Map<Long, Entry> written = new TreeMap<>();
        for (Map.Entry<Long, byte[]> e : encode(f).entrySet()) {
            int crc = crc(e.getValue());
            Entry old = current.get(e.getKey());
            if (old != null && old.crc == crc) {
                written.put(e.getKey(), old);
            } else {
                write(dir.resolve(fileName(e.getKey(), next)), e.getValue());
                written.put(e.getKey(), new Entry(next, crc));
            }
        }
        Path manifest = dir.resolve(MANIFEST), fresh = dir.resolve(MANIFEST + ".tmp");
        write(fresh, manifest(f, next, written));
        if (Files.exists(manifest)) {
            Path old = dir.resolve(FALLBACK + ".tmp");
            write(old, Files.readAllBytes(manifest));
            move(old, dir.resolve(FALLBACK));
        }
        move(fresh, manifest);
        Set<String> keep = new HashSet<>(List.of(MANIFEST, FALLBACK));
        current.forEach((r, e) -> keep.add(fileName(r, e.generation)));
        written.forEach((r, e) -> keep.add(fileName(r, e.generation)));
        current = written;
        generation = next;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
            for (Path p : files) if (!keep.contains(p.getFileName().toString())) delete(p);
        }
    }

    // The three disk operations can be overridden so that tests can fail them.

    protected void write(Path file, byte[] data) throws IOException {
        try (FileChannel c = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer b = ByteBuffer.wrap(data);
            while (b.hasRemaining()) c.write(b);
            c.force(true);
        }
    }

    protected void move(Path from, Path to) throws IOException {
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    protected void delete(Path file) throws IOException {
        Files.deleteIfExists(file);
    }

    private static byte[] manifest(Factory f, long generation, Map<Long, Entry> regions) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(MAGIC);
        out.writeInt(VERSION);
        out.writeLong(generation);
        out.writeLong(f.time());
        out.writeLong(f.nextId());
        out.writeInt(regions.size());
        for (Map.Entry<Long, Entry> e : regions.entrySet()) {
            out.writeLong(e.getKey());
            out.writeLong(e.getValue().generation);
            out.writeInt(e.getValue().crc);
        }
        f.fleet.save(out);
        f.circuits.save(out);
        f.railway.save(out);
        out.writeInt(f.rocketsLaunched());
        out.writeInt(crc(bytes.toByteArray()));
        return bytes.toByteArray();
    }

    private static final class RegionData {
        final List<Node> nodes = new ArrayList<>();
        final Map<Long, Stack> deposits = new TreeMap<>();
    }

    private static Map<Long, byte[]> encode(Factory f) throws IOException {
        Map<Long, RegionData> regions = new TreeMap<>();
        for (Node n : f.nodes()) regions.computeIfAbsent(region(n.pos), k -> new RegionData()).nodes.add(n);
        for (Map.Entry<Long, Stack> d : f.deposits.all()) {
            regions.computeIfAbsent(region(d.getKey()), k -> new RegionData()).deposits.put(d.getKey(), d.getValue());
        }
        Map<Long, byte[]> result = new TreeMap<>();
        ByteArrayOutputStream state = new ByteArrayOutputStream();
        for (Map.Entry<Long, RegionData> e : regions.entrySet()) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            RegionData r = e.getValue();
            out.writeInt(r.nodes.size());
            for (Node n : r.nodes) {
                out.writeUTF(n.proto.name());
                out.writeLong(n.id);
                out.writeLong(n.pos);
                out.writeByte(n.dir.ordinal());
                out.writeBoolean(n instanceof BeltNode b && b.isExit());
                out.writeInt(n.damage);
                state.reset();
                n.save(f, new DataOutputStream(state));
                out.writeInt(state.size());
                state.writeTo(out);
            }
            out.writeInt(r.deposits.size());
            for (Map.Entry<Long, Stack> d : r.deposits.entrySet()) {
                out.writeLong(d.getKey());
                out.writeUTF(f.catalog.items.name(d.getValue().item()));
                out.writeInt(d.getValue().count());
            }
            result.put(e.getKey(), bytes.toByteArray());
        }
        return result;
    }

    // ---- Loading ----

    /** Fills an empty factory. Does nothing when there is no save yet. */
    public Report load(Factory f) throws IOException {
        List<String> problems = new ArrayList<>();
        Path manifest = dir.resolve(MANIFEST), fallback = dir.resolve(FALLBACK);
        if (!Files.exists(manifest) && !Files.exists(fallback)) return new Report(false, problems);
        for (Path p : List.of(manifest, fallback)) {
            Loaded l;
            try {
                l = read(p);
            } catch (IOException | RuntimeException e) {
                problems.add(p.getFileName() + ": " + e);
                continue;
            }
            for (byte[] data : l.regions.values()) decode(f, data, l.version, problems);
            f.restoreClock(l.time, l.nextId);
            f.sort();
            if (l.version >= 8) f.fleet.load(l.fleet);
            f.circuits.load(l.fleet, l.version);
            f.railway.load(l.fleet, l.version);
            if (l.version >= 14) f.restoreRockets(l.fleet.readInt());
            current = l.entries;
            // Never reuse a name that a damaged newer save may have taken.
            generation = Math.max(l.generation, highestOnDisk());
            return new Report(p == fallback, problems);
        }
        throw new IOException("Both factory saves in " + dir + " are damaged: " + problems);
    }

    private long highestOnDisk() throws IOException {
        long max = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "r.*.bin")) {
            for (Path p : files) {
                String[] parts = p.getFileName().toString().split("\\.");
                max = Math.max(max, Long.parseLong(parts[3]));
            }
        }
        return max;
    }

    private record Loaded(int version, long generation, long time, long nextId, Map<Long, Entry> entries,
                          Map<Long, byte[]> regions, DataInputStream fleet) {}

    /** Reads and checks everything before the factory is touched. */
    private Loaded read(Path manifest) throws IOException {
        byte[] data = Files.readAllBytes(manifest);
        if (data.length < 8) throw new IOException("too short");
        byte[] body = Arrays.copyOf(data, data.length - 4);
        if (crc(body) != ByteBuffer.wrap(data, data.length - 4, 4).getInt()) throw new IOException("bad checksum");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(body));
        if (in.readInt() != MAGIC) throw new IOException("not a factory save");
        int version = in.readInt();
        if (version > VERSION) throw new IOException("made by a newer version of the mod (format " + version + ")");
        long gen = in.readLong(), time = in.readLong(), nextId = in.readLong();
        Map<Long, Entry> entries = new TreeMap<>();
        Map<Long, byte[]> regions = new TreeMap<>();
        for (int n = in.readInt(); n > 0; n--) {
            long region = in.readLong();
            Entry e = new Entry(in.readLong(), in.readInt());
            byte[] bytes = Files.readAllBytes(dir.resolve(fileName(region, e.generation)));
            if (crc(bytes) != e.crc) throw new IOException(fileName(region, e.generation) + " has a bad checksum");
            entries.put(region, e);
            regions.put(region, bytes);
        }
        // What is left are the robots, which can only be read when the machines are there.
        return new Loaded(version, gen, time, nextId, entries, regions, in);
    }

    private static void decode(Factory f, byte[] data, int version, List<String> problems) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        for (int n = in.readInt(); n > 0; n--) {
            String name = in.readUTF();
            long id = in.readLong(), pos = in.readLong();
            Dir dir = Dir.ALL[in.readByte()];
            boolean exit = in.readBoolean();
            int damage = version < 2 ? 0 : in.readInt();
            byte[] state = new byte[in.readInt()];
            in.readFully(state);
            Proto proto = f.catalog.protos.get(name);
            if (proto == null || f.at(pos) != null) {
                problems.add("skipped " + name + " at " + Pos.str(pos));
                continue;
            }
            Node node = f.create(id, proto, pos, dir, exit);
            node.load(f, new DataInputStream(new ByteArrayInputStream(state)), version);
            node.damage = damage;
            f.add(node);
        }
        for (int n = in.readInt(); n > 0; n--) {
            long pos = in.readLong();
            int item = f.catalog.items.id(in.readUTF());
            f.deposits.set(pos, item, in.readInt());
        }
    }
}
