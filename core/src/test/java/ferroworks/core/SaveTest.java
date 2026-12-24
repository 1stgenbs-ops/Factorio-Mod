package ferroworks.core;

import ferroworks.core.belt.Belt;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Inserter;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaveTest {
    @TempDir
    Path dir;
    @TempDir
    Path other;

    /** A factory with every kind of machine, spread over four regions. */
    static Factory sample() {
        Factory f = new Factory(TestCatalog.create());
        int coal = f.catalog.items.id("coal"), ore = f.catalog.items.id("iron_ore");
        for (int side = -1; side <= 0; side++) {
            int x0 = side * 40;
            for (int x = 0; x < 3; x++) for (int z = 20; z < 23; z++) f.deposits.set(Pos.of(x0 + x, 63, z), ore, 500);
            FactoryTest.powerPlant(f, x0, 0);
            for (int z = 1; z < 40; z += 5) f.place("pole", FactoryTest.p(x0 + 2, z), Dir.NORTH);
            f.place("electric_drill", FactoryTest.p(x0 + 1, 22), Dir.SOUTH);
            for (int x = 0; x < 12; x++) f.place("belt", FactoryTest.p(x0 + x + 1, 23 ), Dir.EAST);
        }
        for (int z = 23; z < 25; z++) f.place("splitter", FactoryTest.p(13, z), Dir.EAST);
        f.belts.at(FactoryTest.p(13, 23)).setFirst(Belt.FIRST_OUT | Belt.FIRST_IN);
        f.belts.at(FactoryTest.p(13, 24)).setFilter(coal);
        for (int x = 14; x < 30; x++) f.place("belt", FactoryTest.p(x, 23), Dir.EAST);
        f.place("burner_inserter", FactoryTest.p(20, 24), Dir.SOUTH);
        ((Inserter) f.at(FactoryTest.p(20, 24))).insert(coal, 4);
        Crafter furnace = (Crafter) f.place("stone_furnace", FactoryTest.p(20, 25), Dir.NORTH);
        furnace.insert(coal, 5);
        Inserter i = (Inserter) f.place("burner_inserter", FactoryTest.p(20, 26), Dir.SOUTH);
        i.insert(coal, 4);
        Chest c = (Chest) f.place("chest", FactoryTest.p(20, 27), Dir.NORTH);
        c.limit = 7;
        return f;
    }

    /** The complete state, as the bytes a first save would write. */
    byte[] state(Factory f, String name) throws IOException {
        Path d = other.resolve(name + System.nanoTime());
        new RegionStore(d).save(f);
        try (Stream<Path> files = Files.list(d)) {
            List<Path> sorted = files.sorted().toList();
            java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
            for (Path p : sorted) all.write(Files.readAllBytes(p));
            return all.toByteArray();
        }
    }

    static void run(Factory f, int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    @Test
    void loadedFactoryContinuesExactlyLikeTheOriginal() throws IOException {
        for (int before : new int[]{1, 37, 400, 1501}) {
            Factory a = sample();
            run(a, before);
            Path d = dir.resolve("s" + before);
            new RegionStore(d).save(a);
            Factory b = new Factory(TestCatalog.create());
            RegionStore.Report r = new RegionStore(d).load(b);
            assertTrue(r.problems().isEmpty(), r.problems().toString());
            assertArrayEquals(state(a, "a"), state(b, "b"));
            for (int step = 0; step < 5; step++) {
                run(a, 211);
                run(b, 211);
                assertArrayEquals(state(a, "a"), state(b, "b"), "after " + before + " + " + step);
            }
        }
    }

    @Test
    void loadedHallContinuesExactlyLikeTheOriginal() throws IOException {
        Factory a = new Factory(TestCatalog.create());
        Crafter hall = FactoryTest.hall(a);
        hall.insert(a.catalog.items.id("iron_plate"), hall.accepts(a.catalog.items.id("iron_plate")));
        run(a, 5);
        new RegionStore(dir).save(a);
        Factory b = new Factory(TestCatalog.create());
        new RegionStore(dir).load(b);
        Crafter copy = (Crafter) b.at(hall.pos);
        for (int t = 0; t < 60; t++) {
            run(a, 1);
            run(b, 1);
            assertEquals(hall.progress(), copy.progress(), "tick " + t);
            assertEquals(hall.outputCount(0), copy.outputCount(0), "tick " + t);
        }
        assertTrue(hall.outputCount(0) > 0);
    }

    @Test
    void sampleReallyWorks() {
        Factory f = sample();
        run(f, 2000);
        assertTrue(FactoryTest.count(f.at(FactoryTest.p(20, 27)), f.catalog.items.id("iron_plate")) > 5);
    }

    static final class Crash extends RuntimeException {}

    /** Stops at the given disk operation, leaving a half-written file if that is a write. */
    static final class CrashingStore extends RegionStore {
        int left;

        CrashingStore(Path dir, int left) {
            super(dir);
            this.left = left;
        }

        @Override
        protected void write(Path file, byte[] data) throws IOException {
            if (left-- == 0) {
                Files.write(file, Arrays.copyOf(data, data.length / 2));
                throw new Crash();
            }
            super.write(file, data);
        }

        @Override
        protected void move(Path from, Path to) throws IOException {
            if (left-- == 0) throw new Crash();
            super.move(from, to);
        }

        @Override
        protected void delete(Path file) throws IOException {
            if (left-- == 0) throw new Crash();
            super.delete(file);
        }
    }

    @Test
    void crashAtAnyDiskOperationLeavesACompleteSave() throws IOException {
        int crashes = 0;
        for (int at = 0; ; at++) {
            Path d = dir.resolve("crash" + at);
            Factory f = sample();
            run(f, 300);
            new RegionStore(d).save(f);
            run(f, 100);
            RegionStore second = new RegionStore(d);
            second.load(new Factory(TestCatalog.create()));
            second.save(f);
            byte[] before = state(f, "before");
            run(f, 100);
            byte[] after = state(f, "after");

            CrashingStore store = new CrashingStore(d, at);
            store.load(new Factory(TestCatalog.create()));
            boolean crashed = false;
            try {
                store.save(f);
            } catch (Crash e) {
                crashed = true;
                crashes++;
            }
            Factory g = new Factory(TestCatalog.create());
            RegionStore again = new RegionStore(d);
            RegionStore.Report r = again.load(g);
            assertFalse(r.usedFallback());
            byte[] got = state(g, "got");
            assertTrue(Arrays.equals(got, before) || Arrays.equals(got, after), "mixed save after crash at step " + at);
            // The next save must work in spite of the leftovers.
            run(g, 50);
            again.save(g);
            Factory h = new Factory(TestCatalog.create());
            new RegionStore(d).load(h);
            assertArrayEquals(state(g, "g"), state(h, "h"));
            if (!crashed) break;
        }
        assertTrue(crashes >= 6, "only " + crashes + " crash points");
    }

    @Test
    void damagedSaveFallsBackToTheOneBefore() throws IOException {
        Factory f = sample();
        RegionStore s = new RegionStore(dir);
        run(f, 100);
        s.save(f);
        byte[] first = state(f, "first");
        run(f, 100);
        s.save(f);
        Path newest;
        try (Stream<Path> files = Files.list(dir)) {
            newest = files.filter(p -> p.getFileName().toString().endsWith(".2.bin")).findFirst().orElseThrow();
        }
        byte[] data = Files.readAllBytes(newest);
        data[data.length / 2] ^= 1;
        Files.write(newest, data);
        Factory g = new Factory(TestCatalog.create());
        assertTrue(new RegionStore(dir).load(g).usedFallback());
        assertArrayEquals(first, state(g, "g"));

        Files.write(dir.resolve("manifest.old.bin"), new byte[3]);
        assertThrows(IOException.class, () -> new RegionStore(dir).load(new Factory(TestCatalog.create())));
    }

    @Test
    void unchangedRegionsAreNotWrittenAgain() throws IOException {
        Factory f = new Factory(TestCatalog.create());
        f.place("chest", Pos.of(0, 64, 0), Dir.NORTH);
        Chest far = (Chest) f.place("chest", Pos.of(5000, 64, 0), Dir.NORTH);
        int[] writes = {0};
        RegionStore s = new RegionStore(dir) {
            @Override
            protected void write(Path file, byte[] data) throws IOException {
                if (file.getFileName().toString().startsWith("r.")) writes[0]++;
                super.write(file, data);
            }
        };
        s.save(f);
        assertEquals(2, writes[0]);
        far.insert(f.catalog.items.id("coal"), 1);
        s.save(f);
        assertEquals(3, writes[0]);
    }
}
