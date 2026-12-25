package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Proto;

/**
 * A combinator of the circuit network. Constant combinators give out the signals that the player has set. Arithmetic and
 * decider combinators take signals in at the back and give the result out at the front, one tick later.
 */
public final class Combinator extends Node {
    public static final String ARITHMETIC = "arithmetic", DECIDER = "decider";

    public Combinator(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }

    public String kind() {
        return proto.category();
    }

    /** True for arithmetic and decider combinators, whose front gives signals out and whose back takes them in. */
    public boolean directional() {
        return !kind().isEmpty();
    }
}
