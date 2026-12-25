package ferroworks.mod;

import ferroworks.core.Factory;
import ferroworks.core.circuit.Circuits;
import ferroworks.core.circuit.Signals;
import ferroworks.core.node.Combinator;
import ferroworks.core.Research;
import ferroworks.core.Stack;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.Engine;
import ferroworks.core.fluid.Exchanger;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Mover;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.fluid.Segment;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.fluid.Vat;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Big;
import ferroworks.core.node.Beacon;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Filtered;
import ferroworks.core.node.Frame;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Node.Status;
import ferroworks.core.node.Part;
import ferroworks.core.node.Pole;
import ferroworks.core.node.Port;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.Turret;
import ferroworks.core.power.Battery;
import ferroworks.core.power.Coupler;
import ferroworks.core.power.Solar;
import ferroworks.core.robot.Fleet;
import ferroworks.core.robot.LogisticChest;
import ferroworks.core.robot.Roboport;
import ferroworks.core.robot.RobotNet;
import ferroworks.mod.research.ResearchData;
import ferroworks.mod.research.Technology;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;

/** Tells players in words how a machine is doing. */
public final class Readout {
    private Readout() {}

    /** The one line that a machine without a screen shows when it is clicked, or null. */
    static Component line(Factory f, Node n) {
        f.nets();
        return switch (n) {
            case ferroworks.core.rail.RailSignal rs -> Component.translatable(rs.green ? "message.ferroworks.train.signal_green" : "message.ferroworks.train.signal_red");
            case ferroworks.core.rail.TrainStop ts -> Component.literal(ts.name().isEmpty() ? "?" : ts.name());
            case Pole p when p.net != null -> power(p);
            case Coupler c -> coupler(c);
            case Battery b -> battery(b);
            case Solar s -> s.status == Status.WORKING ? text("makes", s.output * 20 / 1000, s.proto.watts() / 1000) : why(f, s);
            case Port p when p.control() == null -> text("port.alone");
            case Port p when p.filter() == 0 && p.box().only() > 0 -> text(p.gives() ? "port.gives" : "port.takes", fluidName(f, p.box().only()), why(f, p.control()));
            case Part p -> text(p.cell == null ? "part.wall" : "part.inner");
            case BeltNode b -> b.isSplitter() ? splitter(f, b) : null;
            case Filtered i -> {
                Reason.Found s = Reason.of(f, n instanceof Port p ? p.control() : n);
                yield i.filter() == 0 ? s.text() : text("filter", item(f, i.filter()), s.text());
            }
            case Pumpjack p -> text("pumpjack", why(f, n), p.yield(f) / Pumpjack.PER_PERCENT, tenths(oilPerSecond(p.yield(f))));
            case Exchanger e -> text("exchanger", why(f, e), e.degrees());
            case Engine e -> text("engine", why(f, e), e.output * 20 / 1000, e.proto.watts() / 1000);
            case Mover m -> why(f, m);
            case FluidNode p -> fluid(f, p.boxes()[p.boxes().length - 1].segment);
            default -> null;
        };
    }

