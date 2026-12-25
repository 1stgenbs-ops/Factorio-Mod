package ferroworks.mod.block;

import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.node.Inserter;
import ferroworks.mod.Content;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What a machine can do in numbers, for the description of its item. */
final class Facts {
    private Facts() {}

    private static void add(List<Component> to, String key, Object... with) {
        to.add(Component.translatable("message.ferroworks.fact." + key, with).withStyle(ChatFormatting.BLUE));
    }

    /** With at most two digits after the point, and none that are not needed. */
    private static String number(double n) {
        String s = String.format(Locale.ROOT, "%,.2f", n);
        return s.endsWith(".00") ? s.substring(0, s.length() - 3) : s.endsWith("0") ? s.substring(0, s.length() - 1) : s;
    }

    static List<Component> of(Proto p) {
        List<Component> to = new ArrayList<>();
        // The size of most big machines decides what they can do, and the machines that are joined what a bank can do.
        if (p.isControl() && (p.shape() == null || !p.shape().isFixed() || p.shape() == Shape.JOINED)) return to;
        int n = p.shape() == null ? 1 : p.shape().units(p.shape().first, new boolean[0], 0);
        switch (p.kind()) {
            // Eight items fit on each block of a belt.
            case BELT, SPLITTER -> add(to, "items", number(p.speed() / 256.0 * 20 * 8));
            case UNDERGROUND -> {
                add(to, "items", number(p.speed() / 256.0 * 20 * 8));
                add(to, "under", p.reach());
            }
            case INSERTER -> {
                add(to, "items", number(20.0 * p.speed() * Math.max(1, p.supply()) / Inserter.CYCLE));
                if (p.reach() > 1) add(to, "reach", p.reach());
            }
            case CHEST -> add(to, "slots", p.supply());
            case CRAFTER, FURNACE -> add(to, "speed", number(n * p.speed() / 1000.0));
            case DRILL -> {
                add(to, "ore", number(n * p.speed() * 60 / 1000.0));
                add(to, "area", 1 + 2 * p.reach(), 1 + 2 * p.reach());
            }
            case POLE -> {
                add(to, "wire", number(p.reach() / 4.0));
                add(to, "supplies", p.supply(), p.supply());
            }
            case ENGINE -> add(to, "makes", power((long) n * p.watts()));
            case TURRET -> add(to, "reach", p.reach());
            case BEACON -> add(to, "beacon", p.reach());
            case ROBOPORT -> {
                add(to, "carries", 1 + 2 * p.reach(), 1 + 2 * p.reach());
                add(to, "builds", 1 + 2 * p.supply(), 1 + 2 * p.supply());
            }
            case TANK -> add(to, "holds", String.format(Locale.ROOT, "%,d", p.supply()));
            case PUMP -> add(to, "fluid", "1,200");
            default -> {}
        }
        boolean uses = switch (p.kind()) {
            case INSERTER, CRAFTER, FURNACE, DRILL, LAB, PUMPJACK, BOILER, BEACON, ROBOPORT -> true;
            default -> false;
        };
        if (uses && p.watts() > 0) add(to, p.burner() ? "burns" : "uses", power((long) n * p.watts()));
        if (p.slots() > 0) add(to, "cards", n * p.slots());
        if (p.pollution() > 0) add(to, "pollution", number(n * p.pollution() / 1000.0));
        if (improves(p)) to.add(Component.translatable("message.ferroworks.fact.replaces").withStyle(ChatFormatting.DARK_GRAY));
        return to;
    }

    /** True when there is a simpler machine that it can take the place of. */
    private static boolean improves(Proto p) {
        for (var b : Content.MACHINES.values()) {
            Proto other = b.get().proto;
            if (other == p) return false;
            if (p.replaces(other)) return true;
        }
        return false;
    }

    static String power(long watts) {
        return watts >= 1_000_000 ? String.format(Locale.ROOT, "%.1f MW", watts / 1e6) : String.format(Locale.ROOT, "%d kW", watts / 1000);
    }
}
