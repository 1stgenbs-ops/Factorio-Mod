package ferroworks.mod.armor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/** The equipment in an armour. Never changes; whoever wants another one makes a new one. */
public record Grid(List<Piece> pieces) {
    /** @param x column of the upper left cell, @param on false when the player has switched it off */
    public record Piece(Gear gear, int x, int y, boolean on) {
        static final Codec<Piece> CODEC = RecordCodecBuilder.create(i -> i.group(
                Gear.CODEC.fieldOf("gear").forGetter(Piece::gear), Codec.INT.fieldOf("x").forGetter(Piece::x), Codec.INT.fieldOf("y").forGetter(Piece::y),
                Codec.BOOL.optionalFieldOf("on", true).forGetter(Piece::on)).apply(i, Piece::new));
        static final StreamCodec<ByteBuf, Piece> STREAM = StreamCodec.composite(Gear.STREAM, Piece::gear, ByteBufCodecs.VAR_INT, Piece::x,
                ByteBufCodecs.VAR_INT, Piece::y, ByteBufCodecs.BOOL, Piece::on, Piece::new);

        public boolean covers(int cx, int cy) {
            return cx >= x && cx < x + gear.width && cy >= y && cy < y + gear.height;
        }

        boolean overlaps(Gear g, int gx, int gy) {
            return gx < x + gear.width && x < gx + g.width && gy < y + gear.height && y < gy + g.height;
        }
    }

    public static final Grid EMPTY = new Grid(List.of());
    static final Codec<Grid> CODEC = Piece.CODEC.listOf().xmap(Grid::new, Grid::pieces);
    static final StreamCodec<ByteBuf, Grid> STREAM = Piece.STREAM.apply(ByteBufCodecs.list(256)).map(Grid::new, Grid::pieces);

    public Grid {
        pieces = List.copyOf(pieces);
    }

    public Piece at(int x, int y) {
        for (Piece p : pieces) if (p.covers(x, y)) return p;
        return null;
    }

    public static boolean inside(Suit suit, Gear g, int x, int y) {
        return x >= 0 && y >= 0 && x + g.width <= suit.width && y + g.height <= suit.height;
    }

    /** What is in the way of a piece here. */
    public List<Piece> under(Gear g, int x, int y) {
        return pieces.stream().filter(p -> p.overlaps(g, x, y)).toList();
    }

    public boolean fits(Suit suit, Gear g, int x, int y) {
        return inside(suit, g, x, y) && under(g, x, y).isEmpty();
    }

    public Grid with(Gear g, int x, int y) {
        List<Piece> all = new ArrayList<>(pieces);
        all.add(new Piece(g, x, y, true));
        return new Grid(all);
    }

    /** Puts it into the first place with room, or returns null. */
    public Grid with(Suit suit, Gear g) {
        for (int y = 0; y + g.height <= suit.height; y++) for (int x = 0; x + g.width <= suit.width; x++) if (fits(suit, g, x, y)) return with(g, x, y);
        return null;
    }

    public Grid without(Piece piece) {
        return new Grid(pieces.stream().filter(p -> p != piece).toList());
    }

    public Grid switched(Piece piece) {
        return new Grid(pieces.stream().map(p -> p == piece ? new Piece(p.gear, p.x, p.y, !p.on) : p).toList());
    }

    /** How many of a kind are in it and switched on. */
    public int count(Gear g) {
        int n = 0;
        for (Piece p : pieces) if (p.gear == g && p.on) n++;
        return n;
    }

    /** Kilojoules that it can hold. */
    public int capacity() {
        int n = 0;
        for (Piece p : pieces) n += p.gear.stores;
        return n;
    }

    /** Tenths of a health that all shields hold together. */
    public int shield() {
        int n = 0;
        for (Piece p : pieces) if (p.on) n += p.gear.shield();
        return n;
    }

    /** Robots that may be in the air at once. */
    public int robots() {
        int n = 0;
        for (Piece p : pieces) if (p.on) n += p.gear.robots();
        return n;
    }

    /** Blocks to each side in which robots work. The areas of several roboports add up. */
    public int reach() {
        int area = 0;
        for (Piece p : pieces) if (p.on) area += p.gear.area() * p.gear.area();
        return (int) (Math.sqrt(area) / 2);
    }
}
