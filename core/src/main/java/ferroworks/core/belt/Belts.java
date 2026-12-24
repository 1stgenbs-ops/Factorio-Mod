package ferroworks.core.belt;

import ferroworks.core.Dir;
import ferroworks.core.Pos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntPredicate;

/**
 * All belts of one dimension. Connected belts are merged into {@link Line}s. An edit takes apart only
 * the lines it touches and builds them again. How belts are cut into lines depends only on the belts
 * themselves, so a loaded game behaves exactly like the one that was saved.
 *
 * <p>Known limit: a closed loop that is completely full stands still, because no item has room to move first.
 */
public final class Belts {
    /** Length of one block. */
    public static final int TILE = 256;
    /** Smallest distance between two items. Four fit on one lane of one block. */
    public static final int SPACING = 64;
    private static final int MAX_TILES = 64;
    /** Items stop this far before the end of a belt that leads nowhere. */
    private static final int DEAD_END = SPACING / 2;

    /** Receives items that no longer fit after an edit. */
    public interface Spill {
        void drop(long pos, int item);
    }

    private final Map<Long, Belt> belts = new HashMap<>();
    private final TreeMap<Long, Belt> dirty = new TreeMap<>();
    private List<Line> order = new ArrayList<>();
    private boolean orderDirty;
    private final Spill spill;
    /** Set on clients, which know only part of the belts and are told where lines end. */
    private boolean replica;

    public Belts(Spill spill) {
        this.spill = spill;
    }

    public Belt at(long pos) {
        return belts.get(pos);
    }

    public Collection<Belt> all() {
        return belts.values();
    }

    /** Lines in the order they are moved: the ones at the front of the flow come first. */
    public List<Line> lines() {
        flush();
        return order;
    }

    // ---- Editing ----

    public void add(Belt b) {
        belts.put(b.pos, b);
        dirty.put(b.id, b);
        relink(b);
        if (b.kind == Belt.Kind.SPLIT) pair(b.pos, b);
    }

    /** Removes a belt and returns the items that were on it. */
    public int[] remove(long pos) {
        flush();
        Belt b = belts.remove(pos);
        if (b == null) return new int[0];
        int[][] items = tileItems(b);
        dissolveRun(b);
        dirty.remove(b.id);
        if (b.out != null) b.out.ins.remove(b);
        if (b.out != null) touch(b.out);
        for (Belt in : List.copyOf(b.ins)) {
            in.out = null;
            touch(in);
        }
        b.ins.clear();
        relink(b);
        if (b.kind == Belt.Kind.SPLIT) {
            b.splitter = null;
            pair(Pos.step(b.pos, b.dir.left()), b);
            pair(Pos.step(b.pos, b.dir.right()), b);
        }
        int[] found = new int[(items[0].length + items[1].length) / 2];
        int n = 0;
        for (int[] lane : items) for (int i = 0; i < lane.length; i += 2) found[n++] = lane[i];
        return found;
    }

    private void touch(Belt b) {
        dirty.put(b.id, b);
        for (Belt in : b.ins) dirty.put(in.id, in);
        if (b.out != null) dirty.put(b.out.id, b.out);
    }

    /**
     * Joins the splitter blocks of a row two by two, starting from its left end. Only the blocks themselves
     * decide this, not the order in which they were placed.
     */
    private void pair(long pos, Belt like) {
        if (half(pos, like) == null) return;
        while (half(Pos.step(pos, like.dir.left()), like) != null) pos = Pos.step(pos, like.dir.left());
        for (Belt a = half(pos, like); a != null; a = half(pos, like)) {
            pos = Pos.step(pos, like.dir.right());
            Belt b = half(pos, like);
            a.splitter = null;
            if (b != null) {
                new Splitter(a, b);
                pos = Pos.step(pos, like.dir.right());
            }
        }
        orderDirty = true;
    }

    private Belt half(long pos, Belt like) {
        Belt b = belts.get(pos);
        return b != null && b.kind == Belt.Kind.SPLIT && b.dir == like.dir && b.speed == like.speed ? b : null;
    }

