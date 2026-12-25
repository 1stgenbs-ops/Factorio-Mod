package ferroworks.mod.worldgen;

import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.List;

/**
 * One abandoned factory ruin, built by code so that it weathers differently every time. Local coordinates run from
 * {@code x = 0} and {@code z = 0}, with {@code y = 0} the floor the ruin stands on; the orientation turns them.
 * <p>
 * Ferroworks machine blocks (casings, pipes, belts, poles) are safe here: during world generation the level is a
 * {@code WorldGenRegion}, not a {@code ServerLevel}, so their placement hooks do nothing, and when the chunk is loaded
 * the factory finds the blocks and takes them over like machines that were put down by a player.
 */
public class RuinPiece extends StructurePiece {
    /** How far below the floor a foundation may reach. */
    private static final int FOUNDATION = 12;
    /** Nether floors are looked for between the lava sea and well below the bedrock roof. */
    public static final int NETHER_MIN_Y = 32, NETHER_MAX_Y = 100, NETHER_ROOF = 120;

    private final RuinKind kind;
    private final long seed;
    /** The y of the floor, or {@link Integer#MIN_VALUE} while it is not known, or {@link #NOWHERE} when there is none. */
    private int floorY = Integer.MIN_VALUE;
    private static final int NOWHERE = Integer.MIN_VALUE + 1;

    public RuinPiece(RuinKind kind, int x, int y, int z, Direction facing, long seed) {
        super(Content.RUIN_PIECE.get(), 0, makeBoundingBox(x, y, z, facing, kind.width, kind.height, kind.depth));
        this.kind = kind;
        this.seed = seed;
        setOrientation(facing);
    }

    public RuinPiece(CompoundTag tag) {
        super(Content.RUIN_PIECE.get(), tag);
        this.kind = RuinKind.byId(tag.getString("Ruin"));
        this.seed = tag.getLong("Seed");
        this.floorY = tag.contains("Floor") ? tag.getInt("Floor") : Integer.MIN_VALUE;
    }

    public RuinKind kind() {
        return kind;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Ruin", kind.id);
        tag.putLong("Seed", seed);
        if (floorY != Integer.MIN_VALUE) tag.putInt("Floor", floorY);
    }

    // ---- Blocks ----

    private static BlockState own(String name) {
        Block b = BuiltInRegistries.BLOCK.get(Ferroworks.id(name));
        return b == Blocks.AIR ? Blocks.IRON_BLOCK.defaultBlockState() : b.defaultBlockState();
    }

    private static BlockState facing(BlockState s, Direction d) {
        if (s.hasProperty(HorizontalDirectionalBlock.FACING)) return s.setValue(HorizontalDirectionalBlock.FACING, d);
        return s;
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }

