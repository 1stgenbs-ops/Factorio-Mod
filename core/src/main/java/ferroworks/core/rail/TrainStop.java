package ferroworks.core.rail;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Node;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** A train stop next to rails. Trains with this name in their schedule stop at it. */
public final class TrainStop extends Node {
    /** Longest name that is kept. */
    public static final int NAME = 40;
    private String name = "";

    public TrainStop(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }

    public String name() {
        return name;
    }

    public void name(String name) {
        name = name == null ? "" : name.strip();
        this.name = name.length() > NAME ? name.substring(0, NAME) : name;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        out.writeUTF(name);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        name(in.readUTF());
    }
}
