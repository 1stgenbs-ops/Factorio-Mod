package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.belt.Belt;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** A belt, one end of an underground belt, or a splitter. Items on it are handled by {@link ferroworks.core.belt.Belts}. */
public final class BeltNode extends Node implements Filtered {
    public final Belt belt;

    /** @param exit for undergrounds: true for the end where items come up */
    public BeltNode(long id, Proto proto, long pos, Dir dir, boolean exit) {
        super(id, proto, pos, dir);
        Belt.Kind kind = switch (proto.kind()) {
            case SPLITTER -> Belt.Kind.SPLIT;
            case UNDERGROUND -> exit ? Belt.Kind.EXIT : Belt.Kind.ENTRY;
            default -> Belt.Kind.PLAIN;
        };
        belt = new Belt(id, pos, dir, kind, proto.speed(), proto.reach());
    }

    public boolean isExit() {
        return belt.kind == Belt.Kind.EXIT;
    }

    public boolean isSplitter() {
        return belt.kind == Belt.Kind.SPLIT;
    }

    @Override
    public int filter() {
        return belt.filter();
    }

    @Override
    public void setFilter(int item) {
        if (isSplitter()) belt.setFilter(item);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        out.writeByte(belt.turn);
        if (isSplitter()) {
            out.writeByte(belt.first());
            saveItem(f, out, belt.filter());
        }
        for (int[] lane : f.belts.tileItems(belt)) {
            out.writeShort(lane.length / 2);
            for (int i = 0; i < lane.length; i += 2) {
                saveItem(f, out, lane[i]);
                out.writeShort(lane[i + 1]);
            }
        }
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        belt.turn = in.readByte();
        if (isSplitter() && version >= 4) {
            belt.setFirst(in.readByte());
            belt.setFilter(loadItem(f, in));
        }
        int[][] items = new int[2][];
        for (int l = 0; l < 2; l++) {
            items[l] = new int[in.readUnsignedShort() * 2];
            for (int i = 0; i < items[l].length; i += 2) {
                items[l][i] = loadItem(f, in);
                items[l][i + 1] = in.readUnsignedShort();
            }
        }
        f.belts.setTileItems(belt, items);
    }
}