    /** A number from 0 to 1 that depends only on the seed and the local position, so pieces look the same from every chunk. */
    private double noise(int x, int y, int z, int salt) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L) ^ (salt * 0x27D4EB2F165667C5L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    private BlockState weatheredStone(int x, int y, int z) {
        double n = noise(x, y, z, 1);
        if (n < 0.3) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        if (n < 0.55) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        if (n < 0.62) return Blocks.COBBLESTONE.defaultBlockState();
        return Blocks.STONE_BRICKS.defaultBlockState();
    }

    private BlockState weatheredBlackstone(int x, int y, int z) {
        double n = noise(x, y, z, 2);
        if (n < 0.3) return Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        if (n < 0.5) return Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        if (n < 0.7) return Blocks.BLACKSTONE.defaultBlockState();
        if (n < 0.85) return Blocks.NETHER_BRICKS.defaultBlockState();
        return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
    }

    private BlockState weatheredNetherBricks(int x, int y, int z) {
        double n = noise(x, y, z, 3);
        if (n < 0.35) return Blocks.CRACKED_NETHER_BRICKS.defaultBlockState();
        if (n < 0.5) return Blocks.RED_NETHER_BRICKS.defaultBlockState();
        return Blocks.NETHER_BRICKS.defaultBlockState();
    }

    // ---- Placement ----

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox clip, ChunkPos chunkPos, BlockPos pivot) {
        if (floorY == NOWHERE) return;
        if (floorY == Integer.MIN_VALUE) {
            floorY = kind.nether ? netherFloorFor(level) : overworldFloorFor(level);
            if (floorY == Integer.MIN_VALUE) floorY = NOWHERE;
            if (floorY == NOWHERE) return;
            boundingBox.move(0, floorY - boundingBox.minY(), 0);
        }
        // Only build when this chunk holds the floor rows; every chunk call sees the same piece.
                switch (kind) {
            case ABANDONED_MINING_OUTPOST -> miningOutpost(level, clip);
            case RUINED_FACTORY_COMPOUND -> factoryCompound(level, clip);
            case RUINED_INDUSTRIAL_PORTAL -> industrialPortal(level, clip);
            case NETHER_EXTRACTION_BUNKER -> netherBunker(level, clip);
            case NETHER_RELAY_PORTAL -> netherRelay(level, clip);
        }
    }

    /** The highest solid ground under the footprint, so the ruin stands on the high side and fills down on the low side. */
    private int overworldFloorFor(WorldGenLevel level) {
        int best = Integer.MIN_VALUE, water = 0, total = 0;
        for (int x = 0; x < kind.width; x++) {
            for (int z = 0; z < kind.depth; z++) {
                BlockPos p = getWorldPos(x, 0, z);
                if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
                int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR, p.getX(), p.getZ());
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ());
                total++;
                if (top - y > 1) water++;
                best = Math.max(best, y);
            }
        }
        if (total == 0 || water * 3 > total) return Integer.MIN_VALUE;
        return best;
    }

    /**
     * A cavern floor in the Nether: the median of the lowest floors of the footprint columns that have one, if most of
     * them do and they are close in height. Never on the bedrock roof, never in lava.
     */
    private int netherFloorFor(WorldGenLevel level) {
        List<Integer> floors = new ArrayList<>();
        int total = 0;
        for (int x = 0; x < kind.width; x++) {
            for (int z = 0; z < kind.depth; z++) {
                BlockPos p = getWorldPos(x, 0, z);
                if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
                total++;
                int f = netherFloor(level, p.getX(), p.getZ(), kind.height);
                if (f != Integer.MIN_VALUE) floors.add(f);
            }
        }
        if (total == 0 || floors.size() * 3 < total * 2) return Integer.MIN_VALUE;
        floors.sort(null);
        int median = floors.get(floors.size() / 2);
        int low = floors.get(floors.size() / 4), high = floors.get(floors.size() * 3 / 4);
        if (high - low > 6) return Integer.MIN_VALUE;
        if (median + kind.height >= NETHER_ROOF) return Integer.MIN_VALUE;
        return median + 1;
    }

    /**
     * The lowest solid floor in a Nether column that has room for a ruin of {@code headroom} blocks above it, a ceiling
     * somewhere above (so never the top of the bedrock roof), and no lava or bedrock in that room, or
     * {@link Integer#MIN_VALUE}.
     */
    public static int netherFloor(BlockGetter level, int x, int z, int headroom) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int top = Math.min(NETHER_MAX_Y, NETHER_ROOF - headroom - 1);
        for (int y = NETHER_MIN_Y; y <= top; y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (!netherGround(s)) continue;
            // A floor has open space right above it, not more rock.
            BlockState up = level.getBlockState(p.set(x, y + 1, z));
            if (!up.isAir() && !up.canBeReplaced() || !up.getFluidState().isEmpty()) continue;
            boolean room = true;
            for (int h = 1; h <= headroom; h++) {
                BlockState a = level.getBlockState(p.set(x, y + h, z));
                if (a.is(Blocks.BEDROCK) || !a.getFluidState().isEmpty() || a.liquid()) {
                    room = false;
                    break;
                }
            }
            if (!room) continue;
            for (int yy = y + headroom + 1; yy < level.getMaxBuildHeight(); yy++) {
                BlockState a = level.getBlockState(p.set(x, yy, z));
                if (!a.isAir() && !a.canBeReplaced()) return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    private static boolean netherGround(BlockState s) {
        if (s.is(Blocks.BEDROCK) || !s.getFluidState().isEmpty()) return false;
        return s.is(BlockTags.BASE_STONE_NETHER) || s.is(BlockTags.NYLIUM) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL)
                || s.is(Blocks.BLACKSTONE) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.MAGMA_BLOCK)
                || s.is(Blocks.GRAVEL) || s.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    /** Fills from below a floor block down to solid ground, without going into bedrock or lava. */
    private void foundation(WorldGenLevel level, BoundingBox clip, int x, int z, BlockState fill) {
        BlockPos.MutableBlockPos p = getWorldPos(x, -1, z).mutable();
        for (int d = 0; d < FOUNDATION; d++, p.move(Direction.DOWN)) {
            if (!clip.isInside(p) && !sameColumnInClip(clip, p)) break;
            if (p.getY() <= level.getMinBuildHeight()) break;
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.BEDROCK)) break;
            boolean open = s.isAir() || !s.getFluidState().isEmpty() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)
                    || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS);
            if (!open) break;
            if (s.getFluidState().is(FluidTags.LAVA)) break;
            if (clip.isInside(p)) level.setBlock(p, fill, 2);
        }
    }

    private static boolean sameColumnInClip(BoundingBox clip, BlockPos p) {
        return p.getX() >= clip.minX() && p.getX() <= clip.maxX() && p.getZ() >= clip.minZ() && p.getZ() <= clip.maxZ();
    }

    /** Places a block unless it would replace bedrock. */
    private void put(WorldGenLevel level, BoundingBox clip, BlockState s, int x, int y, int z) {
        BlockPos p = getWorldPos(x, y, z);
        if (!clip.isInside(p)) return;
        if (level.getBlockState(p).is(Blocks.BEDROCK)) return;
        placeBlock(level, s, x, y, z, clip);
    }

    private void clear(WorldGenLevel level, BoundingBox clip, int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++)
            put(level, clip, Blocks.AIR.defaultBlockState(), x, y, z);
    }

    private void chest(WorldGenLevel level, BoundingBox clip, RandomSource random, int x, int y, int z, Direction facing) {
        BlockPos p = getWorldPos(x, y, z);
        if (!clip.isInside(p)) return;
        BlockState s = Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, facing);
        // Turn the facing with the orientation of the piece.
        if (getRotation() != null) s = s.rotate(getRotation());
        if (getMirror() != null) s = s.mirror(getMirror());
        level.setBlock(p, s, 2);
        ResourceKey<LootTable> loot = ResourceKey.create(Registries.LOOT_TABLE, Ferroworks.id("chests/" + kind.loot));
        if (level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity c) c.setLootTable(loot, random.nextLong());
    }

    /** Walls around a rectangle, with some blocks missing or weathered, and a doorway. */
    private void walls(WorldGenLevel level, BoundingBox clip, int x0, int z0, int x1, int z1, int y0, int y1,
                       java.util.function.BiFunction<int[], Void, BlockState> palette, double missing, int doorX, int doorZ) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (x != x0 && x != x1 && z != z0 && z != z1) continue;
                for (int y = y0; y <= y1; y++) {
                    if (x == doorX && z == doorZ && y <= y0 + 1) {
                        put(level, clip, Blocks.AIR.defaultBlockState(), x, y, z);
                        continue;
                    }
                    double n = noise(x, y, z, 7);
                    if (n < missing * (y == y1 ? 2.2 : 1)) {
                        put(level, clip, Blocks.AIR.defaultBlockState(), x, y, z);
                        continue;
                    }
                    put(level, clip, palette.apply(new int[]{x, y, z}, null), x, y, z);
                }
            }
        }
    }

    private void floorPad(WorldGenLevel level, BoundingBox clip, int x0, int z0, int x1, int z1, BlockState fill,
                          java.util.function.BiFunction<int[], Void, BlockState> palette) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                put(level, clip, palette.apply(new int[]{x, 0, z}, null), x, 0, z);
                foundation(level, clip, x, z, fill);
            }
        }
    }

    // ---- Overworld: abandoned mining outpost ----

    private void miningOutpost(WorldGenLevel level, BoundingBox clip) {
        BlockState concrete = own("concrete"), casing = own("steel_casing"), belt = own("transport_belt"), pipe = own("pipe");
        // Shack from (1,1) to (7,7).
        clear(level, clip, 0, 1, 0, 8, 6, 8);
        floorPad(level, clip, 1, 1, 7, 7, Blocks.COBBLESTONE.defaultBlockState(), (p, v) -> {
            double n = noise(p[0], 0, p[2], 4);
            return n < 0.45 ? concrete : n < 0.7 ? Blocks.STONE_BRICKS.defaultBlockState() : n < 0.85 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
        });
        walls(level, clip, 1, 1, 7, 7, 1, 3, (p, v) -> noise(p[0], p[1], p[2], 5) < 0.18 ? casing : weatheredStone(p[0], p[1], p[2]), 0.08, 4, 1);
        // Corner posts of steel casing.
        for (int[] c : new int[][]{{1, 1}, {7, 1}, {1, 7}, {7, 7}})
            for (int y = 1; y <= 3; y++) if (noise(c[0], y, c[1], 6) > 0.15) put(level, clip, casing, c[0], y, c[1]);
        // Barred windows.
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 1, 2, 4);
        if (noise(7, 2, 4, 8) > 0.3) put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 7, 2, 4);
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 3, 2, 7);
        // Roof of slabs with holes.
        for (int x = 1; x <= 7; x++) for (int z = 1; z <= 7; z++) {
            double n = noise(x, 4, z, 9);
            if (n < 0.3) continue;
            BlockState slab = (n < 0.6 ? Blocks.STONE_BRICK_SLAB : Blocks.COBBLESTONE_SLAB).defaultBlockState();
            put(level, clip, slab, x, 4, z);
        }
        // Inside: chest, a broken furnace, cobwebs and a lantern.
        chest(level, clip, RandomSource.create(seed ^ 11), 6, 1, 6, Direction.NORTH);
        put(level, clip, Blocks.FURNACE.defaultBlockState(), 2, 1, 6);
        put(level, clip, Blocks.COBWEB.defaultBlockState(), 1, 3, 6);
        if (noise(6, 3, 1, 10) > 0.4) put(level, clip, Blocks.COBWEB.defaultBlockState(), 6, 3, 2);
        put(level, clip, Blocks.CRAFTING_TABLE.defaultBlockState(), 2, 1, 2);
        put(level, clip, axis(Blocks.CHAIN.defaultBlockState(), Direction.Axis.Y), 4, 3, 4);
        // Outside: a rusted power pole, broken belt and pipe stubs, debris.
        for (int y = 1; y <= 4; y++) put(level, clip, own("small_pole"), 0, y, 3);
        put(level, clip, Blocks.COBBLESTONE.defaultBlockState(), 0, 0, 3);
        foundation(level, clip, 0, 3, Blocks.COBBLESTONE.defaultBlockState());
        put(level, clip, facing(belt, Direction.SOUTH), 4, 1, 0);
        if (noise(3, 1, 0, 12) > 0.5) put(level, clip, facing(belt, Direction.SOUTH), 3, 1, 0);
        put(level, clip, pipe, 8, 1, 5);
        put(level, clip, pipe, 8, 1, 6);
        put(level, clip, Blocks.GRAVEL.defaultBlockState(), 8, 0, 4);
        put(level, clip, Blocks.COBBLESTONE.defaultBlockState(), 2, 0, 0);
        if (noise(6, 0, 8, 13) > 0.5) put(level, clip, Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 6, 0, 8);
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 8, 1, 2);
    }

    // ---- Overworld: ruined factory compound ----

    private void building(WorldGenLevel level, BoundingBox clip, int x0, int z0, int x1, int z1, int wallTop, int doorX, int doorZ,
                          boolean roof, BlockState roofBlock) {
        BlockState casing = own("steel_casing");
        clear(level, clip, x0, 1, z0, x1, wallTop + 2, z1);
        walls(level, clip, x0, z0, x1, z1, 1, wallTop, (p, v) -> noise(p[0], p[1], p[2], 5) < 0.22 ? casing : weatheredStone(p[0], p[1], p[2]), 0.1, doorX, doorZ);
        for (int[] c : new int[][]{{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}})
            for (int y = 1; y <= wallTop; y++) put(level, clip, casing, c[0], y, c[1]);
        if (roof) {
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                if (noise(x, wallTop + 1, z, 9) < 0.35) continue;
                put(level, clip, noise(x, wallTop + 1, z, 14) < 0.5 ? roofBlock : Blocks.STONE_BRICK_SLAB.defaultBlockState(), x, wallTop + 1, z);
            }
        }
    }

    private void factoryCompound(WorldGenLevel level, BoundingBox clip) {
        BlockState concrete = own("concrete"), casing = own("steel_casing"), belt = own("transport_belt"), pipe = own("pipe");
        clear(level, clip, 0, 1, 0, 22, 7, 18);
        // Courtyard.
        floorPad(level, clip, 0, 0, 22, 18, Blocks.COBBLESTONE.defaultBlockState(), (p, v) -> {
            double n = noise(p[0], 0, p[2], 4);
            return n < 0.35 ? concrete : n < 0.55 ? Blocks.STONE_BRICKS.defaultBlockState() : n < 0.75 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState()
                    : n < 0.85 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : n < 0.93 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
        });
        // Three decayed buildings.
        building(level, clip, 1, 1, 8, 7, 3, 5, 7, true, Blocks.STONE_BRICK_SLAB.defaultBlockState());
        building(level, clip, 14, 1, 21, 8, 4, 17, 8, true, own("concrete_casing"));
        building(level, clip, 3, 11, 10, 17, 3, 6, 11, false, concrete);
        // Barred windows.
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 1, 2, 4);
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 21, 2, 4);
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 17, 2, 1);
        // Broken belt lines between the buildings.
        for (int x = 9; x <= 13; x++) if (noise(x, 1, 4, 15) > 0.25) put(level, clip, facing(belt, Direction.EAST), x, 1, 4);
        for (int z = 8; z <= 10; z++) if (noise(6, 1, z, 16) > 0.25) put(level, clip, facing(belt, Direction.SOUTH), 6, 1, z);
        for (int x = 11; x <= 16; x++) if (noise(x, 1, 12, 17) > 0.3) put(level, clip, facing(belt, Direction.WEST), x, 1, 12);
        // Pipe line along the back with a tank.
        for (int z = 9; z <= 17; z++) if (noise(12, 1, z, 18) > 0.2) put(level, clip, pipe, 12, 1, z);
        put(level, clip, own("storage_tank"), 12, 1, 8);
        // Weathered framing: poles and casing pillars with chains between them.
        for (int y = 1; y <= 4; y++) put(level, clip, own("medium_pole"), 11, y, 9);
        for (int y = 1; y <= 3; y++) if (noise(22, y, 14, 19) > 0.2) put(level, clip, casing, 22, y, 14);
        for (int y = 1; y <= 3; y++) put(level, clip, casing, 0, y, 9);
        put(level, clip, axis(Blocks.CHAIN.defaultBlockState(), Direction.Axis.Y), 11, 5, 9);
        put(level, clip, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 11, 4, 10);
        // Remains of machines and debris.
        put(level, clip, Blocks.BLAST_FURNACE.defaultBlockState(), 2, 1, 2);
        put(level, clip, own("stone_furnace"), 7, 1, 2);
        put(level, clip, Blocks.COBWEB.defaultBlockState(), 2, 3, 6);
        put(level, clip, Blocks.COBWEB.defaultBlockState(), 20, 4, 2);
        put(level, clip, Blocks.COBWEB.defaultBlockState(), 4, 3, 16);
        put(level, clip, own("iron_chest"), 20, 1, 7);
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 18, 1, 10);
        // Loot.
        chest(level, clip, RandomSource.create(seed ^ 21), 3, 1, 6, Direction.SOUTH);
        chest(level, clip, RandomSource.create(seed ^ 22), 19, 1, 2, Direction.SOUTH);
    }

    // ---- Overworld: ruined industrial portal ----

    /** A portal frame in the plane z = {@code z}, from x0 to x1 and y0 up, with some frame blocks missing. */
    private void portalFrame(WorldGenLevel level, BoundingBox clip, int x0, int x1, int z, int y0, int height, double missing, boolean crying) {
        int y1 = y0 + height - 1;
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                if (x != x0 && x != x1 && y != y0 && y != y1) {
                    put(level, clip, Blocks.AIR.defaultBlockState(), x, y, z);
                    continue;
                }
                boolean corner = (x == x0 || x == x1) && (y == y0 || y == y1);
                if (!corner && y != y0 && noise(x, y, z, 23) < missing) {
                    put(level, clip, Blocks.AIR.defaultBlockState(), x, y, z);
                    continue;
                }
                put(level, clip, crying && noise(x, y, z, 24) < 0.3 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.OBSIDIAN.defaultBlockState(), x, y, z);
            }
        }
    }

    private void industrialPortal(WorldGenLevel level, BoundingBox clip) {
        BlockState casing = own("steel_casing"), pipe = own("pipe"), hazard = own("hazard_concrete"), concrete = own("concrete");
        clear(level, clip, 0, 1, 0, 10, 7, 10);
        floorPad(level, clip, 0, 0, 10, 10, Blocks.COBBLESTONE.defaultBlockState(), (p, v) -> {
            double n = noise(p[0], 0, p[2], 4);
            boolean edge = p[0] == 0 || p[0] == 10 || p[2] == 0 || p[2] == 10;
            if (edge && n < 0.6) return hazard;
            return n < 0.4 ? concrete : n < 0.65 ? Blocks.STONE_BRICKS.defaultBlockState() : n < 0.85 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
        });
        // Portal frame from x=3 to x=7, y=1 to y=5, at z=5.
        portalFrame(level, clip, 3, 7, 5, 1, 5, 0.3, true);
        // Steel casing gantry around it.
        for (int y = 1; y <= 6; y++) {
            if (noise(2, y, 5, 25) > 0.15) put(level, clip, casing, 2, y, 5);
            if (noise(8, y, 5, 25) > 0.15) put(level, clip, casing, 8, y, 5);
        }
        for (int x = 2; x <= 8; x++) if (noise(x, 6, 5, 26) > 0.3) put(level, clip, casing, x, 6, 5);
        // Pipes running up the gantry and along the ground.
        for (int y = 1; y <= 4; y++) if (noise(2, y, 4, 27) > 0.2) put(level, clip, pipe, 2, y, 4);
        for (int z = 6; z <= 9; z++) if (noise(8, 1, z, 28) > 0.25) put(level, clip, pipe, 8, 1, z);
        put(level, clip, own("fluid_pump"), 8, 1, 6);
        // Hazard trim posts.
        put(level, clip, casing, 1, 1, 1);
        put(level, clip, hazard, 1, 2, 1);
        put(level, clip, casing, 9, 1, 9);
        // Netherrack bleed around the portal.
        for (int x = 2; x <= 8; x++) for (int z = 3; z <= 7; z++) {
            if (z == 5 && x >= 3 && x <= 7) continue;
            double n = noise(x, 0, z, 29);
            if (n < 0.35) put(level, clip, Blocks.NETHERRACK.defaultBlockState(), x, 0, z);
            else if (n < 0.42) put(level, clip, Blocks.MAGMA_BLOCK.defaultBlockState(), x, 0, z);
        }
        if (noise(4, 1, 6, 30) > 0.4) put(level, clip, Blocks.NETHERRACK.defaultBlockState(), 4, 1, 6);
        put(level, clip, Blocks.FIRE.defaultBlockState(), 6, 1, 4);
        put(level, clip, axis(Blocks.CHAIN.defaultBlockState(), Direction.Axis.Y), 5, 7, 5);
        chest(level, clip, RandomSource.create(seed ^ 31), 1, 1, 8, Direction.EAST);
    }

    // ---- Nether: abandoned extraction bunker ----

    private void netherBunker(WorldGenLevel level, BoundingBox clip) {
        BlockState casing = own("steel_casing"), pipe = own("pipe");
        clear(level, clip, 0, 1, 0, 10, 6, 8);
        floorPad(level, clip, 0, 0, 10, 8, Blocks.BLACKSTONE.defaultBlockState(), (p, v) -> {
            double n = noise(p[0], 0, p[2], 4);
            return n < 0.3 ? casing : n < 0.45 ? Blocks.MAGMA_BLOCK.defaultBlockState() : weatheredBlackstone(p[0], 0, p[2]);
        });
        walls(level, clip, 1, 1, 9, 7, 1, 3, (p, v) -> noise(p[0], p[1], p[2], 5) < 0.25 ? casing : weatheredBlackstone(p[0], p[1], p[2]), 0.1, 5, 1);
        for (int[] c : new int[][]{{1, 1}, {9, 1}, {1, 7}, {9, 7}})
            for (int y = 1; y <= 4; y++) put(level, clip, casing, c[0], y, c[1]);
        // Roof, partly collapsed.
        for (int x = 1; x <= 9; x++) for (int z = 1; z <= 7; z++) {
            double n = noise(x, 4, z, 9);
            if (n < 0.3) continue;
            put(level, clip, n < 0.5 ? casing : weatheredNetherBricks(x, 4, z), x, 4, z);
        }
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 1, 2, 4);
        put(level, clip, Blocks.IRON_BARS.defaultBlockState(), 9, 2, 4);
        // Broken pipes and a drill head.
        for (int x = 2; x <= 8; x++) if (noise(x, 1, 8, 32) > 0.3) put(level, clip, pipe, x, 1, 8);
        put(level, clip, pipe, 10, 1, 4);
        put(level, clip, own("drill_head"), 3, 1, 6);
        // Weathering: netherrack and magma.
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 8; z++) {
            double n = noise(x, 1, z, 33);
            if ((x == 0 || x == 10 || z == 0) && n < 0.3) put(level, clip, Blocks.NETHERRACK.defaultBlockState(), x, 1, z);
        }
        put(level, clip, axis(Blocks.CHAIN.defaultBlockState(), Direction.Axis.Y), 5, 3, 4);
        put(level, clip, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), 5, 2, 4);
        chest(level, clip, RandomSource.create(seed ^ 41), 7, 1, 6, Direction.NORTH);
    }

    // ---- Nether: ruined relay portal ----

    private void netherRelay(WorldGenLevel level, BoundingBox clip) {
        BlockState casing = own("steel_casing"), pipe = own("pipe"), hazard = own("hazard_concrete");
        clear(level, clip, 0, 1, 0, 12, 7, 10);
        floorPad(level, clip, 0, 0, 12, 10, Blocks.BLACKSTONE.defaultBlockState(), (p, v) -> {
            double n = noise(p[0], 0, p[2], 4);
            boolean edge = p[0] == 0 || p[0] == 12 || p[2] == 0 || p[2] == 10;
            if (edge && n < 0.5) return hazard;
            return n < 0.3 ? casing : weatheredBlackstone(p[0], 0, p[2]);
        });
        // Broken portal at z=4, x=4..8, y=1..5.
        portalFrame(level, clip, 4, 8, 4, 1, 5, 0.35, true);
        // Casing frame and tank framing.
        for (int y = 1; y <= 6; y++) {
            if (noise(3, y, 4, 25) > 0.1) put(level, clip, casing, 3, y, 4);
            if (noise(9, y, 4, 25) > 0.1) put(level, clip, casing, 9, y, 4);
        }
        for (int x = 3; x <= 9; x++) if (noise(x, 6, 4, 26) > 0.25) put(level, clip, casing, x, 6, 4);
        for (int[] c : new int[][]{{1, 8}, {3, 8}, {1, 9}, {3, 9}})
            for (int y = 1; y <= 3; y++) if (noise(c[0], y, c[1], 34) > 0.2) put(level, clip, casing, c[0], y, c[1]);
        put(level, clip, own("storage_tank"), 2, 1, 8);
        // Pipes and a pump.
        for (int z = 5; z <= 9; z++) if (noise(10, 1, z, 28) > 0.2) put(level, clip, pipe, 10, 1, z);
        for (int x = 4; x <= 9; x++) if (noise(x, 1, 9, 35) > 0.3) put(level, clip, pipe, x, 1, 9);
        put(level, clip, own("fluid_pump"), 10, 1, 5);
        put(level, clip, own("constant_combinator"), 11, 1, 2);
        // Weathering.
        for (int x = 3; x <= 9; x++) for (int z = 2; z <= 6; z++) {
            if (z == 4 && x >= 4 && x <= 8) continue;
            if (noise(x, 0, z, 29) < 0.3) put(level, clip, Blocks.NETHERRACK.defaultBlockState(), x, 0, z);
        }
        put(level, clip, axis(Blocks.CHAIN.defaultBlockState(), Direction.Axis.Y), 6, 7, 4);
        chest(level, clip, RandomSource.create(seed ^ 51), 11, 1, 8, Direction.WEST);
    }
}