    /** Recomputes the outputs that an edit at this belt can have changed. */
    private void relink(Belt b) {
        setOut(belts.get(b.pos));
        for (int d = 0; d < 4; d++) {
            for (int dy = -1; dy <= 1; dy++) {
                setOut(belts.get(Pos.add(b.pos, Dir.ALL[d].dx, dy, Dir.ALL[d].dz)));
            }
        }
        if (b.kind == Belt.Kind.ENTRY || b.kind == Belt.Kind.EXIT) {
            for (int i = 1; i <= b.gap + 1; i++) {
                setOut(belts.get(Pos.step(b.pos, b.dir.opposite(), i)));
            }
        }
    }

    private void setOut(Belt b) {
        if (b == null) return;
        Belt was = b.out;
        Belt now = findOut(b);
        if (was == now) return;
        if (was != null) {
            touch(was);
            was.ins.remove(b);
        }
        b.out = now;
        if (now != null) {
            now.ins.add(b);
            now.ins.sort(Comparator.comparingLong(x -> x.id));
        }
        touch(b);
        if (now != null) touch(now);
    }

    private Belt findOut(Belt b) {
        if (b.kind == Belt.Kind.ENTRY) {
            for (int i = 1; i <= b.gap + 1; i++) {
                Belt t = belts.get(Pos.step(b.pos, b.dir, i));
                if (t == null || t.dir != b.dir || t.speed != b.speed) continue;
                if (t.kind == Belt.Kind.EXIT) return t;
                if (t.kind == Belt.Kind.ENTRY) return null;
            }
            return null;
        }
        // Level first, then one up, then one down: belts climb and descend one block per block.
        for (int dy : new int[]{0, 1, -1}) {
            Belt t = belts.get(Pos.add(b.pos, b.dir.dx, dy, b.dir.dz));
            if (t != null && accepts(t, b.dir)) return t;
        }
        return null;
    }

    private static boolean accepts(Belt t, Dir from) {
        return switch (t.kind) {
            case PLAIN -> t.dir != from.opposite();
            case ENTRY, SPLIT -> t.dir == from;
            case EXIT -> false;
        };
    }

    /** True when items pass from b to its output without leaving the line. */
    private static boolean joined(Belt b) {
        Belt t = b.out;
        return t != null && !b.cut && t.ins.size() == 1 && t.speed == b.speed
                && b.kind != Belt.Kind.SPLIT && t.kind != Belt.Kind.SPLIT;
    }

    // ---- Lines ----

    private final TreeMap<Long, Belt> loose = new TreeMap<>();
    /** Items of taken-apart lines: per belt, per lane, pairs of item and distance from the end of the block. */
    private final Map<Belt, int[][]> looseItems = new HashMap<>();

    private void dissolve(Line line) {
        if (line == null) return;
        for (Belt b : line.tiles) looseItems.put(b, tileItems(b));
        for (Belt b : line.tiles) {
            b.line = null;
            loose.put(b.id, b);
        }
        orderDirty = true;
    }

    /** Items on one block: for each lane, pairs of item and distance from the end of the block, front first. */
    public int[][] tileItems(Belt b) {
        int[][] waiting = looseItems.get(b);
        if (b.line == null) return waiting == null ? new int[2][0] : waiting;
        boolean last = b == b.line.back();
        int[][] r = new int[2][];
        for (int l = 0; l < 2; l++) {
            Lane lane = b.line.lanes[l];
            int[] buf = new int[8];
            int n = 0, dist = 0;
            for (int i = 0; i < lane.size(); i++) {
                dist += i == 0 ? lane.gap(0) : lane.gap(i) + SPACING;
                int off = dist - b.start;
                if (off < 0) continue;
                if (off >= b.len && !(last && off == b.len)) break;
                if (n == buf.length) buf = Arrays.copyOf(buf, n * 2);
                buf[n++] = lane.item(i);
                buf[n++] = off;
            }
            r[l] = Arrays.copyOf(buf, n);
        }
        return r;
    }

    /** Sets the items of a block that was just added, for loading. */
    public void setTileItems(Belt b, int[][] items) {
        if (b.line != null) throw new IllegalStateException("belt is already part of a line");
        looseItems.put(b, items);
    }

