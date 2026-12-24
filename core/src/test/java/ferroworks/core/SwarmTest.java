package ferroworks.core;

import ferroworks.core.swarm.FlowField;
import ferroworks.core.swarm.Swarm;
import ferroworks.core.swarm.Terrain;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwarmTest {
    /** A 128x128 field with structures that can be broken. */
    static class Field implements Terrain {
        final int[] floor = new int[128 * 128], health = new int[128 * 128];
        int broken;

        @Override
        public int floor(int x, int z) {
            return x < 0 || z < 0 || x >= 128 || z >= 128 ? NO_GROUND : floor[z * 128 + x];
        }

        @Override
        public int obstacle(int x, int z) {
            return x < 0 || z < 0 || x >= 128 || z >= 128 ? 0 : (health[z * 128 + x] + 6) / 7;
        }

        void ring(int from, int to, int hp) {
            for (int i = from; i <= to; i++) {
                health[from * 128 + i] = health[to * 128 + i] = health[i * 128 + from] = health[i * 128 + to] = hp;
            }
        }

        void hit(int unit, int x, int z, int damage) {
            int c = z * 128 + x;
            if (health[c] <= 0) return;
            health[c] -= damage;
            if (health[c] <= 0) broken++;
        }
    }

    static FlowField field(Terrain t) {
        FlowField f = new FlowField(t, 64, 64, 128);
        f.start(new int[]{64, 64});
        while (!f.work(1000)) ;
        return f;
    }

    @Test
    void unitsReachTheTargetOnOpenGround() {
        Field t = new Field();
        Swarm s = new Swarm(field(t), t, t::hit);
        s.add(5, 10, 15, 69, 7);
        for (int i = 0; i < 400; i++) s.tick();
        assertEquals(64, s.x[0] / Swarm.BLOCK, 1);
        assertEquals(64, s.z[0] / Swarm.BLOCK, 1);
    }

    @Test
    void unitsUseAGapInsteadOfBreakingThrough() {
        Field t = new Field();
        t.ring(50, 78, 350);
        t.health[50 * 128 + 64] = 0;
        Swarm s = new Swarm(field(t), t, t::hit);
        s.add(60, 20, 15, 69, 7);
        for (int i = 0; i < 400; i++) s.tick();
        assertEquals(0, t.broken);
        assertEquals(64, s.z[0] / Swarm.BLOCK, 1);
    }

    @Test
    void unitsBreakThroughAClosedWall() {
        Field t = new Field();
        t.ring(50, 78, 350);
        Swarm s = new Swarm(field(t), t, t::hit);
        for (int i = 0; i < 20; i++) s.add(55 + i, 20, 15, 69, 7);
        for (int i = 0; i < 1500; i++) s.tick();
        assertTrue(t.broken > 0);
        assertTrue(Arrays.stream(s.z, 0, s.count).filter(z -> z / Swarm.BLOCK > 51).count() > 10);
    }

    @Test
    void waterStopsUnits() {
        Field t = new Field();
        for (int z = 0; z < 128; z++) t.floor[z * 128 + 30] = Terrain.NO_GROUND;
        assertFalse(field(t).reachable(10, 64));
        assertTrue(field(t).reachable(31, 64));
    }

    @Test
    void unitsClimbOneBlockButNotTwo() {
        Field t = new Field();
        for (int x = 0; x < 128; x++) for (int z = 0; z < 128; z++) if (x > 30) t.floor[z * 128 + x] = 1;
        assertTrue(field(t).reachable(10, 64));
        for (int i = 0; i < t.floor.length; i++) t.floor[i] *= 2;
        assertFalse(field(t).reachable(10, 64));
    }
}
