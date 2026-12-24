package ferroworks.core.belt;

/**
 * Two splitter blocks side by side. They share both outputs evenly and take from both inputs evenly, separately
 * for each lane. Either half can be set to go first, and one half can have a filter.
 */
final class Splitter {
    /** The left and right half, seen in the direction of travel. */
    final Belt left, right;

    Splitter(Belt left, Belt right) {
        this.left = left;
        this.right = right;
        left.splitter = this;
        right.splitter = this;
    }

    Belt other(Belt half) {
        return half == left ? right : left;
    }

    /** The half that this item has to leave through because of a filter, or null when it may choose. */
    Belt only(int item) {
        // After joining two blocks anew, both can have one. The left one counts then.
        Belt set = left.filter != 0 ? left : right;
        return set.filter == 0 ? null : set.filter == item ? set : other(set);
    }

    /** The half that comes first in one respect, or null when neither or both are set to. */
    private Belt first(int flag) {
        boolean l = (left.first & flag) != 0, r = (right.first & flag) != 0;
        return l == r ? null : l ? left : right;
    }

    /** The output that the next item on this lane should try first. The left half remembers it. */
    Belt nextOut(int lane) {
        Belt first = first(Belt.FIRST_OUT);
        return first != null ? first : (left.turn >> lane & 1) != 0 ? right : left;
    }

    /** The input whose item goes first when both are waiting. */
    Belt nextIn(int lane) {
        Belt first = first(Belt.FIRST_IN);
        return first != null ? first : (left.turn >> lane + 2 & 1) != 0 ? right : left;
    }

    /** After an item has gone from one half to another, the others are next. */
    void passed(int lane, Belt from, Belt to) {
        int bits = (to == left ? 1 : 0) << lane | (from == left ? 1 : 0) << lane + 2;
        left.turn = left.turn & ~(5 << lane) | bits;
    }
}