    private void flush() {
        if (!dirty.isEmpty()) {
            for (Belt b : dirty.values()) {
                if (belts.get(b.pos) != b) continue;
                if (b.line != null) dissolveRun(b);
                else loose.put(b.id, b);
            }
            dirty.clear();
        }
        if (!loose.isEmpty()) {
            loose.values().removeIf(b -> belts.get(b.pos) != b);
            for (Belt b : loose.values()) {
                b.len = b.kind == Belt.Kind.ENTRY && b.out != null ? TILE * distance(b.pos, b.out.pos) : TILE;
            }
            while (!loose.isEmpty()) buildRun(loose.firstEntry().getValue());
            looseItems.clear();
            orderDirty = true;
        }
        if (orderDirty) sortLines();
    }

    private static int distance(long a, long b) {
        return Math.abs(Pos.x(a) - Pos.x(b)) + Math.abs(Pos.z(a) - Pos.z(b));
    }

    /** Takes apart the line of b and the lines it was cut from only because of {@link #MAX_TILES}. */
    private void dissolveRun(Belt b) {
        List<Belt> todo = new ArrayList<>(List.of(b));
        while (!todo.isEmpty()) {
            Line line = todo.remove(todo.size() - 1).line;
            if (line == null) continue;
            Belt out = line.front().out;
            List<Belt> ins = line.back().ins;
            dissolve(line);
            if (out != null && out.line != null && joined(line.front())) todo.add(out);
            if (ins.size() == 1 && ins.get(0).line != null && joined(ins.get(0))) todo.add(ins.get(0));
        }
    }

    private void buildRun(Belt any) {
        // Walk to the front. In a loop, the belt with the lowest id becomes the front.
        Belt front = any, lowest = any;
        while (joined(front)) {
            front = front.out;
            if (front == any) {
                front = lowest;
                break;
            }
            if (front.id < lowest.id) lowest = front;
        }
        List<Belt> run = new ArrayList<>();
        Belt b = front;
        while (true) {
            run.add(b);
            if (b.ins.size() != 1 || !joined(b.ins.get(0)) || b.ins.get(0) == front) break;
            b = b.ins.get(0);
        }
        int max = replica ? run.size() : MAX_TILES;
        for (int i = 0; i < run.size(); i += max) {
            Belt[] tiles = run.subList(i, Math.min(run.size(), i + max)).toArray(new Belt[0]);
            for (Belt t : tiles) {
                if (loose.remove(t.id) == null) throw new IllegalStateException("belt line was not taken apart");
            }
            fill(new Line(tiles));
        }
    }

    private void fill(Line line) {
        for (int l = 0; l < 2; l++) {
            Lane lane = line.lanes[l];
            for (Belt b : line.tiles) {
                int[][] items = looseItems.get(b);
                if (items == null) continue;
                for (int i = 0; i < items[l].length; i += 2) {
                    int dist = b.start + items[l][i + 1];
                    if (lane.size() > 0) dist = Math.max(dist, lane.tailDist() + SPACING);
                    if (items[l][i + 1] > b.len || dist > line.length) spill.drop(b.pos, items[l][i]);
                    else lane.pushTail(items[l][i], dist);
                }
            }
        }
    }

    private void sortLines() {
        orderDirty = false;
        List<Belt> fronts = new ArrayList<>();
        for (Belt b : belts.values()) if (b == b.line.front()) fronts.add(b);
        fronts.sort(Comparator.comparingLong(b -> b.id));
        for (Belt b : fronts) b.line.visited = false;
        order = new ArrayList<>(fronts.size());
        List<Line> stack = new ArrayList<>();
        for (Belt f : fronts) {
            // Depth-first along the outputs; a line is added once everything it feeds has been added.
            stack.add(f.line);
            while (!stack.isEmpty()) {
                Line line = stack.get(stack.size() - 1);
                if (line == null) {
                    stack.remove(stack.size() - 1);
                    order.add(stack.remove(stack.size() - 1));
                    continue;
                }
                if (line.visited) {
                    stack.remove(stack.size() - 1);
                    continue;
                }
                line.visited = true;
                stack.add(null);
                Belt end = line.front();
                if (end.splitter != null) {
                    pushUnvisited(stack, end.splitter.left.out);
                    pushUnvisited(stack, end.splitter.right.out);
                } else {
                    pushUnvisited(stack, end.out);
                }
            }
        }
    }

