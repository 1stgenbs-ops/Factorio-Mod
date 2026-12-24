package ferroworks.mod.blueprint;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.core.Factory;
import ferroworks.core.Recipe;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * What a blueprint item remembers: first one corner, then the blocks between two corners.
 *
 * @param corner set between the first and the second click
 * @param turns  quarter turns clockwise for the next paste
 */
public record Blueprint(Optional<BlockPos> corner, BlockPos size, List<Entry> blocks, int turns) {
    public static final Blueprint EMPTY = new Blueprint(Optional.empty(), BlockPos.ZERO, List.of(), 0);
    /** Longest side of the copied area, and most blocks in it. */
    public static final int MAX_SIDE = 32, MAX_BLOCKS = 4096;

    /** What the player has set on a machine. Never what is inside it. */
    public record Settings(String recipe, String filter, int limit) {
        static final Settings NONE = new Settings("", "", -1);
        static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("recipe", "").forGetter(Settings::recipe),
                Codec.STRING.optionalFieldOf("filter", "").forGetter(Settings::filter),
                Codec.INT.optionalFieldOf("limit", -1).forGetter(Settings::limit)).apply(i, Settings::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Settings> STREAM = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Settings::recipe, ByteBufCodecs.STRING_UTF8, Settings::filter,
                ByteBufCodecs.VAR_INT, Settings::limit, Settings::new);

        static Settings of(Factory f, Node n) {
            return switch (n) {
                case Crafter c when !c.isFurnace() && c.recipe() != null -> new Settings(c.recipe().name(), "", -1);
                case Inserter i when i.filter() != 0 -> new Settings("", f.catalog.items.name(i.filter()), -1);
                case Chest c when c.limit != c.item.length -> new Settings("", "", c.limit);
                case null, default -> NONE;
            };
        }

        /** Sets up a machine. Items that have to leave it because the recipe changes go to the player. */
        void apply(Factory f, Node n, Player player) {
            switch (n) {
                case Crafter c when !c.isFurnace() -> {
                    Recipe r = f.catalog.recipes.get(recipe);
                    if (r != null && r.category().equals(c.proto.category())) {
                        c.setRecipe(r, (item, count) -> Content.stacks(f.catalog, item, count, player.getInventory()::placeItemBackInInventory));
                    }
                }
                case Inserter i -> {
                    ResourceLocation id = ResourceLocation.tryParse(filter);
                    i.setFilter(filter.isEmpty() || id == null ? 0 : Content.id(f.catalog, BuiltInRegistries.ITEM.get(id)));
                }
                case Chest c -> {
                    c.limit = limit < 0 ? c.item.length : Math.min(limit, c.item.length);
                    c.changed();
                }
                case null, default -> {}
            }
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
            Codec.intRange(0, 3).optionalFieldOf("turns", 0).forGetter(Blueprint::turns)).apply(i, Blueprint::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, Blueprint> STREAM = StreamCodec.composite(
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Blueprint::corner, BlockPos.STREAM_CODEC, Blueprint::size,
            Entry.STREAM.apply(ByteBufCodecs.list(MAX_BLOCKS)), Blueprint::blocks, ByteBufCodecs.VAR_INT, Blueprint::turns, Blueprint::new);

    public Blueprint turned() {
        return new Blueprint(corner, size, blocks, (turns + 1) & 3);
    }

    // ---- Copying ----

    /** Which way a block is built. Everything else, such as crops that have grown, starts afresh in a copy. */
    private static final Set<Property<?>> KEPT = Set.of(BlockStateProperties.FACING, BlockStateProperties.HORIZONTAL_FACING,
            BlockStateProperties.FACING_HOPPER, BlockStateProperties.AXIS, BlockStateProperties.HORIZONTAL_AXIS, BlockStateProperties.HALF,
            BlockStateProperties.SLAB_TYPE, BlockStateProperties.STAIRS_SHAPE, BlockStateProperties.ATTACH_FACE,
            BlockStateProperties.ROTATION_16, BlockStateProperties.MODE_COMPARATOR, BlockStateProperties.DELAY,
            BlockStateProperties.INVERTED, MachineBlock.EXIT);

    /** The state to build in a copy, or null for what cannot be copied, such as air, fluids, doors and beds. */
    private static BlockState plan(BlockState s) {
        if (s.isAir() || s.getBlock().asItem() == Items.AIR || s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || s.hasProperty(BlockStateProperties.BED_PART)) return null;
        BlockState r = s.getBlock().defaultBlockState();
        for (Property<?> p : s.getProperties()) if (KEPT.contains(p)) r = with(r, s, p);
        return r;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState to, BlockState from, Property<T> p) {
        return to.setValue(p, from.getValue(p));
    }

    static boolean fits(BlockPos a, BlockPos b) {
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
                    BlockState s = plan(level.getBlockState(pos));
                    if (s == null) continue;
                    if (blocks.size() == MAX_BLOCKS) return null;
                    blocks.add(new Entry(pos.subtract(min), s, Settings.of(f, f.at(pos.asLong()))));
                }
            }
        }
        return new Blueprint(Optional.empty(), max.subtract(min).offset(1, 1, 1), List.copyOf(blocks), 0);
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
    static ItemStack cost(BlockState s) {
        Item item = s.getBlock().asItem();
        boolean two = s.hasProperty(BlockStateProperties.SLAB_TYPE) && s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE;
        return new ItemStack(item, two ? 2 : 1);
    }

    /** True when this block is already there, so that a second click only adds what was missing. */
    public static boolean built(BlockState there, BlockState wanted) {
        return wanted.equals(plan(there));
    }
}
