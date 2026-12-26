package ferroworks.core.rail;

import ferroworks.core.Dir;
import ferroworks.core.Proto;
import ferroworks.core.node.Node;

/**
 * A rail signal next to rails. It looks the way it faces and divides the track into blocks: trains that pass it in that
 * direction stop before it while another train is in the block behind it. The track before it does not count.
 */
public final class RailSignal extends Node {
    /** Set by the railway every tick: true when no train is in the block behind it. */
    public boolean green = true;
    /** What the lamp in the world was last set to. */
    public boolean lit = true;

    public RailSignal(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }
}
