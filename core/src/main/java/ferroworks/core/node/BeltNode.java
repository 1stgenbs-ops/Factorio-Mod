package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Splitter;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** A belt, one end of an underground belt, or a splitter. Items on it are handled by {@link ferroworks.core.belt.Belts}. */
public final class BeltNode extends Node {
    public final Belt[] belts;
    public final Splitter splitter;

    /** @param exit for undergrounds: true for the end where items come up */
    public BeltNode(long id, Proto proto, long pos, Dir dir, boolean exit) {
        super(id, proto, pos, dir);
        switch (proto.kind()) {
            case SPLITTER -> {
                belts = new Belt[]{
                        new Belt(id * 2, cell(0, 0, 0), dir, Belt.Kind.SPLIT, proto.speed(), 0),
                        new Belt(id * 2 + 1, cell(1, 0, 0), dir, Belt.Kind.SPLIT, proto.speed(), 0)};
                splitter = new Splitter(belts[0], belts[1]);
            }
            case UNDERGROUND -> {
                belts = new Belt[]{new Belt(id * 2, pos, dir, exit ? Belt.Kind.EXIT : Belt.Kind.ENTRY, proto.speed(), proto.reach())};
                splitter = null;
            }
            default -> {
                belts = new Belt[]{new Belt(id * 2, pos, dir, Belt.Kind.PLAIN, proto.speed(), 0)};
                splitter = null;
            }
        }
    }

    public boolean isExit() {
        return belts[0].kind == Belt.Kind.EXIT;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        if (splitter != null) {
            out.writeByte(splitter.state());
            out.writeByte(splitter.outputPriority);
            saveItem(f, out, splitter.filter);
        }
        for (Belt b : belts) {
            for (int[] lane : f.belts.tileItems(b)) {
                out.writeShort(lane.length / 2);
                for (int i = 0; i < lane.length; i += 2) {
                    saveItem(f, out, lane[i]);
                    out.writeShort(lane[i + 1]);
                }
            }
        }
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        if (splitter != null) {
            splitter.setState(in.readByte());
            splitter.outputPriority = in.readByte();
            splitter.filter = loadItem(f, in);
        }
        for (Belt b : belts) {
            int[][] items = new int[2][];
            for (int l = 0; l < 2; l++) {
                items[l] = new int[in.readUnsignedShort() * 2];
                for (int i = 0; i < items[l].length; i += 2) {
                    items[l][i] = loadItem(f, in);
                    items[l][i + 1] = in.readUnsignedShort();
                }
            }
            f.belts.setTileItems(b, items);
        }
    }
}
