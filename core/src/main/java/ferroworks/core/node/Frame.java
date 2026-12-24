package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Proto;

/** A corner of a larger machine. It does nothing by itself. */
public final class Frame extends Node {
    public Frame(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }
}
