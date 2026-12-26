package ferroworks.mod.net;

import ferroworks.core.Catalog;
import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Recipe;
import ferroworks.core.Research;
import ferroworks.core.Shape;
import ferroworks.core.belt.Line;
import ferroworks.core.fluid.Cooler;
import ferroworks.core.fluid.Heat;
import ferroworks.core.fluid.Reactor;
import ferroworks.core.fluid.Turbine;
import ferroworks.core.fluid.Vat;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Body;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.power.Battery;
import ferroworks.core.robot.Flight;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Robot;
import ferroworks.mod.ClientHooks;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.armor.Suits;
import ferroworks.mod.block.Handling;
import ferroworks.mod.robot.AreaItem;
import ferroworks.mod.robot.BookItem;
import ferroworks.mod.research.ResearchData;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the server tells clients about the factory. Items are sent as registry numbers. */
public final class Packets {
    private Packets() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("10");
        r.playToClient(Nodes.TYPE, Nodes.CODEC, (p, c) -> ClientHooks.receiver.nodes(p));
        r.playToClient(Lines.TYPE, Lines.CODEC, (p, c) -> ClientHooks.receiver.lines(p));
        r.playToServer(Turn.TYPE, Turn.CODEC, (p, c) -> {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack s = c.player().getItemInHand(hand);
                if (!(s.getItem() instanceof AreaItem item)) continue;
                item.turn(s, c.player());
                return;
            }
        });
        r.playToServer(Leaf.TYPE, Leaf.CODEC, (p, c) -> {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack s = c.player().getItemInHand(hand);
                if (!(s.getItem() instanceof BookItem)) continue;
                BookItem.leaf(s, p.by, c.player());
                return;
            }
        });
        r.playToClient(Flights.TYPE, Flights.CODEC, (p, c) -> ClientHooks.receiver.flights(p));
        r.playToClient(Orders.TYPE, Orders.CODEC, (p, c) -> ClientHooks.receiver.orders(p));
        r.playToServer(Act.TYPE, Act.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer player) Handling.act(player, p.pos, p.deed);
        });
        r.playToClient(ResearchState.TYPE, ResearchState.CODEC, (p, c) -> ClientHooks.receiver.research(p, c.player().registryAccess()));
        r.playToServer(Queue.TYPE, Queue.CODEC, (p, c) -> {
            if (!(c.player() instanceof ServerPlayer player) || player.isSpectator()) return;
            Research research = ResearchData.get(player.server).research;
            if (p.add) research.enqueueAll(p.tech);
            else research.dequeue(p.tech);
        });
        r.playToClient(Aims.TYPE, Aims.CODEC, (p, c) -> ClientHooks.receiver.aims(p));
        r.playToClient(Meter.TYPE, Meter.CODEC, (p, c) -> ClientHooks.receiver.meter(p));
        r.playToClient(Big.TYPE, Big.CODEC, (p, c) -> ClientHooks.receiver.big(p));
        r.playToClient(Preview.TYPE, Preview.CODEC, (p, c) -> ClientHooks.receiver.preview(p));
        r.playToClient(Arms.TYPE, Arms.CODEC, (p, c) -> ClientHooks.receiver.arms(p));
        r.playToClient(CircuitWires.TYPE, CircuitWires.CODEC, (p, c) -> ClientHooks.receiver.circuitWires(p));
        r.playToClient(CircuitState.TYPE, CircuitState.CODEC, (p, c) -> ClientHooks.receiver.circuitState(p));
        r.playToServer(CircuitEdit.TYPE, CircuitEdit.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer player && player.containerMenu instanceof ferroworks.mod.menu.NodeMenu menu) menu.circuitEdit(player, p);
        });
        r.playToServer(TrainEdit.TYPE, TrainEdit.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer player && player.containerMenu instanceof ferroworks.mod.menu.TrainMenu menu) menu.edit(player, p);
        });
        r.playToClient(TrainState.TYPE, TrainState.CODEC, (p, c) -> ClientHooks.receiver.trainState(p));
        r.playToClient(Trains.TYPE, Trains.CODEC, (p, c) -> ClientHooks.receiver.trains(p));
        r.playToServer(ArmorKey.TYPE, ArmorKey.CODEC, (p, c) -> {
            if (!(c.player() instanceof ServerPlayer player)) return;
            if (p.discharge) Suits.discharge(player);
            else Suits.open(player);
        });
        r.playToClient(Beams.TYPE, Beams.CODEC, (p, c) -> ClientHooks.receiver.beams(p));
        r.playToClient(Rockets.TYPE, Rockets.CODEC, (p, c) -> ClientHooks.receiver.rockets(p));
    }

    private static int itemOut(Catalog c, int id) {
        return id == 0 ? 0 : BuiltInRegistries.ITEM.getId(Content.item(c, id));
    }

    /** All circuit wires of the dimension, as pairs of positions with the side and colour in the lowest bits. */
    public record CircuitWires(long[] wires) implements CustomPacketPayload {
        public static final Type<CircuitWires> TYPE = new Type<>(Ferroworks.id("circuit_wires"));
        static final StreamCodec<RegistryFriendlyByteBuf, CircuitWires> CODEC = StreamCodec.of((b, p) -> b.writeLongArray(p.wires), b -> new CircuitWires(b.readLongArray()));

        public static CircuitWires of(Factory f) {
            List<ferroworks.core.circuit.Circuits.Wire> list = f.circuits.wires();
            long[] out = new long[list.size() * 3];
            for (int i = 0; i < list.size(); i++) {
                var w = list.get(i);
                out[i * 3] = w.a();
                out[i * 3 + 1] = w.b();
                out[i * 3 + 2] = w.sideA() | w.sideB() << 1 | w.color() << 2;
            }
            return new CircuitWires(out);
        }

        @Override
        public Type<CircuitWires> type() {
            return TYPE;
        }
    }

    /** What the open machine window shows about circuits: the settings, and the signals that come in and go out. */
    public record CircuitState(long pos, String setup, int colors, boolean enabled, List<String> inNames, int[] inValues,
                               List<String> outNames, int[] outValues) implements CustomPacketPayload {
        public static final Type<CircuitState> TYPE = new Type<>(Ferroworks.id("circuit_state"));
        static final StreamCodec<RegistryFriendlyByteBuf, CircuitState> CODEC = StreamCodec.of((b, p) -> {
            b.writeLong(p.pos);
            b.writeUtf(p.setup);
            b.writeByte(p.colors);
            b.writeBoolean(p.enabled);
            writeSignals(b, p.inNames, p.inValues);
            writeSignals(b, p.outNames, p.outValues);
        }, b -> {
            long pos = b.readLong();
            String setup = b.readUtf();
            int colors = b.readByte();
            boolean enabled = b.readBoolean();
            List<String> inNames = new ArrayList<>();
            int[] inValues = readSignals(b, inNames);
            List<String> outNames = new ArrayList<>();
            int[] outValues = readSignals(b, outNames);
            return new CircuitState(pos, setup, colors, enabled, inNames, inValues, outNames, outValues);
        });

        private static void writeSignals(RegistryFriendlyByteBuf b, List<String> names, int[] values) {
            b.writeVarInt(names.size());
            for (int i = 0; i < names.size(); i++) {
                b.writeUtf(names.get(i));
                b.writeInt(values[i]);
            }
        }

        private static int[] readSignals(RegistryFriendlyByteBuf b, List<String> names) {
            int n = Math.min(b.readVarInt(), 256);
            int[] values = new int[n];
            for (int i = 0; i < n; i++) {
                names.add(b.readUtf());
                values[i] = b.readInt();
            }
            return values;
        }

        @Override
        public Type<CircuitState> type() {
            return TYPE;
        }
    }

    /** A change that the player makes in the circuit part of a machine window. */
    public record CircuitEdit(long pos, int action, int index, int value, String signal) implements CustomPacketPayload {
        public static final Type<CircuitEdit> TYPE = new Type<>(Ferroworks.id("circuit_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, CircuitEdit> CODEC = StreamCodec.of((b, p) -> {
            b.writeLong(p.pos);
            b.writeVarInt(p.action);
            b.writeVarInt(p.index);
            b.writeInt(p.value);
            b.writeUtf(p.signal);
        }, b -> new CircuitEdit(b.readLong(), b.readVarInt(), b.readVarInt(), b.readInt(), b.readUtf()));

        @Override
        public Type<CircuitEdit> type() {
            return TYPE;
        }
    }

    /** A change that the player makes in the window of a locomotive or train stop. */
    public record TrainEdit(int action, int index, int value, String text) implements CustomPacketPayload {
        public static final Type<TrainEdit> TYPE = new Type<>(Ferroworks.id("train_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, TrainEdit> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.action);
            b.writeVarInt(p.index);
            b.writeInt(p.value);
            b.writeUtf(p.text);
        }, b -> new TrainEdit(b.readVarInt(), b.readVarInt(), b.readInt(), b.readUtf()));

        @Override
        public Type<TrainEdit> type() {
            return TYPE;
        }
    }

    /** What the open window of a locomotive or train stop shows besides its numbers: the schedule, names and status. */
    public record TrainState(String name, String status, List<String> stops, int[] waits, int[] seconds, String train) implements CustomPacketPayload {
        public static final Type<TrainState> TYPE = new Type<>(Ferroworks.id("train_state"));
        static final StreamCodec<RegistryFriendlyByteBuf, TrainState> CODEC = StreamCodec.of((b, p) -> {
            b.writeUtf(p.name);
            b.writeUtf(p.status);
            b.writeVarInt(p.stops.size());
            for (int i = 0; i < p.stops.size(); i++) {
                b.writeUtf(p.stops.get(i));
                b.writeByte(p.waits[i]);
                b.writeVarInt(p.seconds[i]);
            }
            b.writeUtf(p.train);
        }, b -> {
            String name = b.readUtf(), status = b.readUtf();
            int n = b.readVarInt();
            List<String> stops = new ArrayList<>();
            int[] waits = new int[n], seconds = new int[n];
            for (int i = 0; i < n; i++) {
                stops.add(b.readUtf());
                waits[i] = b.readByte();
                seconds[i] = b.readVarInt();
            }
            return new TrainState(name, status, stops, waits, seconds, b.readUtf());
        });

        @Override
        public Type<TrainState> type() {
            return TYPE;
        }
    }

    /** All rolling stock, for drawing it. Positions are in 64ths of a block. */
    public record Trains(List<Info> cars) implements CustomPacketPayload {
        /** @param kind 0 locomotive, 1 cargo wagon, 2 fluid wagon */
        public record Info(long id, int kind, int x, int y, int z, int yaw, boolean moving, int fill) {}

        public static final Type<Trains> TYPE = new Type<>(Ferroworks.id("trains"));
        static final StreamCodec<RegistryFriendlyByteBuf, Trains> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.cars.size());
            for (Info i : p.cars) {
                b.writeVarLong(i.id);
                b.writeByte(i.kind | (i.moving ? 4 : 0));
                b.writeInt(i.x);
                b.writeInt(i.y);
                b.writeInt(i.z);
                b.writeShort(i.yaw);
                b.writeByte(i.fill);
            }
        }, b -> {
            List<Info> cars = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) {
                long id = b.readVarLong();
                int flags = b.readByte();
                cars.add(new Info(id, flags & 3, b.readInt(), b.readInt(), b.readInt(), b.readShort(), (flags & 4) != 0, b.readByte()));
            }
            return new Trains(cars);
        });

        @Override
        public Type<Trains> type() {
            return TYPE;
        }
    }

    /** Rocket silos with a finished rocket in the launch bay, or a rocket on its way up. */
    public record Rockets(List<Info> silos) implements CustomPacketPayload {
        /**
         * @param middle the middle of the floor of the launch bay
         * @param ticks  ticks since the launch started, or -1 while the rocket waits
         * @param rx, rz the direction to the right of the front
         */
        /**
         * @param progress how far the rocket is built, in thousandths
         */
        public record Info(long silo, long middle, int ticks, int rx, int rz, int progress) {}

        public static final Type<Rockets> TYPE = new Type<>(Ferroworks.id("rockets"));
        static final StreamCodec<RegistryFriendlyByteBuf, Rockets> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.silos.size());
            for (Info i : p.silos) {
                b.writeLong(i.silo);
                b.writeLong(i.middle);
                b.writeVarInt(i.ticks + 1);
                b.writeByte(i.rx + 1);
                b.writeByte(i.rz + 1);
                b.writeVarInt(i.progress);
            }
        }, b -> {
            List<Info> silos = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) {
                silos.add(new Info(b.readLong(), b.readLong(), b.readVarInt() - 1, b.readByte() - 1, b.readByte() - 1, b.readVarInt()));
            }
            return new Rockets(silos);
        });

        @Override
        public Type<Rockets> type() {
            return TYPE;
        }
    }

    /** Turrets that have just fired. */
    public record Aims(List<Info> aims) implements CustomPacketPayload {
        /** @param entity the enemy, or 0 when it is a nest */
        public record Info(long turret, int entity, Vec3 at) {}

        public static final Type<Aims> TYPE = new Type<>(Ferroworks.id("aims"));
        static final StreamCodec<RegistryFriendlyByteBuf, Aims> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.aims.size());
            for (Info i : p.aims) {
                b.writeVarLong(i.turret);
                b.writeVarInt(i.entity);
                b.writeVec3(i.at);
            }
        }, b -> {
            List<Info> aims = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) aims.add(new Info(b.readVarLong(), b.readVarInt(), b.readVec3()));
            return new Aims(aims);
        });

        @Override
        public Type<Aims> type() {
            return TYPE;
        }
    }

    /**
     * What a pollution meter shows: a square of cells around the player, row by row from the north west.
     *
     * @param air       units of pollution in each cell
     * @param nests     nests in each cell that have been seen
     * @param evolution in thousandths
     */
    public record Meter(int size, int[] air, int[] nests, int evolution) implements CustomPacketPayload {
        public static final Type<Meter> TYPE = new Type<>(Ferroworks.id("meter"));
        static final StreamCodec<RegistryFriendlyByteBuf, Meter> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.size);
            b.writeVarIntArray(p.air);
            b.writeVarIntArray(p.nests);
            b.writeVarInt(p.evolution);
        }, b -> new Meter(b.readVarInt(), b.readVarIntArray(), b.readVarIntArray(), b.readVarInt()));

        @Override
        public Type<Meter> type() {
            return TYPE;
        }
    }

    /** Show or toggle the hologram of the larger machine whose control block is here. */
    public record Preview(long control, boolean toggle) implements CustomPacketPayload {
        public static final Type<Preview> TYPE = new Type<>(Ferroworks.id("preview"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Preview> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, Preview::control, ByteBufCodecs.BOOL, Preview::toggle, Preview::new);

        @Override
        public Type<Preview> type() {
            return TYPE;
        }
    }

    /** How big machines look at the moment. */
    public record Big(List<Info> machines) implements CustomPacketPayload {
        /**
         * @param control where the control block is
         * @param on      true while it works
         * @param load    how hard it works, up to {@link #STEPS}
         * @param fluid   what is inside of a tank, as a place in {@link Content#FLUIDS} from 1, or 0. For a reactor 1
         *                while it is too hot
         * @param level   how full a tank is, or how far up the rods of a reactor are, up to {@link #STEPS}
         * @param fault   where the first thing is that keeps it from being complete
         * @param corner  where the control block is among joined blocks, see {@link Body#corner}
         */
        public record Info(long control, Shape.Size size, int corner, boolean complete, boolean on, int load, int fluid, int level, long fault) {}

        public static final int STEPS = 200;
        public static final Type<Big> TYPE = new Type<>(Ferroworks.id("big"));
        static final StreamCodec<RegistryFriendlyByteBuf, Big> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.machines.size());
            for (Info i : p.machines) {
                b.writeLong(i.control);
                b.writeByte(i.size.width());
                b.writeByte(i.size.height());
                b.writeByte(i.size.depth());
                b.writeByte((i.complete ? 1 : 0) | (i.on ? 2 : 0) | i.corner << 2);
                b.writeVarInt(i.load);
                b.writeVarInt(i.fluid);
                b.writeVarInt(i.level);
                b.writeLong(i.fault);
            }
        }, b -> {
            List<Info> machines = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) {
                long control = b.readLong();
                Shape.Size size = new Shape.Size(b.readByte(), b.readByte(), b.readByte());
                int flags = b.readByte();
                machines.add(new Info(control, size, flags >> 2 & 7, (flags & 1) != 0, (flags & 2) != 0, b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readLong()));
            }
            return new Big(machines);
        });

        public static Info of(Factory f, Body b) {
            Node n = b.control;
            boolean on = n.status == Node.Status.WORKING || n.status == Node.Status.LOW_POWER;
            int load = 0, fluid = 0, level = 0;
            if (n instanceof Turbine t && t.most() > 0) load = share(t.output, t.most());
            else if (on && n instanceof Machine m) load = !m.needsElectricity() ? STEPS : m.net == null ? 0 : share(m.net.satisfaction, Machine.FULL);
            if (n instanceof Cooler c && c.most() > 0) load = share(c.cooled(), c.most());
            if (n instanceof Reactor r && b.complete()) {
                load = share(r.made(), r.most());
                level = share(r.rods(), Reactor.UP);
                fluid = r.tripped() || r.degrees() >= Heat.MOST ? 1 : 0;
            }
            if (n instanceof Vat v && v.fluid() != 0 && v.capacity() > 0) {
                fluid = Content.FLUIDS.indexOf(f.catalog.fluids.name(v.fluid())) + 1;
                level = share(v.amount(), v.capacity());
            }
            if (n instanceof Battery a) {
                load = 0;
                level = a.capacity() == 0 ? 0 : share(a.charge(), a.capacity());
            }
            if (n instanceof Crafter c && c.recipe() != null) {
                Recipe r = c.recipe();
                // The colour in a vessel is that of what comes out, or else of what goes in.
                if (b.shape == Shape.VESSEL || b.shape == Shape.MIXER) fluid = Content.FLUIDS.indexOf(r.fluidOut().length + r.fluidIn().length == 0 ? "water"
                        : f.catalog.fluids.name((r.fluidOut().length > 0 ? r.fluidOut() : r.fluidIn())[0].item())) + 1;
                if (b.shape == Shape.LINE) fluid = itemOut(f.catalog, r.out()[0].item());
            }
            return new Info(n.pos, b.size(), b.corner(), b.complete(), on, load, fluid, level, b.complete() ? 0 : b.faultAt());
        }

        /** Rounded up, so that a little is more than nothing. */
        private static int share(long n, long of) {
            return (int) Math.min(STEPS, Math.ceil((double) n * STEPS / of));
        }

        @Override
        public Type<Big> type() {
            return TYPE;
        }
    }

    /**
     * Everything about the research of the world.
     *
     * @param labs     labs that have electricity
     * @param strength what they do together, in thousandths of a simple lab
     */
    public record ResearchState(List<String> done, Map<String, Long> progress, List<String> queue, Map<String, Integer> levels, int labs, long strength) implements CustomPacketPayload {
        public static final Type<ResearchState> TYPE = new Type<>(Ferroworks.id("research"));
        private static final StreamCodec<ByteBuf, List<String>> NAMES = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
        static final StreamCodec<RegistryFriendlyByteBuf, ResearchState> CODEC = StreamCodec.composite(
                NAMES, ResearchState::done, ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_LONG), ResearchState::progress,
                NAMES, ResearchState::queue, ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT), ResearchState::levels,
                ByteBufCodecs.VAR_INT, ResearchState::labs, ByteBufCodecs.VAR_LONG, ResearchState::strength, ResearchState::new);

        public static ResearchState of(Research r, int labs, long strength) {
            return new ResearchState(List.copyOf(r.done()), Map.copyOf(r.progress()), List.copyOf(r.queue()), Map.copyOf(r.levels()), labs, strength);
        }

        @Override
        public Type<ResearchState> type() {
            return TYPE;
        }
    }

    /** The player adds a technology to the queue or takes it out. */
    public record Queue(String tech, boolean add) implements CustomPacketPayload {
        public static final Type<Queue> TYPE = new Type<>(Ferroworks.id("queue"));
        static final StreamCodec<RegistryFriendlyByteBuf, Queue> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Queue::tech, ByteBufCodecs.BOOL, Queue::add, Queue::new);

        @Override
        public Type<Queue> type() {
            return TYPE;
        }
    }

    /** The player wants to turn the blueprint in their hand. */
    public record Turn() implements CustomPacketPayload {
        public static final Type<Turn> TYPE = new Type<>(Ferroworks.id("turn"));
        static final StreamCodec<RegistryFriendlyByteBuf, Turn> CODEC = StreamCodec.unit(new Turn());

        @Override
        public Type<Turn> type() {
            return TYPE;
        }
    }

    /** The player opens another page of the book in their hand. */
    public record Leaf(int by) implements CustomPacketPayload {
        public static final Type<Leaf> TYPE = new Type<>(Ferroworks.id("leaf"));
        static final StreamCodec<ByteBuf, Leaf> CODEC = ByteBufCodecs.VAR_INT.map(Leaf::new, Leaf::by);

        @Override
        public Type<Leaf> type() {
            return TYPE;
        }
    }

    /** The player wants to see the equipment of their armour, or uses its discharge defence. */
    public record ArmorKey(boolean discharge) implements CustomPacketPayload {
        public static final Type<ArmorKey> TYPE = new Type<>(Ferroworks.id("armor_key"));
        static final StreamCodec<ByteBuf, ArmorKey> CODEC = ByteBufCodecs.BOOL.map(ArmorKey::new, ArmorKey::discharge);

        @Override
        public Type<ArmorKey> type() {
            return TYPE;
        }
    }

    /**
     * What the armour of a player does.
     *
     * @param to where it hits, nothing for a shield
     */
    public record Beams(int kind, int player, List<Vec3> to) implements CustomPacketPayload {
        public static final int LASER = 0, ARC = 1, SHIELD = 2;
        public static final Type<Beams> TYPE = new Type<>(Ferroworks.id("beams"));
        static final StreamCodec<RegistryFriendlyByteBuf, Beams> CODEC = StreamCodec.of((b, p) -> {
            b.writeByte(p.kind);
            b.writeVarInt(p.player);
            b.writeVarInt(p.to.size());
            for (Vec3 v : p.to) b.writeVec3(v);
        }, b -> {
            int kind = b.readByte(), player = b.readVarInt();
            List<Vec3> to = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) to.add(b.readVec3());
            return new Beams(kind, player, to);
        });

        @Override
        public Type<Beams> type() {
            return TYPE;
        }
    }

    /** Robots that have set out for another place or came into view, and ids of those that are gone. */
    public record Flights(List<Info> flew, long[] gone) implements CustomPacketPayload {
        /**
         * @param load   what it carries, or 0
         * @param flight with a start that is counted from now
         */
        public record Info(long id, boolean builder, boolean charging, int load, Flight flight) {}

        /** Parts of a block and of a tick that are worth telling. */
        private static final double FINE = 32, TIME = 8;
        public static final Type<Flights> TYPE = new Type<>(Ferroworks.id("flights"));
        static final StreamCodec<RegistryFriendlyByteBuf, Flights> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.flew.size());
            for (Info i : p.flew) {
                b.writeVarLong(i.id);
                b.writeByte((i.builder ? 1 : 0) | (i.charging ? 2 : 0));
                b.writeVarInt(i.load);
                Flight f = i.flight;
                for (double d : new double[]{f.x0(), f.y0(), f.z0(), f.x1(), f.y1(), f.z1(), f.top()}) b.writeInt((int) Math.round(d * FINE));
                b.writeInt((int) Math.round(f.start() * TIME));
                b.writeVarInt(f.ticks());
            }
            b.writeLongArray(p.gone);
        }, b -> {
            List<Info> flew = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) {
                long id = b.readVarLong();
                int flags = b.readByte(), load = b.readVarInt();
                double[] d = new double[7];
                for (int i = 0; i < d.length; i++) d[i] = b.readInt() / FINE;
                flew.add(new Info(id, (flags & 1) != 0, (flags & 2) != 0, load, new Flight(d[0], d[1], d[2], d[3], d[4], d[5], d[6], b.readInt() / TIME, b.readVarInt())));
            }
            return new Flights(flew, b.readLongArray());
        });

        public static Info of(Factory f, Robot r) {
            Flight w = r.flight();
            // Whoever has arrived long ago only needs to know where.
            double start = Math.max(w.start() - f.time(), -100_000);
            return new Info(r.id, r.builder, r.charging(), r.load() == null ? 0 : itemOut(f.catalog, r.load().item()),
                    new Flight(w.x0(), w.y0(), w.z0(), w.x1(), w.y1(), w.z1(), w.top(), start, w.ticks()));
        }

        @Override
        public Type<Flights> type() {
            return TYPE;
        }
    }

    /** Orders for construction robots that came into view or were given, and the places of those that are over. */
    public record Orders(List<Info> added, long[] gone) implements CustomPacketPayload {
        /** @param state what shall be there, or what is there when it shall be taken away */
        public record Info(long pos, Order.Kind kind, BlockState state) {}

        public static final Type<Orders> TYPE = new Type<>(Ferroworks.id("orders"));
        private static final StreamCodec<ByteBuf, BlockState> STATE = ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY);
        static final StreamCodec<RegistryFriendlyByteBuf, Orders> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.added.size());
            for (Info i : p.added) {
                b.writeLong(i.pos);
                b.writeByte(i.kind.ordinal());
                STATE.encode(b, i.state);
            }
            b.writeLongArray(p.gone);
        }, b -> {
            List<Info> added = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) added.add(new Info(b.readLong(), Order.Kind.values()[b.readByte()], STATE.decode(b)));
            return new Orders(added, b.readLongArray());
        });

        @Override
        public Type<Orders> type() {
            return TYPE;
        }
    }

    /** The player has pressed a key while looking at a machine. */
    public record Act(BlockPos pos, Handling.Deed deed) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Ferroworks.id("act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Act::pos,
                NeoForgeStreamCodecs.enumCodec(Handling.Deed.class), Act::deed, Act::new);

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }

    /** Machines that came into view or were built, and ids of machines that are gone. */
    public record Nodes(List<Info> added, long[] gone) implements CustomPacketPayload {
        /**
         * @param held  what an inserter holds, or the filter of a splitter
         * @param phase where the arm of an inserter is, or what a splitter does first
         */
        public record Info(String proto, long id, long pos, Dir dir, boolean exit, int held, int phase) {}

        public static final Type<Nodes> TYPE = new Type<>(Ferroworks.id("nodes"));
        static final StreamCodec<RegistryFriendlyByteBuf, Nodes> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.added.size());
            for (Info i : p.added) {
                b.writeUtf(i.proto);
                b.writeVarLong(i.id);
                b.writeLong(i.pos);
                b.writeByte(i.dir.ordinal() | (i.exit ? 8 : 0));
                b.writeVarInt(i.held);
                b.writeVarInt(i.phase);
            }
            b.writeLongArray(p.gone);
        }, b -> {
            List<Info> added = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) {
                String proto = b.readUtf();
                long id = b.readVarLong(), pos = b.readLong();
                int flags = b.readByte();
                added.add(new Info(proto, id, pos, Dir.ALL[flags & 3], (flags & 8) != 0, b.readVarInt(), b.readVarInt()));
            }
            return new Nodes(added, b.readLongArray());
        });

        public static Nodes of(Factory f, Collection<Node> nodes, LongList gone) {
            List<Info> list = new ArrayList<>(nodes.size());
            for (Node n : nodes) {
                Arms.Info i = Arms.of(f, n);
                list.add(new Info(n.proto.name(), n.id, n.pos, n.dir, n instanceof BeltNode b && b.isExit(), i.held, i.phase));
            }
            return new Nodes(list, gone.toLongArray());
        }

        @Override
        public Type<Nodes> type() {
            return TYPE;
        }
    }

    /** Copies of belt lines. The client moves the items on its own until the next copy. */
    public record Lines(List<Info> lines) implements CustomPacketPayload {
        /** @param lanes per lane, pairs of item and gap */
        public record Info(long front, int tiles, int[][] lanes) {}

        public static final Type<Lines> TYPE = new Type<>(Ferroworks.id("lines"));
        static final StreamCodec<RegistryFriendlyByteBuf, Lines> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.lines.size());
            for (Info i : p.lines) {
                b.writeLong(i.front);
                b.writeVarInt(i.tiles);
                b.writeVarIntArray(i.lanes[0]);
                b.writeVarIntArray(i.lanes[1]);
            }
        }, b -> {
            List<Info> lines = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) {
                lines.add(new Info(b.readLong(), b.readVarInt(), new int[][]{b.readVarIntArray(), b.readVarIntArray()}));
            }
            return new Lines(lines);
        });

        public static Lines of(Factory f, List<Line> lines) {
            List<Info> list = new ArrayList<>(lines.size());
            for (Line l : lines) {
                int[][] lanes = {l.lanes[0].copy(), l.lanes[1].copy()};
                for (int[] lane : lanes) {
                    int last = 0, out = 0;
                    for (int i = 0; i < lane.length; i += 2) {
                        // Belts mostly carry long runs of one item.
                        if (i == 0 || lane[i] != last) {
                            last = lane[i];
                            out = itemOut(f.catalog, last);
                        }
                        lane[i] = out;
                    }
                }
                list.add(new Info(l.front().pos, l.tileCount(), lanes));
            }
            return new Lines(list);
        }

        @Override
        public Type<Lines> type() {
            return TYPE;
        }
    }

    /** Inserters that have just picked something up or put it down, and splitters that a player has set. */
    public record Arms(List<Info> arms) implements CustomPacketPayload {
        public record Info(long id, int held, int phase) {}

        public static final Type<Arms> TYPE = new Type<>(Ferroworks.id("arms"));
        static final StreamCodec<RegistryFriendlyByteBuf, Arms> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.arms.size());
            for (Info i : p.arms) {
                b.writeVarLong(i.id);
                b.writeVarInt(i.held);
                b.writeVarInt(i.phase);
            }
        }, b -> {
            List<Info> arms = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) arms.add(new Info(b.readVarLong(), b.readVarInt(), b.readVarInt()));
            return new Arms(arms);
        });

        public static Arms of(Factory f, List<Node> nodes) {
            return new Arms(nodes.stream().map(n -> of(f, n)).toList());
        }

        static Info of(Factory f, Node n) {
            return switch (n) {
                case Inserter i -> new Info(i.id, itemOut(f.catalog, i.held()), i.phase());
                case BeltNode b -> new Info(b.id, itemOut(f.catalog, b.filter()), b.belt.first());
                default -> new Info(n.id, 0, 0);
            };
        }

        @Override
        public Type<Arms> type() {
            return TYPE;
        }
    }
}
