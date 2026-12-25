package ferroworks.mod;

import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Shape;
import ferroworks.core.Shape.Cell;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Body.Fault;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;

import java.util.Locale;

/** Big machines in the terms of Minecraft, for both sides. */
public final class Bodies {
    /** Heat from a block of fuel in megawatts, and steam that a fin cools in a second. */
    private static final int REACTOR_MEGAWATTS = 10, FIN_STEAM = 60;

    private Bodies() {}

    /** The big machine whose control block is here, or null. Clients know its size, but not which blocks it has. */
    public static Body at(BlockGetter level, BlockPos pos) {
        Factory f = level instanceof ServerLevel s ? FactoryLevel.get(s).factory : ClientHooks.factory.get();
        return f != null && f.at(pos.asLong()) instanceof Big b ? b.body() : null;
    }

    /** Everything from the outer side of one wall to that of the opposite one. */
    public static AABB box(Body b) {
        Shape.Size s = b.size();
        long p = b.at(0, 0, 0), q = b.at(s.width() - 1, s.height() - 1, s.depth() - 1);
        return AABB.encapsulatingFullBlocks(BlockPos.of(p), BlockPos.of(q));
    }

    /** Says what keeps a machine from working. */
    public static Component fault(Shape shape, Fault fault, Cell cell, long at, int missing) {
        String place = Pos.x(at) + " " + Pos.y(at) + " " + Pos.z(at);
        // Reactors have walls of their own kind.
        String wall = shape == Shape.REACTOR && (cell == Cell.EDGE || cell == Cell.WALL) ? "shield_" : "";
        Component what = Component.translatable("message.ferroworks.cell." + wall + cell.name().toLowerCase(Locale.ROOT));
        return switch (fault) {
            case NONE -> Component.empty();
            case MISSING -> missing > 1 ? text("missing_more", what, place, missing) : text("missing", what, place);
            case WRONG -> cell == Cell.OPEN ? text("in_the_way", place) : text("wrong", what, place);
            case SHARED -> text("shared", place);
            case EMPTY -> text("empty." + shape.name().toLowerCase(Locale.ROOT));
        };
    }

    public static Component fault(Body b) {
        return fault(b.shape, b.fault(), b.faultCell(), b.faultAt(), b.missing());
    }

    /** What the machine is worth in small ones, or how much a tank holds. */
    public static Component worth(Shape shape, int units, int perUnit) {
        if (shape == Shape.TANK) return text("worth.tank", String.format(Locale.ROOT, "%,d", (long) units * perUnit));
        return text("worth." + shape.name().toLowerCase(Locale.ROOT), switch (shape) {
            case TURBINE -> units * 2;
            case REACTOR -> units * REACTOR_MEGAWATTS;
            case COOLER -> String.format(Locale.ROOT, "%,d", units * FIN_STEAM);
            default -> units;
        });
    }

    private static Component text(String key, Object... with) {
        return Component.translatable("message.ferroworks.big." + key, with);
    }
}
