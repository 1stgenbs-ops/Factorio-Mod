package ferroworks.core.belt;

/** Two splitter blocks side by side. They share both outputs evenly, separately for each lane. */
final class Splitter {
    /** The left and right half, seen in the direction of travel. */
    final Belt left, right;

    Splitter(Belt left, Belt right) {
        this.left = left;
        this.right = right;
        left.splitter = this;
        right.splitter = this;
    }

    /** True when the next item on this lane should try the right output first. The left half remembers it. */
    boolean nextRight(int lane) {
        return (left.turn >> lane & 1) != 0;
    }

    void flip(int lane) {
        left.turn ^= 1 << lane;
    }
}
