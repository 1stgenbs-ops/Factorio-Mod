package ferroworks.core.robot;

import java.util.ArrayList;
import java.util.List;

/** Roboports whose logistic areas touch, and the chests in them. Robots go everywhere in it. */
public final class RobotNet {
    public final List<Roboport> ports = new ArrayList<>();
    public final List<LogisticChest> chests = new ArrayList<>();
    final List<LogisticChest> requesters = new ArrayList<>(), buffers = new ArrayList<>(), storages = new ArrayList<>(), givers = new ArrayList<>();
    /** Tick at which a robot last found no storage chest with room, and at which an item for an order was last missing. */
    private long full = Long.MIN_VALUE / 2, lacking = Long.MIN_VALUE / 2;
    /** An item that builders wait for. */
    private int lacks;
    /** How long such news is worth telling, in ticks. */
    private static final int NEWS = 100;

    void add(LogisticChest c) {
        c.net = this;
        chests.add(c);
        switch (c.role) {
            case REQUESTER -> requesters.add(c);
            case BUFFER -> buffers.add(c);
            case STORAGE -> storages.add(c);
            default -> {}
        }
        givers.add(c);
    }

    /** True when robots can bring things here. */
    public boolean covers(long pos) {
        for (Roboport p : ports) if (p.covers(pos)) return true;
        return false;
    }

    /** True when robots can build here. */
    public boolean builds(long pos) {
        for (Roboport p : ports) if (p.builds(pos)) return true;
        return false;
    }

    void full(long now) {
        full = now;
    }

    void lacks(int item, long now) {
        lacks = item;
        lacking = now;
    }

    /** True while robots do not know where to put what they carry. */
    public boolean isFull(long now) {
        return now - full < NEWS;
    }

    /** An item that builders are waiting for, or 0. */
    public int lacks(long now) {
        return now - lacking < NEWS ? lacks : 0;
    }
}
