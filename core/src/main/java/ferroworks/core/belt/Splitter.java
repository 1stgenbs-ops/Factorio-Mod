package ferroworks.core.belt;

/** Joins two side-by-side belts so that both share both outputs evenly, separately for each lane. */
public final class Splitter {
    /** The left and right half, seen in the direction of travel. */
    public final Belt left, right;
    /** Output tried first for the next item on each lane. */
    final boolean[] nextRight = new boolean[2];
    /** -1 left, 0 even, 1 right. */
    public int outputPriority;
    /** Item that only leaves on the priority side, or 0. */
    public int filter;

    public Splitter(Belt left, Belt right) {
        this.left = left;
        this.right = right;
        left.splitter = this;
        right.splitter = this;
    }

    public int state() {
        return (nextRight[0] ? 1 : 0) | (nextRight[1] ? 2 : 0);
    }

    public void setState(int s) {
        nextRight[0] = (s & 1) != 0;
        nextRight[1] = (s & 2) != 0;
    }
}
