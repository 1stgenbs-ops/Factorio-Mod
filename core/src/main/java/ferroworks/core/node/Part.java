package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Proto;
import ferroworks.core.Shape;

/** A block of a big machine that does nothing by itself: casing, glass or something for the inside. */
public final class Part extends Node {
    /** The cell an inner part belongs in, or null for walls. */
    public final Shape.Cell cell;
    /** The control block of the finished machine that this is a part of, or null. */
    Node control;

    public Part(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        cell = proto.kind() == Proto.Kind.INNER ? Shape.Cell.valueOf(proto.category()) : null;
    }

    public Node control() {
        return control;
    }

    @Override
    public Node master() {
        return control == null ? this : control;
    }

    @Override
    public boolean shut() {
        return true;
    }
}