    /** All there is to say about a machine, the most important first. */
    public static List<Component> lines(ServerLevel level, Node block) {
        Factory f = FactoryLevel.get(level).factory;
        f.nets();
        List<Component> lines = new ArrayList<>();
        // The parts of a larger machine speak for the whole, except for its ports.
        Node n = block.master();
        switch (n) {
            case Pole p when p.net == null -> lines.add(Reason.NO_POWER.text(0));
            case Pole p -> {
                lines.add(power(p));
                if (!p.net.solars.isEmpty()) lines.add(text("network.sun", p.net.sunlight * 20 / 1000));
                if (!p.net.batteries.isEmpty()) {
                    long charge = 0, room = 0;
                    for (Battery b : p.net.batteries) {
                        charge += b.charge();
                        room += b.capacity();
                    }
                    lines.add(text("network.batteries", megajoules(charge), megajoules(room)));
                }
            }
            case Coupler c -> {
                lines.add(coupler(c));
                if (c.net != null) lines.add(text("moves", c.moved * 20 / 1000));
            }
            case BeltNode b when b.isSplitter() -> lines.add(b.belt.paired() ? order(b) : splitter(f, b));
            case Frame p -> lines.add(new Reason.Found(Reason.INCOMPLETE, 0).colored());
            case Port p -> {
                if (p.control() == null) lines.add(text("port.alone").withStyle(ChatFormatting.GOLD));
                else state(lines, f, p.control());
                if (p.box().only() > 0) lines.add(text(p.gives() ? "port.gives_only" : "port.takes_only", fluidName(f, p.box().only())));
            }
            case Part p -> lines.add(text(p.cell == null ? "part.wall" : "part.inner").withStyle(ChatFormatting.GRAY));
            case Machine m when m.proto.isControl() && Bodies.fault(f, m) != null -> lines.add(Bodies.fault(f, m).copy().withStyle(ChatFormatting.GOLD));
            case Turbine t -> {
                state(lines, f, t);
                lines.add(text("makes", t.output * 20 / 1000, t.most() * 20 / 1000));
            }
            case Reactor r -> {
                state(lines, f, r);
                lines.add(text("temperature", r.degrees()));
                lines.add(text("makes_heat", tenths(r.made() * 20 / 1e6), r.most() * 20 / 1_000_000));
                lines.add(text(r.mode() == Reactor.AUTO ? "rods.auto" : "rods.held", r.rods() / 10));
                lines.add(text("cells", r.cells(), r.used()));
            }
            case Cooler c -> {
                state(lines, f, c);
                lines.add(text("cools", c.cooled() * 20 / FluidNode.UNIT, c.most() * 20 / FluidNode.UNIT));
            }
            case Exchanger e -> state(lines, f, e);
            case Vat v -> lines.add(text("fluid", fluidName(f, v.fluid()), v.amount() / FluidNode.UNIT, v.capacity() / FluidNode.UNIT));
            case Battery b -> {
                lines.add(battery(b));
                if (b.status == Status.NO_POWER) state(lines, f, b);
            }
            case Solar s -> {
                state(lines, f, s);
                lines.add(text("makes", s.output * 20 / 1000, s.proto.watts() / 1000));
            }
            case Engine e -> {
                state(lines, f, e);
                lines.add(text("makes", e.output * 20 / 1000, e.proto.watts() / 1000));
            }
            case LogisticChest c -> {
                lines.add(text(c.served() ? "robots.served" : "robots.no_port").withStyle(c.served() ? ChatFormatting.GRAY : ChatFormatting.GOLD));
                int more = 0;
                for (int i = 0; i < LogisticChest.REQUESTS; i++) {
                    if (c.wants(i) == 0) continue;
                    if (more++ < 4) lines.add(text("robots.wants", item(f, c.wants(i)), c.amount(i)));
                }
                if (more > 4) lines.add(text("robots.wants.more", more - 4));
                if (c.limit < c.item.length) lines.add(text("chest", c.limit, c.item.length));
            }
            case Chest c -> {
                if (c.limit < c.item.length) lines.add(text("chest", c.limit, c.item.length));
            }
            case LaserTurret t -> {
                state(lines, f, t);
                lines.add(text("charge", t.charge() * 100 / LaserTurret.CAPACITY));
            }
            case FlameTurret t -> {
                state(lines, f, t);
                f.segments();
                if (t.fuel() != 0) lines.add(text("fluid", fluidName(f, t.fuel()), t.amount() / 1000, FlameTurret.CAPACITY / 1000));
            }
            case Turret t -> {
                state(lines, f, t);
                if (t.rounds() > 0) lines.add(text("rounds", t.rounds()));
            }
            case Beacon b -> {
                state(lines, f, b);
                int machines = b.machines().size();
                if (machines > 0) lines.add(machines == 1 ? text("beacon.shares.one") : text("beacon.shares", machines));
            }
            case Roboport p -> {
                state(lines, f, p);
                RobotNet net = p.robotNet();
                if (net == null) break;
                for (boolean builders : new boolean[] {false, true}) {
                    Fleet.Crew crew = f.fleet.crew(net, builders);
                    if (crew.all() > 0) lines.add(text(builders ? "robots.crew.builders" : "robots.crew.carriers", crew.free(), crew.all()));
                }
                int orders = f.fleet.orders(net);
                if (orders > 0) lines.add(text("robots.orders", orders));
                if (orders > 0 && f.fleet.crew(net, true).all() == 0) lines.add(text("robots.no_builders").withStyle(ChatFormatting.GOLD));
                else if (net.lacks(f.time()) != 0) lines.add(text("robots.lacks", item(f, net.lacks(f.time()))).withStyle(ChatFormatting.GOLD));
                else if (net.isFull(f.time())) lines.add(text("robots.crowded").withStyle(ChatFormatting.GOLD));
            }
            // Pipes and tanks have nothing to do.
            case FluidNode p when p.getClass() == FluidNode.class -> {}
            case Machine m -> state(lines, f, m);
            default -> {}
        }
        if (n instanceof Big b && b.body() != null && b.body().complete()) lines.add(Bodies.worth(n.proto, b.body().units()));
        if (n instanceof Filtered i && i.filter() != 0) lines.add(text(n instanceof BeltNode ? "splitter.only" : "only", item(f, i.filter())));
        if (n instanceof Crafter c && c.recipe() != null) lines.add(text("makes_item", c.recipe().out().length > 0 ? item(f, c.recipe().out()[0].item())
                : MachineRecipe.Fluid.title(f.catalog.fluids.name(c.recipe().fluidOut()[0].item()))));
        if (n instanceof ferroworks.core.node.RocketSilo silo) {
            lines.add(text(silo.launching() ? "silo.launching" : silo.ready() ? "silo.ready" : "silo.progress", silo.percent()));
            lines.add(text("silo.parts", silo.parts(), ferroworks.core.node.RocketSilo.PARTS));
            if (silo.hasSatellite()) lines.add(text("silo.satellite"));
            if (silo.autoLaunch()) lines.add(text("silo.auto_on"));
            lines.add(text("silo.launched", silo.launched()));
        }
        if (n instanceof Lab) {
            Research.Tech tech = ResearchData.get(level.getServer()).research.current();
            if (tech != null) lines.add(text("researches", Technology.title(ResearchData.get(level.getServer()).research, tech)));
        }
        if (n instanceof Drill d) {
            lines.add(text("ore_left", d.left(f)));
        }
        if (n instanceof Pumpjack p) lines.add(text("oil_rate", p.yield(f) / Pumpjack.PER_PERCENT, tenths(oilPerSecond(p.yield(f)))));
        if (n instanceof Machine m && m.needsElectricity() && m.net != null) {
            int met = (int) (m.net.satisfaction * 100L / Machine.FULL);
            lines.add(met < 100 && m.demand > 0 ? text("draws_part", m.demand * 20 / 1000, met).withStyle(ChatFormatting.GOLD) : text("draws", m.demand * 20 / 1000));
        }
        if (n instanceof Machine m && m.cards.total() > 0) lines.add(text("card.in", m.cards.total(), m.cardSlots()));
        if (n instanceof Machine m && m.beacons() > 0) lines.add(text("beacon.felt").append(": " + m.beacons()));
        if (n.boxes().length > 0) f.segments();
        for (Box b : n.boxes()) if (b.segment != null && b.segment.fluid != 0) lines.add(fluid(f, b.segment));
        if (block.damage > 0) {
            lines.add(text("health", Math.max(0, block.proto.health() - block.damage) * 100 / block.proto.health()).withStyle(ChatFormatting.RED));
        }
        return lines;
    }

