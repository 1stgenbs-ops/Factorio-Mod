package ferroworks.core.gear;

import ferroworks.core.Dir;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.node.Node;

/** A wheel with teeth on an axle, or only the axle. It takes up one block, but its wheel reaches beyond that. */
public final class Gear extends Node {
    /** The wheels and axles that it turns with. Null until somebody asks for it. */
    Train train;
    /** How many times it turns while the first one of its train turns once. Negative for the other way round. */
    double ratio;
    /** Its angle in radians while that of the train is 0, so that teeth meet gaps. */
    double offset;

    public Gear(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
    }

    /** 0 for a mere axle. */
    public int teeth() {
        return proto.supply();
    }

    /** The direction of the axle, always the positive one of the two. */
    public Dir axis() {
        return switch (dir) {
            case NORTH, SOUTH -> Dir.SOUTH;
            case EAST, WEST -> Dir.EAST;
            case UP, DOWN -> Dir.UP;
        };
    }

    public Train train() {
        return train;
    }

    /** How far it has turned around its axis, in radians. */
    public double angle(double ofTrain) {
        return ratio * ofTrain + offset;
    }

    public double ratio() {
        return ratio;
    }

    /** How far the teeth of two wheels that turn each other are from the axles, in blocks. */
    public static double radius(int teeth) {
        return teeth / 16.0;
    }

    /** The place of this one as seen from another in the plane of the wheels, as two coordinates and the distance to that plane. */
    int[] from(Gear o) {
        int x = Pos.x(pos) - Pos.x(o.pos), y = Pos.y(pos) - Pos.y(o.pos), z = Pos.z(pos) - Pos.z(o.pos);
        return switch (axis()) {
            case EAST -> new int[] {y, z, x};
            case UP -> new int[] {z, x, y};
            default -> new int[] {x, y, z};
        };
    }
}
