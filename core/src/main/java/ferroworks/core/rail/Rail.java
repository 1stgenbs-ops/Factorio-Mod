package ferroworks.core.rail;

import ferroworks.core.Dir;
import ferroworks.core.node.Node;
import ferroworks.core.Proto;

/** One block of rails. It joins the rails on its four sides, so straights, corners, T and X junctions come by themselves. */
public final class Rail extends Node {
    public Rail(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }
}
