package ferroworks.mod.blueprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.core.Factory;
import ferroworks.core.Halls;
import ferroworks.core.Proto;
import ferroworks.core.Recipe;
import ferroworks.core.Shape;
import ferroworks.core.Shape.Cell;
import ferroworks.core.belt.Belt;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Filtered;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.core.robot.LogisticChest;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import ferroworks.mod.Giants;
import ferroworks.mod.block.MachineBlock;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToIntBiFunction;

/**
 * What a blueprint item remembers: first one corner, then the blocks between two corners.
 *
 * @param corner set between the first and the second click
 * @param turns  quarter turns clockwise for the next paste
 */
public record Blueprint(Optional<BlockPos> corner, BlockPos size, List<Entry> blocks, int turns, List<Wire> wires) {
    /** A circuit wire between two blocks of the copy, by their offsets, with the side of each and the colour. */
    public record Wire(BlockPos a, BlockPos b, int sides) {
        static final Codec<Wire> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("a").forGetter(Wire::a), BlockPos.CODEC.fieldOf("b").forGetter(Wire::b),
                Codec.INT.optionalFieldOf("sides", 0).forGetter(Wire::sides)).apply(i, Wire::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Wire> STREAM = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Wire::a, BlockPos.STREAM_CODEC, Wire::b, ByteBufCodecs.VAR_INT, Wire::sides, Wire::new);
    }

    public static final Blueprint EMPTY = new Blueprint(Optional.empty(), BlockPos.ZERO, List.of(), 0, List.of());
    /** Longest side of the copied area, and most blocks in it. */
    public static final int MAX_SIDE = 32, MAX_BLOCKS = 4096;

    /**
     * What the player has set on a machine. Upgrade cards belong to it, but nothing else that is inside.
     *
     * @param fluid what an input or output block of a big machine is set to
     * @param first what a splitter does first, as in {@link Belt#first}
     * @param size  width, height and depth of a big machine, or zero. For joined blocks it is where they are, see {@link Body#reach}
     * @param cards how many upgrade cards there are of each kind
     * @param asks  what a logistic chest asks for
     * @param rules what else robots do for a logistic chest: 1 to bring from buffer chests, 2 to carry away the rest
     * @param apart true for the control block of a larger machine that nobody has joined yet
     */
    public record Settings(String recipe, String filter, String fluid, int limit, int first, BlockPos size, Map<String, Integer> cards, List<Ask> asks, int rules, boolean apart, String circuit) {
        /** One item that a logistic chest asks for. */
        public record Ask(String item, int count) {
            static final Codec<Ask> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.STRING.fieldOf("item").forGetter(Ask::item), Codec.INT.fieldOf("count").forGetter(Ask::count)).apply(i, Ask::new));
            static final StreamCodec<ByteBuf, List<Ask>> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Ask::item, ByteBufCodecs.VAR_INT, Ask::count, Ask::new)
                    .apply(ByteBufCodecs.list(LogisticChest.REQUESTS));
        }

        public static final Settings NONE = new Settings("", "", "", -1, 0, BlockPos.ZERO, Map.of(), List.of(), 0, false, "");
        /** For a control block whose machine the player still has to join. */
        static final Settings APART = new Settings("", "", "", -1, 0, BlockPos.ZERO, Map.of(), List.of(), 0, true, "");
        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("recipe", "").forGetter(Settings::recipe),
                Codec.STRING.optionalFieldOf("filter", "").forGetter(Settings::filter),
                Codec.STRING.optionalFieldOf("fluid", "").forGetter(Settings::fluid),
                Codec.INT.optionalFieldOf("limit", -1).forGetter(Settings::limit),
                Codec.INT.optionalFieldOf("first", 0).forGetter(Settings::first),
                BlockPos.CODEC.optionalFieldOf("size", BlockPos.ZERO).forGetter(Settings::size),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("cards", Map.of()).forGetter(Settings::cards),
                Ask.CODEC.sizeLimitedListOf(LogisticChest.REQUESTS).optionalFieldOf("asks", List.of()).forGetter(Settings::asks),
                Codec.INT.optionalFieldOf("rules", 0).forGetter(Settings::rules),
                Codec.BOOL.optionalFieldOf("apart", false).forGetter(Settings::apart),
                Codec.STRING.optionalFieldOf("circuit", "").forGetter(Settings::circuit)).apply(i, Settings::new));
        private static final StreamCodec<ByteBuf, Map<String, Integer>> CARDS = ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT, 64);
        static final StreamCodec<RegistryFriendlyByteBuf, Settings> STREAM = StreamCodec.of((b, s) -> {
            b.writeUtf(s.recipe);
            b.writeUtf(s.filter);
            b.writeUtf(s.fluid);
            b.writeVarInt(s.limit);
            b.writeVarInt(s.first);
            b.writeBlockPos(s.size);
            CARDS.encode(b, s.cards);
            Ask.STREAM.encode(b, s.asks);
            b.writeByte(s.rules);
            b.writeBoolean(s.apart);
            b.writeUtf(s.circuit);
        }, b -> new Settings(b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readBlockPos(), CARDS.decode(b), Ask.STREAM.decode(b), b.readByte(), b.readBoolean(), b.readUtf()));

        public static Settings of(Factory f, Node n) {
            if (n == null) return NONE;
            String recipe = n instanceof Crafter c && !c.isFurnace() && c.recipe() != null ? c.recipe().name() : "";
            String filter = n instanceof Filtered i && i.filter() != 0 ? f.catalog.items.name(i.filter()) : "";
            String fluid = n instanceof Port p && p.fluid() != 0 ? f.catalog.fluids.name(p.fluid()) : "";
            int limit = n instanceof Chest c && c.limit != c.item.length ? c.limit : -1, first = n instanceof BeltNode b ? b.belt.first() : 0;
            BlockPos size = BlockPos.ZERO;
            if (n instanceof Big b && b.body() != null) {
                int[] r = b.body().reach();
                size = b.body().shape == Shape.JOINED ? new BlockPos(r[0], r[1], r[2]) : new BlockPos(b.body().size().width(), b.body().size().height(), b.body().size().depth());
            }
            Map<String, Integer> cards = new HashMap<>();
            if (n instanceof Machine m) for (int i = 0; i < m.cards.kinds(); i++) cards.put(f.catalog.items.name(m.cards.item(i)), m.cards.count(i));
            List<Ask> asks = new ArrayList<>();
            int rules = 0;
            if (n instanceof LogisticChest c) {
                for (int i = 0; i < LogisticChest.REQUESTS; i++) if (c.wants(i) != 0) asks.add(new Ask(f.catalog.items.name(c.wants(i)), c.amount(i)));
                rules = (c.fromBuffers() ? 1 : 0) | (c.clears() ? 2 : 0);
            }
            boolean apart = n instanceof Big b && b.body() != null ? !b.body().joined() : n instanceof Crafter c && c.proto.isHall() && !c.joined();
            Settings s = new Settings(recipe, filter, fluid, limit, first, size, Map.copyOf(cards), List.copyOf(asks), rules, apart, f.circuits.describe(n.pos));
            return s.equals(NONE) ? NONE : s;
        }

        /** The same for another machine, which keeps its own size and is not joined by this. */
        public Settings anySize() {
            return new Settings(recipe, filter, fluid, limit, first, BlockPos.ZERO, cards, asks, rules, true, circuit);
        }

        /** Sets up a machine, except for its cards. Items that have to leave it because the recipe changes go to {@code back}. */
        public void apply(Factory f, Node n, Consumer<ItemStack> back) {
            if (n != null && !circuit.isEmpty()) f.circuits.apply(n.pos, circuit);
            if (n instanceof Big b && b.body() != null && !size.equals(BlockPos.ZERO)) {
                if (b.body().shape == Shape.JOINED) b.body().setReach(f, size.getX(), size.getY(), size.getZ());
                else b.body().resize(f, new Shape.Size(size.getX(), size.getY(), size.getZ()));
            }
            // A copy of a machine that was joined works as soon as all of its blocks are there.
            if (!apart && n != null && n.proto.isControl()) f.expect(n);
            if (n instanceof Port p) p.setFluid(f, fluid.isEmpty() ? 0 : f.catalog.fluids.id(fluid));
            switch (n) {
                case Crafter c when !c.isFurnace() -> {
                    Recipe r = f.catalog.recipes.get(recipe);
                    if (r != null && f.unlocked(r) && r.category().equals(c.proto.category())) {
                        c.setRecipe(r, (item, count) -> Content.stacks(f.catalog, item, count, back));
                    }
                }
                case LogisticChest c -> {
                    limit(c);
                    c.setFilter(filter.isEmpty() ? 0 : item(f, filter));
                    for (int i = 0; i < LogisticChest.REQUESTS; i++) c.request(i, i < asks.size() ? item(f, asks.get(i).item) : 0, i < asks.size() ? asks.get(i).count : 0);
                    c.setFromBuffers((rules & 1) != 0);
                    c.setClears((rules & 2) != 0);
                }
                case Filtered i -> {
                    i.setFilter(filter.isEmpty() ? 0 : item(f, filter));
                    if (n instanceof BeltNode b) b.belt.setFirst(first);
                }
                case Chest c -> limit(c);
                case null, default -> {}
            }
        }

        private void limit(Chest c) {
            c.limit = limit < 0 ? c.item.length : Math.min(limit, c.item.length);
            c.changed();
        }

        private static int item(Factory f, String name) {
            ResourceLocation id = ResourceLocation.tryParse(name);
            return id == null ? 0 : Content.id(f.catalog, BuiltInRegistries.ITEM.get(id));
        }

        /** Puts in the cards that are missing. {@code take} gets a kind and a number, and returns how many there were. */
        public void applyCards(Factory f, Node n, ToIntBiFunction<Item, Integer> take) {
            if (!(n instanceof Machine m)) return;
            cards.forEach((name, wanted) -> {
                int item = item(f, name), more = wanted;
                for (int i = 0; i < m.cards.kinds(); i++) if (m.cards.item(i) == item) more -= m.cards.count(i);
                more = Math.min(more, m.cardSlots() - m.cards.total());
                if (more > 0 && f.catalog.cards.containsKey(item) && m.proto.takes(f.catalog.cards.get(item))) m.addCards(f, item, take.applyAsInt(Content.item(f.catalog, item), more));
            });
        }
    }

    public record Entry(BlockPos offset, BlockState state, Settings settings) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("offset").forGetter(Entry::offset),
                BlockState.CODEC.fieldOf("state").forGetter(Entry::state),
                Settings.CODEC.optionalFieldOf("settings", Settings.NONE).forGetter(Entry::settings)).apply(i, Entry::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Entry::offset, ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), Entry::state,
                Settings.STREAM, Entry::settings, Entry::new);
    }

    public static final Codec<Blueprint> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.optionalFieldOf("corner").forGetter(Blueprint::corner),
            BlockPos.CODEC.optionalFieldOf("size", BlockPos.ZERO).forGetter(Blueprint::size),
            Entry.CODEC.sizeLimitedListOf(MAX_BLOCKS).optionalFieldOf("blocks", List.of()).forGetter(Blueprint::blocks),
            Codec.intRange(0, 3).optionalFieldOf("turns", 0).forGetter(Blueprint::turns),
            Wire.CODEC.sizeLimitedListOf(MAX_BLOCKS * 4).optionalFieldOf("wires", List.of()).forGetter(Blueprint::wires)).apply(i, Blueprint::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, Blueprint> STREAM = StreamCodec.composite(
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Blueprint::corner, BlockPos.STREAM_CODEC, Blueprint::size,
            Entry.STREAM.apply(ByteBufCodecs.list(MAX_BLOCKS)), Blueprint::blocks, ByteBufCodecs.VAR_INT, Blueprint::turns,
            Wire.STREAM.apply(ByteBufCodecs.list(MAX_BLOCKS * 4)), Blueprint::wires, Blueprint::new);

    public Blueprint turned() {
        return new Blueprint(corner, size, blocks, (turns + 1) & 3, wires);
    }

    // ---- Copying ----

    /** Which way a block is built. Everything else, such as crops that have grown, starts afresh in a copy. */
    private static final Set<Property<?>> KEPT = Set.of(BlockStateProperties.FACING, BlockStateProperties.HORIZONTAL_FACING,
            BlockStateProperties.FACING_HOPPER, BlockStateProperties.AXIS, BlockStateProperties.HORIZONTAL_AXIS, BlockStateProperties.HALF,
            BlockStateProperties.SLAB_TYPE, BlockStateProperties.STAIRS_SHAPE, BlockStateProperties.ATTACH_FACE,
            BlockStateProperties.ROTATION_16, BlockStateProperties.MODE_COMPARATOR, BlockStateProperties.DELAY,
            BlockStateProperties.INVERTED, MachineBlock.EXIT);

    /** The state to build in a copy, or null for what cannot be copied, such as air, fluids, doors and beds. */
    public static BlockState asBuilt(BlockState s) {
        if (s.isAir() || s.getBlock().asItem() == Items.AIR || s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || s.hasProperty(BlockStateProperties.BED_PART)) return null;
        BlockState r = s.getBlock().defaultBlockState();
        for (Property<?> p : s.getProperties()) if (KEPT.contains(p)) r = with(r, s, p);
        return r;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState to, BlockState from, Property<T> p) {
        return to.setValue(p, from.getValue(p));
    }

    public static boolean fits(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) < MAX_SIDE && Math.abs(a.getY() - b.getY()) < MAX_SIDE && Math.abs(a.getZ() - b.getZ()) < MAX_SIDE;
    }

    /** Copies everything between two corners. Returns null when there are too many blocks. */
    public static Blueprint copy(Level level, Factory f, BlockPos a, BlockPos b) {
        BlockPos min = BlockPos.min(a, b), max = BlockPos.max(a, b);
        List<Entry> blocks = new ArrayList<>();
        // From the bottom up, so that a paste has something to stand on.
        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                for (int x = min.getX(); x <= max.getX(); x++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.isLoaded(pos)) continue;
                    BlockState s = asBuilt(level.getBlockState(pos));
                    if (s == null) continue;
                    if (blocks.size() == MAX_BLOCKS) return null;
                    blocks.add(new Entry(pos.subtract(min), s, Settings.of(f, f.at(pos.asLong()))));
                }
            }
        }
        List<Wire> wires = new ArrayList<>();
        for (ferroworks.core.circuit.Circuits.Wire w : f.circuits.wires()) {
            BlockPos from = BlockPos.of(w.a()), to = BlockPos.of(w.b());
            if (!inside(from, min, max) || !inside(to, min, max)) continue;
            wires.add(new Wire(from.subtract(min), to.subtract(min), w.sideA() | w.sideB() << 1 | w.color() << 2));
        }
        return new Blueprint(Optional.empty(), max.subtract(min).offset(1, 1, 1), List.copyOf(blocks), 0, List.copyOf(wires));
    }

    private static boolean inside(BlockPos p, BlockPos min, BlockPos max) {
        return p.getX() >= min.getX() && p.getX() <= max.getX() && p.getY() >= min.getY() && p.getY() <= max.getY() && p.getZ() >= min.getZ() && p.getZ() <= max.getZ();
    }

    // ---- Larger machines ----

    /**
     * The blocks around a control block, as something to paste at {@link #planTarget}. Corners that are already there
     * stay as they are. Where they are missing, one becomes an input block, one an output block and the others frames.
     */
    public static Blueprint plan(BlockGetter level, BlockPos control) {
        Body body = Bodies.at(level, control);
        if (body != null) return plan(level, body);
        BlockState front = level.getBlockState(control);
        Direction ahead = front.getValue(MachineBlock.FACING);
        BlockPos centre = control.relative(ahead.getOpposite());
        Map<BlockPos, BlockState> corners = corners(level, centre, ahead);
        List<Entry> blocks = new ArrayList<>(27);
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    BlockState s = switch (Halls.part(x, y, z, MachineBlock.dir(front))) {
                        case CONTROL -> front.getBlock().defaultBlockState();
                        case FRAME -> corners.get(centre.offset(x, y, z));
                        case MACHINE -> machine("assembler");
                    };
                    blocks.add(new Entry(new BlockPos(x + 1, y + 1, z + 1), s.setValue(MachineBlock.FACING, ahead), s.is(front.getBlock()) ? Settings.APART : Settings.NONE));
                }
            }
        }
        return new Blueprint(Optional.empty(), new BlockPos(3, 3, 3), blocks, 0, List.of());
    }

    /** What belongs in the eight corners. The bottom ones at the front come first, because inserters reach them best. */
    private static Map<BlockPos, BlockState> corners(BlockGetter level, BlockPos centre, Direction front) {
        Map<BlockPos, BlockState> corners = new LinkedHashMap<>();
        for (int y = -1; y <= 1; y += 2) {
            for (Direction d : List.of(front, front.getOpposite())) {
                for (Direction side : List.of(front.getClockWise(), front.getCounterClockWise())) {
                    BlockPos pos = centre.relative(d).relative(side).above(y);
                    BlockState s = level.getBlockState(pos);
                    boolean fits = s.getBlock() instanceof MachineBlock m && (m.proto.kind() == Proto.Kind.FRAME || m.proto.kind() == Proto.Kind.PORT);
                    corners.put(pos, fits ? s : null);
                }
            }
        }
        for (String port : List.of("input_block", "output_block")) {
            if (corners.values().stream().anyMatch(s -> s != null && s.is(Content.MACHINES.get(port)))) continue;
            corners.entrySet().stream().filter(e -> e.getValue() == null).findFirst().ifPresent(e -> e.setValue(machine(port)));
        }
        corners.replaceAll((pos, s) -> s == null ? machine("alloy_frame") : s);
        return corners;
    }

    private static BlockState machine(String name) {
        return Content.MACHINES.get(name).get().defaultBlockState();
    }

    /** The same for a big machine of the size that the player has chosen. */
    private static Blueprint plan(BlockGetter level, Body body) {
        Shape.Size size = body.size();
        AABB box = Bodies.box(body);
        BlockPos min = BlockPos.containing(box.getMinPosition());
        // Reactors need two of each, for the fluids and for the cells.
        int in = switch (body.shape) {
            case REACTOR, VESSEL -> 2;
            // One for items or heat, and one for a fluid.
            case MIXER, BOILER, EXCHANGER -> 2;
            case BANK, MINE, WELL, GIANT -> 0;
            default -> 1;
        };
        int out = switch (body.shape) {
            case REACTOR -> 2;
            case TURBINE, BANK, STUDY, ENGINE -> 0;
            default -> 1;
        };
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    if (body.shape.cell(size, x, y, z) != Cell.WALL || !(level.getBlockState(BlockPos.of(body.at(x, y, z))).getBlock() instanceof MachineBlock m)) continue;
                    if (m.proto.kind() != Proto.Kind.PORT) continue;
                    if (m == Content.MACHINES.get("input_block").get()) in--;
                    else out--;
                }
            }
        }
        List<Entry> blocks = new ArrayList<>();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    Cell cell = body.shape.cell(size, x, y, z);
                    if (cell == Cell.OPEN || cell == Cell.OUTSIDE) continue;
                    BlockPos pos = BlockPos.of(body.at(x, y, z));
                    BlockState there = level.getBlockState(pos), wanted = there;
                    if (!fits(body, there, cell)) {
                        String port = cell == Cell.WALL ? port(body.shape, size, x, y, z) : "";
                        boolean needed = port.equals("input_block") && in > 0 || port.equals("output_block") && out > 0;
                        wanted = machine(needed ? port : part(body.shape, size, cell, x, y, z));
                    }
                    blocks.add(new Entry(pos.subtract(min), cell == Cell.CONTROL ? asBuilt(there) : wanted, cell == Cell.CONTROL ? Settings.APART : Settings.NONE));
                }
            }
        }
        // From the bottom up on every side, whichever way the machine looks.
        blocks.sort(Comparator.comparingInt(e -> e.offset.getY()));
        return new Blueprint(Optional.empty(), new BlockPos((int) box.getXsize(), (int) box.getYsize(), (int) box.getZsize()), blocks, 0, List.of());
    }

    /** Whether this block can be one of five that this control block joins. */
    private static boolean joins(BlockState s, Proto control) {
        return s.getBlock() instanceof MachineBlock m && !m.proto.isControl() && m.proto.kind() == control.kind() && m.proto.burner() == control.burner()
                && m.proto.category().equals(control.category());
    }

    /**
     * The same for five machines that are joined. New ones are like those that are there already. The input block goes
     * beside the control block and the output block behind it.
     */
    private static Blueprint bank(BlockGetter level, Body body) {
        BlockPos min = BlockPos.of(body.at(0, 0, 0)), control = BlockPos.of(body.control.pos);
        Proto own = body.control.proto;
        Direction ahead = level.getBlockState(control).getValue(MachineBlock.FACING);
        Map<Block, Integer> kinds = new LinkedHashMap<>();
        Map<BlockPos, BlockState> places = new LinkedHashMap<>();
        for (int i = 0; i < 8; i++) {
            BlockPos pos = min.offset(i & 1, i >> 2, i >> 1 & 1);
            BlockState there = level.getBlockState(pos);
            boolean machine = joins(there, own);
            if (machine) kinds.merge(there.getBlock(), 1, Integer::sum);
            boolean stays = machine || pos.equals(control) || there.getBlock() instanceof MachineBlock m && m.proto.kind() == Proto.Kind.PORT;
            places.put(pos, stays ? there : null);
        }
        // The other place on the same axis.
        BlockPos behind = other(min, control, ahead.getAxis()), beside = other(min, control, ahead.getClockWise().getAxis());
        for (String port : List.of("input_block", "output_block")) {
            if (places.values().stream().anyMatch(s -> s != null && s.is(Content.MACHINES.get(port)))) continue;
            BlockPos best = port.equals("input_block") ? beside : behind;
            if (places.get(best) != null) best = places.entrySet().stream().filter(e -> e.getValue() == null).map(Map.Entry::getKey).findFirst().orElse(null);
            if (best != null) places.put(best, machine(port));
        }
        BlockState more = kinds.entrySet().stream().max(Map.Entry.comparingByValue()).map(e -> e.getKey().defaultBlockState())
                .orElseGet(() -> machine(own.kind() == Proto.Kind.FURNACE ? "stone_furnace" : "alloy_kiln"));
        List<Entry> blocks = new ArrayList<>(8);
        places.forEach((pos, s) -> {
            boolean front = pos.get(ahead.getAxis()) == control.get(ahead.getAxis());
            BlockState wanted = pos.equals(control) ? asBuilt(s) : s != null ? s : more.setValue(MachineBlock.FACING, front ? ahead : ahead.getOpposite());
            blocks.add(new Entry(pos.subtract(min), wanted, pos.equals(control) ? Settings.APART : Settings.NONE));
        });
        return new Blueprint(Optional.empty(), new BlockPos(2, 2, 2), blocks, 0, List.of());
    }

    private static BlockPos other(BlockPos min, BlockPos control, Direction.Axis axis) {
        return control.relative(axis, control.get(axis) == min.get(axis) ? 1 : -1);
    }

    /** True when this block may stay in the cell. */
    private static boolean fits(Body body, BlockState s, Cell cell) {
        if (cell == Cell.CONTROL) return true;
        if (!(s.getBlock() instanceof MachineBlock m)) return false;
        return switch (m.proto.kind()) {
            case CASING, GLASS, FRAME -> (cell == Cell.EDGE || cell == Cell.WALL) && body.isWall(m.proto, cell);
            case PORT -> cell == Cell.WALL || cell == Cell.EDGE;
            case INNER -> m.proto.category().equals(cell.name());
            default -> false;
        };
    }

    /** Where input and output blocks go in a machine that has none yet. */
    private static String port(Shape shape, Shape.Size s, int x, int y, int z) {
        int middle = s.width() / 2;
        boolean front = z == 0 && y == 1, back = z == s.depth() - 1 && x == middle;
        // Items pass through a cube from the left to the right, seen from the front, and fluids come from behind.
        if (shape.core != null || shape == Shape.ENGINE) {
            boolean piped = switch (shape) {
                case MIXER, BOILER, EXCHANGER, ENGINE -> true;
                default -> false;
            };
            if (y != 1 || front) return "";
            if (back) return piped ? "input_block" : "";
            return shape == Shape.ENGINE ? "" : x == 0 ? "output_block" : "input_block";
        }
        if (shape == Shape.JOINED || shape == Shape.HALL || shape == Shape.SILO) {
            if (shape == Shape.JOINED) return x == 0 && y == 0 && z == 0 ? "input_block" : x == 0 && y == 1 && z == 1 ? "output_block" : "";
            if (shape == Shape.SILO) return y == 1 && z == 0 && x == 1 ? "input_block" : y == 1 && z == s.depth() - 1 && x == s.width() - 2 ? "output_block" : "";
            return y == 1 && z == 0 && x == 0 ? "input_block" : y == 1 && z == 0 && x == s.width() - 1 ? "output_block" : "";
        }
        boolean in = switch (shape) {
            case FURNACE -> front && x == middle - 1;
            case TOWER, VESSEL -> front && Math.abs(x - middle) == 1;
            case TURBINE, TANK -> front && x == middle;
            case REACTOR -> front && (x == middle - 1 || x == middle - 2);
            case COOLER, LINE -> front && x == middle - 1;
            default -> false;
        };
        boolean out = switch (shape) {
            case FURNACE -> front && x == middle + 1;
            // One for each of the fluids, which leave at different heights.
            case TOWER -> back && (y == 1 || y == s.height() / 2 || y == s.height() - 2);
            case TANK, VESSEL, LINE -> back && y == 1;
            // Steam at the top of the back, and used cells beside the new ones.
            case REACTOR -> back && y == s.height() - 2 || front && x == middle + 1;
            case COOLER -> front && x == middle + 1;
            default -> false;
        };
        return in ? "input_block" : out ? "output_block" : "";
    }

    /** A wall has windows in the middle, so that one can see what goes on inside. */
    private static String part(Shape shape, Shape.Size s, Cell cell, int x, int y, int z) {
        return switch (cell) {
            case COIL -> "heating_coil";
            case TRAY -> "distillation_tray";
            case SHAFT -> "turbine_shaft";
            case BLADE -> "turbine_blade";
            case FUEL -> "fuel_channel";
            case ROD -> "control_rod";
            case FIN -> "cooling_fins";
            case STIRRER -> "stirrer";
            case TRACK -> "line_track";
            case ARM -> "robot_arm";
            case CELL -> "battery_cell";
            case ROTOR -> "centrifuge_rotor";
            case HEATER -> "heating_core";
            case LENS -> "research_lens";
            case BIT -> "drill_head";
            case PLUNGER -> "pump_plunger";
            case FIREBOX -> "firebox";
            case TUBES -> "tube_bundle";
            case CRANK -> "crankshaft";
            default -> {
                // Across the front and back, or along the sides.
                boolean front = z == 0 || z == s.depth() - 1;
                int at = front ? x : z, length = front ? s.width() : s.depth(), margin = length < 7 ? 1 : 2;
                boolean middle = 2 * at == length - 1 || 2 * at == length || 2 * at == length - 2;
                boolean window = y > 0 && y < s.height() - 1 && switch (shape) {
                    case FURNACE -> middle;
                    // Bands of casing hold the tower together.
                    case TOWER -> y % 4 != 0 && at >= margin && at < length - margin;
                    case TURBINE -> !front && Math.abs(y - s.height() / 2) <= s.height() / 2 - 2;
                    case TANK, VESSEL, BANK -> at >= margin && at < length - margin;
                    case LINE, ENGINE -> !front;
                    case REACTOR -> y > 1 && y < s.height() - 2;
                    case COOLER -> false;
                    default -> z < s.depth() - 1;
                };
                // One can look into assembly lines and small machines from above.
                window |= (shape == Shape.LINE || shape == Shape.ENGINE || shape.core != null) && y == s.height() - 1 && x == s.width() / 2;
                yield cell == Cell.WALL && window ? "machine_glass" : switch (shape) {
                    case FURNACE, OVEN, BOILER, JOINED -> "firebrick_casing";
                    case REACTOR -> "reactor_casing";
                    case COOLER -> "concrete_casing";
                    default -> "steel_casing";
                };
            }
        };
    }

    /** Where something stands in a machine that has to stay empty. */
    public static List<BlockPos> obstacles(BlockGetter level, BlockPos control) {
        Body body = Bodies.at(level, control);
        List<BlockPos> found = new ArrayList<>();
        if (body == null) return found;
        Shape.Size size = body.size();
        for (int y = 1; y < size.height(); y++) {
            for (int z = 1; z < size.depth() - 1; z++) {
                for (int x = 1; x < size.width() - 1; x++) {
                    BlockPos pos = BlockPos.of(body.at(x, y, z));
                    if (body.shape.cell(size, x, y, z) == Cell.OPEN && !level.getBlockState(pos).canBeReplaced()) found.add(pos);
                }
            }
        }
        return found;
    }

    /** The items that the plan for this control block still needs. */
    public static Map<Item, Integer> needed(BlockGetter level, BlockPos control) {
        Map<Item, Integer> items = new LinkedHashMap<>();
        Blueprint b = plan(level, control);
        BlockPos origin = b.origin(planTarget(level, control));
        for (Entry e : b.blocks) if (!built(level.getBlockState(origin.offset(e.offset)), e.state)) items.merge(e.state.getBlock().asItem(), 1, Integer::sum);
        return items;
    }

    public static BlockPos planTarget(BlockGetter level, BlockPos control) {
        Body body = Bodies.at(level, control);
        if (body != null) {
            AABB box = Bodies.box(body);
            return BlockPos.containing(box.minX, box.minY, box.minZ).offset(((int) box.getXsize() - 1) / 2, 0, ((int) box.getZsize() - 1) / 2);
        }
        BlockState s = level.getBlockState(control);
        return control.relative(s.getValue(MachineBlock.FACING).getOpposite()).below();
    }

    /** True when a click with an empty blueprint should add the missing blocks around this control block. */
    public static boolean needsPlan(BlockGetter level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!(s.getBlock() instanceof MachineBlock m) || !m.proto.isControl() || Giants.is(m.proto)) return false;
        Blueprint b = plan(level, pos);
        BlockPos origin = b.origin(planTarget(level, pos));
        for (Entry e : b.blocks) if (!built(level.getBlockState(origin.offset(e.offset)), e.state)) return true;
        return false;
    }

    // ---- Pasting ----

    public Rotation rotation() {
        return Rotation.values()[turns];
    }

    /** Lowest corner of a paste whose bottom middle is at {@code at}. */
    public BlockPos origin(BlockPos at) {
        Vec3i s = turnedSize();
        return at.offset(-(s.getX() - 1) / 2, 0, -(s.getZ() - 1) / 2);
    }

    public Vec3i turnedSize() {
        return turns % 2 == 0 ? size : new Vec3i(size.getZ(), size.getY(), size.getX());
    }

    /** Where a block of the copy goes, relative to {@link #origin}. */
    public BlockPos turnedOffset(BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ(), right = size.getX() - 1, back = size.getZ() - 1;
        return switch (turns) {
            case 1 -> new BlockPos(back - z, y, x);
            case 2 -> new BlockPos(right - x, y, back - z);
            case 3 -> new BlockPos(z, y, right - x);
            default -> o;
        };
    }

    /** What one block costs. */
    public static ItemStack cost(BlockState s) {
        Item item = s.getBlock().asItem();
        boolean two = s.hasProperty(BlockStateProperties.SLAB_TYPE) && s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE;
        return new ItemStack(item, two ? 2 : 1);
    }

    /** True when this block is already there, so that a second click only adds what was missing. */
    public static boolean built(BlockState there, BlockState wanted) {
        BlockState s = asBuilt(there);
        // Which way a machine without a direction of work looks makes no difference.
        if (s != null && s.is(wanted.getBlock()) && s.getBlock() instanceof MachineBlock m && m.looksAnyWay()) return true;
        if (s != null && s.getBlock() instanceof MachineBlock is && wanted.getBlock() instanceof MachineBlock want && is.replaces(want)) return true;
        return wanted.equals(s);
    }
}
