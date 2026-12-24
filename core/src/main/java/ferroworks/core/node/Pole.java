package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Proto;
import ferroworks.core.power.PowerNet;

import java.util.ArrayList;
import java.util.List;

/** Carries electricity to other poles and to the machines around it. */
public final class Pole extends Node {
    public PowerNet net;
    /** Poles this one is wired to. */
    public final List<Pole> wires = new ArrayList<>();

    public Pole(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }
}