    private static void pushUnvisited(List<Line> stack, Belt b) {
        if (b != null && !b.line.visited) stack.add(b.line);
    }

    // ---- Moving ----

    public void tick() {
        flush();
        now++;
        for (int i = 0, n = order.size(); i < n; i++) {
            Line line = order.get(i);
            move(line, 0);
            move(line, 1);
            line.moved = now;
        }
    }

    /** Counts ticks, only to tell which lines have had their turn in this one. */
    private long now;

    private void move(Line line, int l) {
        Lane lane = line.lanes[l];
        if (lane.size() == 0) return;
        int speed = line.speed;
        while (lane.size() > 0 && lane.gap(0) <= speed) {
            if (!handOff(line.front(), l, lane.item(0), speed - lane.gap(0))) break;
            lane.popFront();
        }
        lane.advance(speed, lane.size() == 0 ? 0 : limit(line.front(), l, lane.item(0)));
    }

    private boolean handOff(Belt from, int l, int item, int over) {
        Splitter s = from.splitter;
        if (s == null) return give(from, l, item, over, false);
        Belt only = s.only(item), first = only != null ? only : s.nextOut(l), second = only != null ? null : s.other(first);
        Belt to = give(first, l, item, over, true) && !letsPass(s, from, l, first) ? first
                : second != null && give(second, l, item, over, true) && !letsPass(s, from, l, second) ? second : null;
        if (to == null) return false;
        // Which way a splitter sends an item cannot be told from the outside.
        if (s.left.out != null) s.left.out.line.touched = true;
        if (s.right.out != null) s.right.out.line.touched = true;
        give(to, l, item, over, false);
        s.passed(l, from, to);
        return true;
    }

    /** True when an item at the end of the other input goes first and takes the only room there is. */
    private boolean letsPass(Splitter s, Belt from, int l, Belt to) {
        Belt rival = s.other(from);
        Lane lane = rival.line.lanes[l];
        if (s.nextIn(l) != rival || rival.line.moved == now || lane.size() == 0 || lane.gap(0) > rival.speed) return false;
        int item = lane.item(0), over = rival.speed - lane.gap(0);
        Belt only = s.only(item), other = s.other(to);
        return only != other && give(to, l, item, over, true) && (only == to || !give(other, l, item, over, true));
    }

    /**
     * Passes an item to whatever {@code from} leads to.
     *
     * @param dry only tells whether there is room
     */
    private static boolean give(Belt from, int l, int item, int over, boolean dry) {
        Belt to = from.out;
        if (to == null) return false;
        if (isSideLoad(from, to)) {
            // The lane that lies further downstream drops its items further downstream.
            boolean fromRight = from.dir == to.dir.left();
            int near = fromRight ? 1 : 0;
            boolean downstream = fromRight ? l == 1 : l == 0;
            int want = to.start + (downstream ? TILE / 2 - SPACING / 2 : TILE / 2 + SPACING / 2);
            return to.line.lanes[near].insert(item, want - over, want, want - over, dry);
        }
        Lane lane = to.line.lanes[l];
        int at = over;
        if (lane.size() > 0) at = Math.min(at, to.line.length - lane.tailDist() - SPACING);
        if (at < 0) return false;
        if (!dry) lane.pushTail(item, to.line.length - at);
        return true;
    }

    private static boolean isSideLoad(Belt from, Belt to) {
        return from.dir != to.dir && to.ins.size() > 1;
    }

    /** How far before the end of its line the first item has to stop. */
    private static int limit(Belt end, int l, int item) {
        Splitter s = end.splitter;
        if (s == null) return limitTo(end, l);
        Belt only = s.only(item);
        return only != null ? limitTo(only, l) : Math.min(limitTo(s.left, l), limitTo(s.right, l));
    }

