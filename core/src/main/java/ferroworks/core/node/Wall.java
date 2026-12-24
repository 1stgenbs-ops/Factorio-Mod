package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Proto;

/** Stands in the way of enemies. */
public final class Wall extends Node {
    public Wall(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }
}