    private static Component splitter(Factory f, BeltNode b) {
        if (!b.belt.paired()) return text("splitter.alone").withStyle(ChatFormatting.GOLD);
        return b.filter() == 0 ? order(b) : text("splitter.both", text("splitter.only", item(f, b.filter())), order(b));
    }

    private static Component order(BeltNode b) {
        return text("splitter." + b.belt.first());
    }

    /** What is left in a cell of ore or an oil seep. */
    public static Component deposit(Factory f, Stack s) {
        return s.item() == f.catalog.oil ? text("oil_rate", s.count() / Pumpjack.PER_PERCENT, tenths(oilPerSecond(s.count()))) : text("ore_left", s.count());
    }

    /** What the machine is doing, or what keeps it from working. */
    private static Component why(Factory f, Node n) {
        return Reason.of(f, n).text();
    }

    /** The same in colour, and what the player can do about it. */
    private static void state(List<Component> lines, Factory f, Node n) {
        Reason.Found found = Reason.of(f, n);
        lines.add(found.colored());
        if (found.why().help() != null) lines.add(found.why().help().copy().withStyle(ChatFormatting.GRAY));
    }

    private static Component power(Pole p) {
        return text("network", p.net.demand * 20 / 1000, p.net.capacity * 20 / 1000, p.net.satisfaction * 100L / Machine.FULL);
    }

    private static String megajoules(long joules) {
        return String.format(Locale.ROOT, "%,.1f", joules / 1e6);
    }

    /** How full it is, and how much goes in or out. */
    private static Component battery(Battery b) {
        String key = b.moved > 0 ? "battery.charges" : b.moved < 0 ? "battery.gives" : "battery";
        return text(key, megajoules(b.charge()), megajoules(b.capacity()), Math.abs(b.moved) * 20 / 1000);
    }

    private static Component coupler(Coupler c) {
        return text(c.net == null ? "coupler.no_pole" : c.gives() ? "coupler.gives" : "coupler.takes");
    }

    private static Component fluidName(Factory f, int fluid) {
        return MachineRecipe.Fluid.title(fluid == 0 ? "none" : f.catalog.fluids.name(fluid));
    }

    private static Component fluid(Factory f, Segment s) {
        if (s.fluid == f.catalog.fluids.id(Heat.NAME)) return text("temperature", Heat.degrees(s));
        return text("fluid", fluidName(f, s.fluid), s.amount / FluidNode.UNIT, s.capacity / FluidNode.UNIT);
    }

    private static double oilPerSecond(int yield) {
        return yield / (double) Pumpjack.PER_PERCENT / 10;
    }

    private static String tenths(double n) {
        return String.format(Locale.ROOT, "%.1f", n);
    }

    private static Component item(Factory f, int item) {
        return Content.item(f.catalog, item).getDescription();
    }

    private static MutableComponent text(String key, Object... with) {
        return Component.translatable("message.ferroworks." + key, with);
    }
}