    private static int limitTo(Belt from, int l) {
        Belt to = from.out;
        if (to == null) return DEAD_END;
        if (isSideLoad(from, to)) return 0;
        Lane lane = to.line.lanes[l];
        return lane.size() == 0 ? 0 : Math.max(0, SPACING - (to.line.length - lane.tailDist()));
    }

    // ---- Copies on clients ----

    /** Shows a copy of one line of the server. Between copies the replica moves the items by itself. */
    public void showLine(Belt front, int tiles, int[][] lanes) {
        replica = true;
        flush();
        boolean same = front.line.front() == front && front.line.tiles.length == tiles;
        if (!same) {
            Belt b = front;
            setCut(b, true);
            for (int i = 1; ; i++) {
                if (b.ins.size() != 1) break;
                b = b.ins.get(0);
                if (b == front) break;
                setCut(b, i == tiles);
                if (i == tiles) break;
            }
            flush();
        }
        if (front.line.front() != front) return;
        for (int l = 0; l < 2; l++) {
            int dist = 0, n = 0;
            for (int i = 0; i < lanes[l].length; i += 2) {
                dist += lanes[l][i + 1] + (i == 0 ? 0 : SPACING);
                if (dist > front.line.length) break;
                n = i + 2;
            }
            front.line.lanes[l].set(n == lanes[l].length ? lanes[l] : Arrays.copyOf(lanes[l], n));
        }
    }

    private void setCut(Belt b, boolean cut) {
        if (b.cut == cut) return;
        // Both sides must be taken apart, before and after.
        dissolveRun(b);
        if (b.out != null) dissolveRun(b.out);
        b.cut = cut;
        touch(b);
    }

    // ---- Access for inserters and drills ----

    /** Takes the first wanted item from the visible part of a belt, or returns 0. */
    public int take(Belt b, IntPredicate wanted) {
        flush();
        int from = b.visibleStart(), to = from + TILE;
        for (int l = 0; l < 2; l++) {
            Lane lane = b.line.lanes[l];
            int i = lane.find(from, to, wanted);
            if (i >= 0) {
                b.line.touched = true;
                return lane.remove(i);
            }
        }
        return 0;
    }

    /** Puts an item near the middle of a belt. */
    public boolean put(Belt b, int l, int item) {
        return put(b, l, item, false);
    }

    /** @param dry only tells whether there is room */
    public boolean put(Belt b, int l, int item, boolean dry) {
        flush();
        int mid = b.visibleStart() + TILE / 2;
        if (!b.line.lanes[l].insert(item, mid - TILE / 8, mid + TILE / 8, mid, dry)) return false;
        if (!dry) b.line.touched = true;
        return true;
    }

    /** Most items that one lane of one block shows. */
    public static final int PER_LANE = TILE / SPACING;

    /** The item in place {@code k} of a lane, counted from the front of the visible part, or 0. */
    public int peek(Belt b, int l, int k) {
        int i = place(b, l, k);
        return i < 0 ? 0 : b.line.lanes[l].item(i);
    }

    /** Takes the item that {@link #peek} shows. */
    public int takeAt(Belt b, int l, int k) {
        int i = place(b, l, k);
        if (i < 0) return 0;
        b.line.touched = true;
        return b.line.lanes[l].remove(i);
    }

    private int place(Belt b, int l, int k) {
        flush();
        int from = b.visibleStart();
        int[] left = {k};
        return b.line.lanes[l].find(from, from + TILE, item -> left[0]-- == 0);
    }

    /** Lane on the far side of a belt for something that places items in direction {@code dir}. */
    public static int farLane(Belt b, Dir dir) {
        // Placing along the belt has no far side; Factorio uses the right lane then.
        return dir == b.dir.left() ? 0 : 1;
    }

    /** Lane on the near side, used by drills. */
    public static int nearLane(Belt b, Dir dir) {
        return dir == b.dir.right() ? 0 : 1;
    }

    public int itemCount() {
        flush();
        int n = 0;
        for (Line line : order) n += line.lanes[0].size() + line.lanes[1].size();
        return n;
    }
}
