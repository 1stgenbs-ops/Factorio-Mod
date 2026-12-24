package ferroworks.core.swarm;

import java.util.Arrays;

/**
 * Many ground units that walk to one target. Each unit follows the shared {@link FlowField}, keeps some
 * distance from its neighbours and attacks what blocks its way. A stand-in for the real units, to test the map.
 */
public final class Swarm {
    /** Position units per block. */
    public static final int BLOCK = 256;

    /** What the units do to the world. */
    public interface Hits {
        void hit(int unit, int x, int z, int damage);
    }

    public final FlowField field;
    private final Terrain terrain;
    private final Hits hits;

    public int count;
    public int[] x = new int[64], z = new int[64], health = new int[64];
    /** Speed in position units per tick. */
    public int[] speed = new int[64], damage = new int[64];
    private int[] cooldown = new int[64];
    private int[] nextInCell = new int[64];
    private final int[] cellHead;

    /** 35 Factorio ticks. */
    private static final int ATTACK_TICKS = 12;
    private static final int PERSONAL_SPACE = BLOCK * 3 / 4;

    public Swarm(FlowField field, Terrain terrain, Hits hits) {
        this.field = field;
        this.terrain = terrain;
        this.hits = hits;
        cellHead = new int[field.size * field.size];
    }

    public int add(int blockX, int blockZ, int health, int speed, int damage) {
        if (count == x.length) {
            int n = count * 2;
            x = Arrays.copyOf(x, n);
            z = Arrays.copyOf(z, n);
            this.health = Arrays.copyOf(this.health, n);
            this.speed = Arrays.copyOf(this.speed, n);
            this.damage = Arrays.copyOf(this.damage, n);
            cooldown = Arrays.copyOf(cooldown, n);
            nextInCell = Arrays.copyOf(nextInCell, n);
        }
        x[count] = blockX * BLOCK + BLOCK / 2;
        z[count] = blockZ * BLOCK + BLOCK / 2;
        this.health[count] = health;
        this.speed[count] = speed;
        this.damage[count] = damage;
        cooldown[count] = count % ATTACK_TICKS;
        return count++;
    }

    /** Removes a unit; the last one takes its number. */
    public void remove(int i) {
        int l = --count;
        x[i] = x[l];
        z[i] = z[l];
        health[i] = health[l];
        speed[i] = speed[l];
        damage[i] = damage[l];
        cooldown[i] = cooldown[l];
    }

    private int cell(int px, int pz) {
        int cx = Math.floorDiv(px, BLOCK) - field.x0, cz = Math.floorDiv(pz, BLOCK) - field.z0;
        return cx < 0 || cz < 0 || cx >= field.size || cz >= field.size ? -1 : cz * field.size + cx;
    }

    public void tick() {
        Arrays.fill(cellHead, -1);
        for (int i = 0; i < count; i++) {
            int c = cell(x[i], z[i]);
            if (c < 0) continue;
            nextInCell[i] = cellHead[c];
            cellHead[c] = i;
        }
        for (int i = 0; i < count; i++) step(i);
    }

    private void step(int i) {
        if (cooldown[i] > 0) cooldown[i]--;
        int bx = Math.floorDiv(x[i], BLOCK), bz = Math.floorDiv(z[i], BLOCK);
        int d = field.direction(bx, bz);
        int vx = 0, vz = 0;
        if (d >= 0) {
            int tx = bx + FlowField.DX[d], tz = bz + FlowField.DZ[d];
            if (terrain.obstacle(tx, tz) > 0) {
                if (cooldown[i] == 0) {
                    hits.hit(i, tx, tz, damage[i]);
                    cooldown[i] = ATTACK_TICKS;
                }
            } else {
                int dx = tx * BLOCK + BLOCK / 2 - x[i], dz = tz * BLOCK + BLOCK / 2 - z[i];
                int len = Math.max(1, length(dx, dz)), s = Math.min(speed[i], len);
                vx = dx * s / len;
                vz = dz * s / len;
            }
        }
        // Push away from up to eight neighbours.
        int c = cell(x[i], z[i]);
        if (c >= 0) {
            int seen = 0, px = 0, pz = 0;
            int cx = c % field.size, cz = c / field.size;
            for (int oz = -1; oz <= 1; oz++) {
                for (int ox = -1; ox <= 1; ox++) {
                    if (cx + ox < 0 || cz + oz < 0 || cx + ox >= field.size || cz + oz >= field.size) continue;
                    for (int j = cellHead[c + oz * field.size + ox]; j >= 0 && seen < 8; j = nextInCell[j]) {
                        if (j == i) continue;
                        int dx = x[i] - x[j], dz = z[i] - z[j];
                        if (dx == 0 && dz == 0) dx = i > j ? 1 : -1;
                        int len = Math.max(1, length(dx, dz));
                        if (len >= PERSONAL_SPACE) continue;
                        seen++;
                        px += dx * (PERSONAL_SPACE - len) / len / 4;
                        pz += dz * (PERSONAL_SPACE - len) / len / 4;
                    }
                }
            }
            int limit = BLOCK / 8;
            vx += Math.max(-limit, Math.min(limit, px));
            vz += Math.max(-limit, Math.min(limit, pz));
        }
        // One axis at a time, so that units slide along walls.
        if (vx != 0 && canStand(bx, bz, x[i] + vx, z[i])) x[i] += vx;
        if (vz != 0 && canStand(Math.floorDiv(x[i], BLOCK), bz, x[i], z[i] + vz)) z[i] += vz;
    }

    private boolean canStand(int fromX, int fromZ, int px, int pz) {
        int bx = Math.floorDiv(px, BLOCK), bz = Math.floorDiv(pz, BLOCK);
        if (bx == fromX && bz == fromZ) return true;
        if (terrain.obstacle(bx, bz) > 0) return false;
        int to = terrain.floor(bx, bz), from = terrain.floor(fromX, fromZ);
        return to != Terrain.NO_GROUND && to - from <= 1 && from - to <= 3;
    }

    /** Length of a vector, at most 4% off, without floating point. */
    static int length(int dx, int dz) {
        int a = Math.abs(dx), b = Math.abs(dz);
        int max = Math.max(a, b), min = Math.min(a, b);
        return Math.max(max, (max * 123 + min * 51) >> 7);
    }
}
