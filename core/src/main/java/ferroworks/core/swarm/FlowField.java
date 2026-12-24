package ferroworks.core.swarm;

import java.util.Arrays;

/**
 * One direction map for a square area, shared by every unit that walks to the same target. Walls cost extra
 * instead of being closed, so units choose between walking around and breaking through.
 */
public final class FlowField {
    /** Steps in the eight directions, the four straight ones first. */
    public static final int[] DX = {0, 1, 0, -1, 1, 1, -1, -1};
    public static final int[] DZ = {-1, 0, 1, 0, -1, 1, 1, -1};
    private static final int STRAIGHT = 10, DIAGONAL = 14, CLIMB = 10, PER_HIT = 4;
    private static final int MAX_CLIMB = 1, MAX_DROP = 3;
    private static final int UNREACHED = Integer.MAX_VALUE;
    /** Largest cost of a single step, which is also the number of buckets. */
    private static final int BUCKETS = 1024;

    public final int size, x0, z0;
    private final Terrain terrain;
    private int[] cost, floor, obstacle;
    private byte[] next;
    private byte[] ready;
    private int[] readyCost;

    // Dial's algorithm: a ring of buckets, each a linked list through `link`.
    private final int[] bucket = new int[BUCKETS];
    private int[] link = new int[1024], cell = new int[1024];
    private int used, distance, open;
    private boolean running;

    public FlowField(Terrain terrain, int centerX, int centerZ, int size) {
        this.terrain = terrain;
        this.size = size;
        x0 = centerX - size / 2;
        z0 = centerZ - size / 2;
        cost = new int[size * size];
        floor = new int[size * size];
        obstacle = new int[size * size];
        next = new byte[size * size];
        ready = new byte[size * size];
        readyCost = new int[size * size];
        Arrays.fill(ready, (byte) -1);
        Arrays.fill(readyCost, UNREACHED);
    }

    /** Starts a new calculation. Units keep using the old map until it is finished. */
    public void start(int[] goalsXZ) {
        for (int i = 0; i < cost.length; i++) {
            int x = x0 + i % size, z = z0 + i / size;
            floor[i] = terrain.floor(x, z);
            obstacle[i] = terrain.obstacle(x, z);
        }
        Arrays.fill(cost, UNREACHED);
        Arrays.fill(next, (byte) -1);
        Arrays.fill(bucket, -1);
        used = distance = open = 0;
        for (int i = 0; i < goalsXZ.length; i += 2) {
            int c = index(goalsXZ[i], goalsXZ[i + 1]);
            if (c < 0) continue;
            cost[c] = 0;
            push(c, 0);
        }
        running = true;
    }

    public boolean running() {
        return running;
    }

    private void push(int c, int d) {
        if (used == cell.length) {
            cell = Arrays.copyOf(cell, used * 2);
            link = Arrays.copyOf(link, used * 2);
        }
        cell[used] = c;
        link[used] = bucket[d % BUCKETS];
        bucket[d % BUCKETS] = used++;
        open++;
    }

    /** Works through up to {@code budget} cells and returns true once the map is complete. */
    public boolean work(int budget) {
        while (running && budget > 0) {
            if (open == 0) {
                running = false;
                byte[] n = ready;
                ready = next;
                next = n;
                int[] c = readyCost;
                readyCost = cost;
                cost = c;
                break;
            }
            int e = bucket[distance % BUCKETS];
            if (e < 0) {
                distance++;
                continue;
            }
            bucket[distance % BUCKETS] = link[e];
            open--;
            int c = cell[e];
            if (cost[c] != distance) continue;
            budget--;
            expand(c);
        }
        return !running;
    }

    /** The search runs from the target outwards, so a step from n to c is what a unit will walk. */
    private void expand(int c) {
        int cx = c % size, cz = c / size;
        int own = floor[c];
        int enter = Math.min(obstacle[c], 200) * PER_HIT;
        for (int d = 0; d < 8; d++) {
            int nx = cx + DX[d], nz = cz + DZ[d];
            if (nx < 0 || nz < 0 || nx >= size || nz >= size) continue;
            int n = nz * size + nx;
            int f = floor[n];
            if (f == Terrain.NO_GROUND) continue;
            int climb = own == Terrain.NO_GROUND ? 0 : own - f;
            if (climb > MAX_CLIMB || climb < -MAX_DROP) continue;
            int step = STRAIGHT;
            if (d >= 4) {
                // No cutting corners past obstacles or ledges.
                int a = cz * size + nx, b = nz * size + cx;
                if (obstacle[a] > 0 || obstacle[b] > 0 || obstacle[c] > 0 || climb != 0
                        || floor[a] != f || floor[b] != f) continue;
                step = DIAGONAL;
            }
            int total = cost[c] + step + (climb > 0 ? CLIMB : 0) + enter;
            if (total >= cost[n]) continue;
            cost[n] = total;
            // The way back: opposite of the direction we looked in.
            next[n] = (byte) (d < 4 ? (d + 2) & 3 : 4 + ((d - 4 + 2) & 3));
            push(n, total);
        }
    }

    private int index(int x, int z) {
        x -= x0;
        z -= z0;
        return x < 0 || z < 0 || x >= size || z >= size ? -1 : z * size + x;
    }

    /** Direction to walk from here, 0 to 7, or -1 at the target and where there is no way. */
    public int direction(int x, int z) {
        int c = index(x, z);
        return c < 0 ? -1 : ready[c];
    }

    public boolean reachable(int x, int z) {
        int c = index(x, z);
        return c >= 0 && readyCost[c] != UNREACHED;
    }
}
