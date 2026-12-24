package ferroworks.core.belt;

/** A run of belts that move as one. Tiles are ordered from the front (exit) to the back. */
public final class Line {
    final Belt[] tiles;
    public final int length;
    public final int speed;
    public final Lane[] lanes = {new Lane(), new Lane()};
    boolean visited;
    /** The tick in which this line was last moved. */
    long moved = -1;
    /** Set when something other than plain movement changed the items. Viewers need a new copy then. */
    public boolean touched = true;

    Line(Belt[] tiles) {
        this.tiles = tiles;
        this.speed = tiles[0].speed;
        int at = 0;
        for (Belt b : tiles) {
            b.line = this;
            b.start = at;
            at += b.len;
        }
        this.length = at;
    }

    public Belt front() {
        return tiles[0];
    }

    public Belt back() {
        return tiles[tiles.length - 1];
    }

    public int tileCount() {
        return tiles.length;
    }

    public Belt tile(int i) {
        return tiles[i];
    }
}
