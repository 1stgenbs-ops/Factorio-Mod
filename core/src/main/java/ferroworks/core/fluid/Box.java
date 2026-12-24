package ferroworks.core.fluid;

import ferroworks.core.Dir;
import ferroworks.core.node.Node;

/** A space in a machine or pipe that holds one fluid and connects to its neighbours through ports. */
public final class Box {
    /** An opening: the cell it is in and the side it faces. {@code reach} is above 1 for underground pipes. */
    public record Port(long cell, Dir face, int reach) {}

    public final Node owner;
    public final Port[] ports;
    /** In thousandths of a unit. */
    public final long capacity;
    /** Only this fluid may enter, unless it is 0. */
    public final int only;

    public Segment segment;
    /** What this box held when its segment was last taken apart. */
    long amount;
    int fluid;

    public Box(Node owner, long capacity, int only, Port... ports) {
        this.owner = owner;
        this.capacity = capacity;
        this.only = only;
        this.ports = ports;
    }
}
