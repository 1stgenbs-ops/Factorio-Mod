package ferroworks.mod;

import ferroworks.core.Factory;
import ferroworks.core.Halls;
import ferroworks.core.Pos;
import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.Shape.Cell;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Body.Fault;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Node;
import net.minecraft.ChatFormatting;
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

    private static String place(long at) {
        return Pos.x(at) + " " + Pos.y(at) + " " + Pos.z(at);
    }

    /** What five of are joined, for the control block of {@link Shape#JOINED}. */
    private static Component member(Proto control) {
        return Component.translatable("message.ferroworks.cell.member." + (control.kind() == Proto.Kind.FURNACE ? "furnace" : control.category()));
    }

    /**
     * Says what keeps a machine from working.
     *
     * @param control the kind of its control block
     * @param own     where that is
     */
    public static Component fault(Proto control, long own, Fault fault, Cell cell, long at, int missing) {
        Shape shape = control.shape();
        String place = place(at);
        if (cell == Cell.MEMBER) {
            switch (fault) {
                case MISSING -> {
                    return missing > 1 ? text("joined.missing_more", missing, member(control), place) : text("joined.missing", member(control), place);
                }
                case WRONG -> {
                    return text("joined.wrong", place, member(control));
                }
                default -> {}
            }
        }
        // Reactors have walls of their own kind.
        String wall = shape == Shape.REACTOR && (cell == Cell.EDGE || cell == Cell.WALL) ? "shield_" : "";
        Component what = Component.translatable("message.ferroworks.cell." + wall + cell.name().toLowerCase(Locale.ROOT));
        return switch (fault) {
            case NONE -> Component.empty();
            case MISSING -> missing > 1 ? text("missing_more", what, place, missing) : text("missing", what, place);
            case WRONG -> cell == Cell.OPEN ? text("in_the_way", place) : text("wrong", what, place);
            case SHARED -> text("shared", place);
            case EMPTY -> text("empty." + shape.name().toLowerCase(Locale.ROOT));
            // Without a free place, one of the machines has to make room.
            case NO_INPUT -> at == own ? text("joined.no_input_room", member(control)) : text("joined.no_input", place);
            case NO_OUTPUT -> at == own ? text("joined.no_output_room", member(control)) : text("joined.no_output", place);
            case PORTS -> text("joined.ports", place);
            case MIXED -> text("joined.mixed", place);
            case APART -> text("apart");
        };
    }

    public static Component fault(Body b) {
        return fault(b.control.proto, b.control.pos, b.fault(), b.faultCell(), b.faultAt(), b.missing());
    }

    /** The same for the control block of any larger machine, or null when nothing is wrong with it. */
    public static Component fault(Factory f, Node control) {
        if (control instanceof Big b && b.body() != null) return b.body().complete() ? null : fault(b.body());
        if (!(control instanceof Crafter c) || !c.proto.isHall() || !c.machines().isEmpty()) return null;
        Halls.Gaps g = Halls.gaps(f, c);
        if (g.none()) return text("apart");
        if (g.frames() == 0) return text("hall.machines", g.machines(), place(g.at()));
        return g.machines() == 0 ? text("hall.frames", g.frames(), place(g.at())) : text("hall.both", g.frames(), g.machines(), place(g.at()));
    }

    /** True when all blocks are there and only have to be joined. */
    static boolean isApart(Factory f, Node control) {
        if (control instanceof Big b && b.body() != null) return b.body().fault() == Fault.APART;
        return control instanceof Crafter c && c.proto.isHall() && c.machines().isEmpty() && Halls.gaps(f, c).none();
    }

    /** What the player hears after a click with the wrench on this place. */
    static Component join(Factory f, long pos) {
        Node control = f.controlFor(pos);
        if (control == null) return text("join.none").copy().withStyle(ChatFormatting.GOLD);
        boolean before = fault(f, control) == null;
        if (!f.join(control)) return fault(f, control).copy().withStyle(ChatFormatting.GOLD);
        Component worth = control instanceof Big b && b.body() != null ? worth(control.proto, b.body().units()) : text("worth.hall", ((Crafter) control).machines().size());
        return text(before ? "join.already" : "join.done", worth).copy().withStyle(ChatFormatting.GREEN);
    }

    /** What the machine is worth in small ones, or how much a tank holds. */
    public static Component worth(Proto control, int units) {
        Shape shape = control.shape();
        if (shape == Shape.TANK) return text("worth.tank", String.format(Locale.ROOT, "%,d", (long) units * control.supply()));
        if (shape == Shape.JOINED) return text("worth.joined", units, member(control));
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
