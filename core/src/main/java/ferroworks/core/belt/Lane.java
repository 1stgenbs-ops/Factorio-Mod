package ferroworks.core.belt;

import java.util.Arrays;
import java.util.function.IntPredicate;

/**
 * One lane of a transport line. Items are points on the line, front first. The lane stores the free
 * space in front of each item instead of its position, so a line that moves freely changes one number
 * per tick however long it is.
 *
 * <p>{@code gap[0]} is the distance from the first item to the end of the line. {@code gap[i]} is the
 * distance from item i to the item ahead of it, minus {@link Belts#SPACING}.
 */
public final class Lane {
    private int[] item = new int[8];
    private int[] gap = new int[8];
    private int head, size;
    /** Distance from the last item to the end of the line. */
    private int tailDist;
    /** Items from 1 up to this index are known to have no gap. Saves walking a jammed lane every tick. */
    private int hint = 1;
    /** Items from this index on moved at full speed in the last tick. Only for smooth drawing. */
    private int moving;

    public int size() {
        return size;
    }

    public int item(int i) {
        return item[head + i & item.length - 1];
    }

    public int gap(int i) {
        return gap[head + i & gap.length - 1];
    }

    private void setGap(int i, int v) {
        gap[head + i & gap.length - 1] = v;
    }

    public int tailDist() {
        return tailDist;
    }

    private void grow() {
        int n = item.length;
        int[] a = new int[n * 2], b = new int[n * 2];
        for (int i = 0; i < size; i++) {
            a[i] = item(i);
            b[i] = gap(i);
        }
        item = a;
        gap = b;
        head = 0;
    }

    /** Adds an item behind all others, {@code dist} from the end of the line. The caller checks the spacing. */
    void pushTail(int id, int dist) {
        if (size == item.length) grow();
        int k = head + size & item.length - 1;
        item[k] = id;
        gap[k] = size == 0 ? dist : dist - tailDist - Belts.SPACING;
        size++;
        tailDist = dist;
    }

    void popFront() {
        int front = gap(0);
        head = head + 1 & item.length - 1;
        size--;
        if (size > 0) setGap(0, front + gap(0) + Belts.SPACING);
        else tailDist = 0;
        hint = Math.max(1, hint - 1);
    }

    /** Moves everything forward by up to {@code speed}; the first item stops {@code limit} before the end. */
    void advance(int speed, int limit) {
        if (size == 0) return;
        int g = gap(0);
        int move = Math.min(speed, Math.max(0, g - limit));
        if (move > 0) setGap(0, g - move);
        int left = speed - move;
        moving = left == 0 ? 0 : size;
        while (left > 0 && hint < size) {
            g = gap(hint);
            move = Math.min(left, g);
            setGap(hint, g - move);
            left -= move;
            if (left == 0) moving = hint;
            if (move == g) hint++;
        }
        tailDist -= speed - left;
    }

    public int movingFrom() {
        return moving;
    }

    /** Index of the first item with distance in [from, to), or -1. */
    public int find(int from, int to, IntPredicate wanted) {
        if (size == 0 || tailDist < from) return -1;
        int d = 0;
        for (int i = 0; i < size; i++) {
            d += i == 0 ? gap(0) : gap(i) + Belts.SPACING;
            if (d >= to) return -1;
            if (d >= from && wanted.test(item(i))) return i;
        }
        return -1;
    }

    public int remove(int index) {
        int id = item(index);
        if (index == 0) {
            popFront();
            return id;
        }
        if (index == size - 1) {
            tailDist -= gap(index) + Belts.SPACING;
        } else {
            setGap(index + 1, gap(index + 1) + gap(index) + Belts.SPACING);
            for (int i = index; i < size - 1; i++) {
                item[head + i & item.length - 1] = item(i + 1);
                setGap(i, gap(i + 1));
            }
        }
        size--;
        hint = Math.max(1, Math.min(hint, index));
        return id;
    }

    /** Puts an item as close as possible to {@code want}, between {@code lo} and {@code hi}, if there is room. */
    boolean insert(int id, int lo, int hi, int want) {
        return insert(id, lo, hi, want, false);
    }

    /** @param dry only tells whether there is room */
    boolean insert(int id, int lo, int hi, int want, boolean dry) {
        // Find the first item behind the wanted place.
        int i = 0, ahead = Integer.MIN_VALUE / 2, d = 0;
        for (; i < size; i++) {
            d = i == 0 ? gap(0) : ahead + gap(i) + Belts.SPACING;
            if (d >= want) break;
            ahead = d;
        }
        lo = Math.max(lo, ahead + Belts.SPACING);
        if (i < size) hi = Math.min(hi, d - Belts.SPACING);
        if (lo > hi) return false;
        if (dry) return true;
        int at = Math.max(lo, Math.min(hi, want));
        if (i == size) {
            pushTail(id, at);
            return true;
        }
        if (size == item.length) grow();
        for (int k = size; k > i; k--) {
            item[head + k & item.length - 1] = item(k - 1);
            setGap(k, gap(k - 1));
        }
        size++;
        item[head + i & item.length - 1] = id;
        setGap(i, i == 0 ? at : at - ahead - Belts.SPACING);
        setGap(i + 1, d - at - Belts.SPACING);
        hint = Math.max(1, Math.min(hint, i));
        return true;
    }

    void clear() {
        size = head = tailDist = 0;
        hint = 1;
        if (item.length > 64) {
            item = new int[8];
            gap = new int[8];
        }
    }

    /** The whole lane as pairs of item and gap. */
    public int[] copy() {
        int[] r = new int[size * 2];
        for (int i = 0; i < size; i++) {
            r[2 * i] = item(i);
            r[2 * i + 1] = gap(i);
        }
        return r;
    }

    /** Replaces the lane with what {@link #copy} returned. */
    public void set(int[] itemsAndGaps) {
        clear();
        int dist = 0;
        for (int i = 0; i < itemsAndGaps.length; i += 2) {
            dist += itemsAndGaps[i + 1] + (i == 0 ? 0 : Belts.SPACING);
            pushTail(itemsAndGaps[i], dist);
        }
    }

    /** Order-sensitive checksum, used to compare simulations. */
    public int hash() {
        int h = size;
        for (int i = 0; i < size; i++) h = (h * 31 + item(i)) * 31 + gap(i);
        return h;
    }

    @Override
    public String toString() {
        int[] g = new int[size];
        for (int i = 0; i < size; i++) g[i] = gap(i);
        return Arrays.toString(g);
    }
}
