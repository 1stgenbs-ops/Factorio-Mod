package ferroworks.core;

import ferroworks.core.Research.Tech;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Node;
import ferroworks.core.save.RegionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchTest {
    @TempDir
    Path dir;
    final List<String> finished = new ArrayList<>();
    final Factory f = world(new Research());
    final int red = f.catalog.items.id("red"), green = f.catalog.items.id("green"), plate = f.catalog.items.id("iron_plate");

    Factory world(Research r) {
        Factory f = new Factory(TestCatalog.create());
        r.setTechs(List.of(
                new Tech("steel", List.of(), new int[]{1, 0}, 10, 1, 0, List.of("steel_plate")),
                new Tech("labs", List.of("steel"), new int[]{1, 2}, 5, 2, 50, List.of()),
                new Tech("far", List.of("labs"), new int[]{1, 1}, 5, 1, 0, List.of("gear"))));
        r.finished = t -> finished.add(t.name());
        f.research = r;
        return f;
    }

    Lab lab(Factory f) {
        FactoryTest.powerPlant(f, 0, 0);
        f.place("pole", FactoryTest.p(1, 1), Dir.NORTH);
        return (Lab) f.place("lab", FactoryTest.p(2, 2), Dir.NORTH);
    }

    static void run(Factory f, int ticks) {
        for (int i = 0; i < ticks; i++) f.tick();
    }

    @Test
    void labTurnsPacksIntoATechnology() {
        Lab lab = lab(f);
        run(f, 5);
        assertEquals(Node.Status.NO_RESEARCH, lab.status);
        assertTrue(f.research.enqueue("steel"));
        run(f, 5);
        assertEquals(Node.Status.NO_INPUT, lab.status);
        lab.set(0, 11);
        // Ten units of one second each.
        run(f, 199);
        assertFalse(f.research.isDone("steel"));
        run(f, 5);
        assertEquals(List.of("steel"), finished);
        assertEquals(1, lab.count(0));
    }

    @Test
    void severalKindsOfPacksAndFasterLabs() {
        Lab lab = lab(f);
        f.research.finish("steel");
        f.research.enqueue("labs");
        f.research.enqueue("far");
        lab.set(0, 20);
        lab.set(1, 20);
        run(f, 203);
        assertTrue(f.research.isDone("labs"));
        assertEquals(50, f.research.labBonus());
        assertEquals("far", f.research.current().name());
        // Five units of one second at one and a half times the speed.
        run(f, 68);
        assertTrue(f.research.isDone("far"));
        assertEquals(10, lab.count(0));
        assertEquals(5, lab.count(1));
    }

    @Test
    void queueKeepsTheOrderOfRequirements() {
        Research r = f.research;
        assertFalse(r.enqueue("labs"));
        assertTrue(r.enqueue("steel") && r.enqueue("labs") && r.enqueue("far"));
        assertFalse(r.enqueue("far"));
        r.dequeue("labs");
        assertEquals(List.of("steel"), r.queue());
    }

    @Test
    void furnacesDoNotMakeWhatIsNotResearched() {
        Crafter furnace = (Crafter) f.place("stone_furnace", FactoryTest.p(9, 9), Dir.NORTH);
        assertEquals(0, furnace.accepts(plate));
        f.research.finish("steel");
        assertTrue(furnace.accepts(plate) > 0);
    }

    @Test
    void savedLabContinuesExactly() throws IOException {
        Lab a = lab(f);
        f.research.enqueue("steel");
        a.set(0, 9);
        run(f, 50);
        new RegionStore(dir).save(f);
        Research r = new Research();
        Factory g = world(r);
        r.restore(f.research.done(), f.research.progress(), f.research.queue());
        new RegionStore(dir).load(g);
        Lab b = (Lab) g.at(a.pos);
        for (int t = 0; t < 100; t++) {
            run(f, 1);
            run(g, 1);
            assertEquals(f.research.progress(), g.research.progress());
            assertEquals(a.count(0), b.count(0));
            assertEquals(a.left(), b.left());
        }
        assertTrue(a.count(0) < 5);
    }

    @Test
    void inserterFeedsPacksAndABrokenLabGivesThemBack() {
        Lab lab = lab(f);
        assertEquals(2, lab.accepts(green));
        assertEquals(0, lab.accepts(plate));
        lab.insert(red, 2);
        assertEquals(0, lab.accepts(red));
        int[] back = {0};
        f.remove(lab, (i, n) -> back[0] += i == red ? n : 100);
        assertEquals(2, back[0]);
    }

    /** An endless technology can be researched again, costs more each time and adds up. */
    @Test
    void endlessTechnologiesHaveLevels() {
        Research r = new Research();
        r.setTechs(List.of(new Tech("turrets", List.of(), new int[]{1, 0}, 10, 1, 5, 20, true, List.of()),
                new Tech("after", List.of("turrets"), new int[]{1, 0}, 10, 1, 0, List.of())));
        Tech t = r.tech("turrets");
        assertFalse(r.canQueue("after"));
        assertTrue(r.enqueue("turrets") && !r.enqueue("turrets"));
        r.advance(10 * Research.UNIT);
        assertEquals(1, r.level("turrets"));
        assertEquals(15, r.units(t));
        assertTrue(r.queue().isEmpty() && r.canQueue("after") && r.enqueue("turrets"));
        r.advance(10 * Research.UNIT);
        assertEquals(1, r.level("turrets"), "the second level costs more");
        r.advance(5 * Research.UNIT);
        assertEquals(40, r.damageBonus());
        assertEquals(10, r.labBonus());
        Research copy = new Research();
        copy.setTechs(r.techs());
        copy.restore(r.done(), r.progress(), r.queue(), r.levels());
        assertEquals(40, copy.damageBonus());
        for (int i = 0; i < 100; i++) copy.finish("turrets");
        assertEquals(1_000_000, copy.units(t));
    }
}
