package ferroworks.mod.test;

import ferroworks.mod.Ferroworks;
import ferroworks.mod.worldgen.RuinKind;
import ferroworks.mod.worldgen.RuinPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Abandoned factory ruins in the Overworld and the Nether, and their loot chests. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class RuinsTests {
    private static final String ROOM = "empty";

    private static ResourceKey<LootTable> lootKey(RuinKind k) {
        return ResourceKey.create(Registries.LOOT_TABLE, Ferroworks.id("chests/" + k.loot));
    }

    @GameTest(template = ROOM)
    public static void ruinsAndTheirLootTablesAreRegistered(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_TYPE.containsKey(Ferroworks.id("ruin")), "structure type ferroworks:ruin");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.STRUCTURE_PIECE.containsKey(Ferroworks.id("ruin")), "piece type ferroworks:ruin");
        for (RuinKind k : RuinKind.values()) {
            Structure s = structures.get(Ferroworks.id(k.id));
            h.assertTrue(s instanceof ferroworks.mod.worldgen.RuinStructure r && r.kind == k, "structure ferroworks:" + k.id);
            StructureSet set = sets.get(Ferroworks.id(k.id));
            h.assertTrue(set != null && set.structures().stream().anyMatch(e -> e.structure().value() == s), "structure set ferroworks:" + k.id);
            h.assertTrue(set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement, k.id + " is randomly spread");
            TagKey<Biome> want = TagKey.create(Registries.BIOME, Ferroworks.id(k.nether ? "has_structure/nether_ruins" : "has_structure/overworld_ruins"));
            var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
            for (var b : s.biomes()) {
                h.assertTrue(b.is(want), k.id + " only in " + want.location());
            }
            LootTable table = level.getServer().reloadableRegistries().getLootTable(lootKey(k));
            h.assertTrue(table != LootTable.EMPTY, "loot table " + lootKey(k).location());
        }
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        TagKey<Biome> over = TagKey.create(Registries.BIOME, Ferroworks.id("has_structure/overworld_ruins"));
        h.assertFalse(biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.OCEAN).is(over), "no ruins in oceans");
        h.assertFalse(biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.DEEP_OCEAN).is(over), "no ruins in deep oceans");
        h.assertFalse(biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.RIVER).is(over), "no ruins in rivers");
        h.assertTrue(biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).is(over), "ruins in plains");
        h.succeed();
    }

    @GameTest(template = ROOM)
    public static void ruinLootTablesGiveLoot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (RuinKind k : RuinKind.values()) {
            LootTable table = level.getServer().reloadableRegistries().getLootTable(lootKey(k));
            for (int i = 0; i < 40; i++) {
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO)))
                        .create(LootContextParamSets.CHEST);
                List<ItemStack> items = table.getRandomItems(params);
                int n = 0;
                for (ItemStack s : items) {
                    h.assertFalse(s.isEmpty(), k.loot + " gave an empty stack");
                    n += s.getCount();
                }
                h.assertTrue(n > 0, k.loot + " gave nothing on roll " + i);
            }
        }
        h.succeed();
    }

    /** Builds a ruin far from the test grid on a stone platform, and returns the piece. */
    private static RuinPiece build(GameTestHelper h, RuinKind k, int slot, Direction facing, boolean nether) {
        ServerLevel level = h.getLevel();
        int ox = 20000 + slot * 256, oz = 20000;
        int floor = 100;
        for (int cx = (ox - 4) >> 4; cx <= (ox + 32) >> 4; cx++)
            for (int cz = (oz - 4) >> 4; cz <= (oz + 32) >> 4; cz++) level.getChunk(cx, cz);
        for (int x = ox - 3; x <= ox + 28; x++) {
            for (int z = oz - 3; z <= oz + 28; z++) {
                for (int y = floor - 6; y < floor; y++) level.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 2);
                for (int y = floor; y <= floor + 14; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                if (nether) {
                    // A cavern: netherrack floor with a ceiling high above.
                    level.setBlock(new BlockPos(x, floor - 1, z), Blocks.NETHERRACK.defaultBlockState(), 2);
                    level.setBlock(new BlockPos(x, floor + 14, z), Blocks.NETHERRACK.defaultBlockState(), 2);
                }
            }
        }
        RuinPiece piece = new RuinPiece(k, ox, nether ? 32 : floor, oz, facing, 1234L + slot);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.random,
                BoundingBox.infinite(), new ChunkPos(ox >> 4, oz >> 4), BlockPos.ZERO);
        return piece;
    }

    private static void checkBuilt(GameTestHelper h, RuinKind k, RuinPiece piece) {
        ServerLevel level = h.getLevel();
        BoundingBox bb = piece.getBoundingBox();
        h.assertTrue(bb.getXSpan() == k.width && bb.getZSpan() == k.depth || bb.getXSpan() == k.depth && bb.getZSpan() == k.width,
                k.id + " bounding box " + bb + " has the size of the ruin");
        int chests = 0, solid = 0, weathered = 0, ours = 0;
        List<BlockPos> chestPos = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(bb.minX() - 1, bb.minY() - 1, bb.minZ() - 1, bb.maxX() + 1, bb.maxY() + 1, bb.maxZ() + 1)) {
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.CHEST)) {
                chests++;
                chestPos.add(p.immutable());
                h.assertTrue(level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity c && lootKey(k).equals(c.getLootTable()),
                        k.id + " chest at " + p + " uses " + lootKey(k).location());
            }
            if (!s.isAir()) solid++;
            if (s.is(Blocks.CRACKED_STONE_BRICKS) || s.is(Blocks.MOSSY_STONE_BRICKS) || s.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)
                    || s.is(Blocks.CRACKED_NETHER_BRICKS) || s.is(Blocks.COBWEB) || s.is(Blocks.NETHERRACK) || s.is(Blocks.CRYING_OBSIDIAN)) weathered++;
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(Ferroworks.ID)) ours++;
        }
        h.assertTrue(chests == k.chests, k.id + " has " + chests + " chests, expected " + k.chests);
        h.assertTrue(solid > 40, k.id + " placed only " + solid + " blocks");
        h.assertTrue(weathered > 0, k.id + " has no weathered blocks");
        h.assertTrue(ours > 0, k.id + " has no Ferroworks blocks");
        // The floor rests on solid ground: under the middle of the ruin there is no air.
        BlockPos c = bb.getCenter();
        boolean supported = false;
        for (int y = bb.minY(); y >= bb.minY() - 3; y--) if (level.getBlockState(new BlockPos(c.getX(), y, c.getZ())).isSolid()) supported = true;
        h.assertTrue(supported, k.id + " floats");
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void overworldRuinsGenerateWithLootChests(GameTestHelper h) {
        int slot = 0;
        for (RuinKind k : RuinKind.values()) {
            if (k.nether) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                checkBuilt(h, k, build(h, k, slot++, d, false));
            }
        }
        h.succeed();
    }

    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void netherRuinsGenerateWithLootChests(GameTestHelper h) {
        int slot = 20;
        for (RuinKind k : RuinKind.values()) {
            if (!k.nether) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                RuinPiece piece = build(h, k, slot++, d, true);
                checkBuilt(h, k, piece);
                h.assertTrue(piece.getBoundingBox().minY() == 100, k.id + " stands on the cavern floor, floor at " + piece.getBoundingBox().minY());
            }
        }
        h.succeed();
    }

    /** Generates each ruin the way the world does, from its structure start, and places it chunk by chunk. */
    @GameTest(template = ROOM, timeoutTicks = 400)
    public static void ruinStartsGenerateAndPlaceThroughWorldgen(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        int slot = 40;
        for (RuinKind k : RuinKind.values()) {
            Structure s = structures.get(Ferroworks.id(k.id));
            int found = 0, placedChests = 0;
            for (int attempt = 0; attempt < 12 && found < 1; attempt++, slot++) {
                int cx = (40000 + slot * 256) >> 4, cz = 40000 >> 4;
                for (int dx = -2; dx <= 3; dx++) for (int dz = -2; dz <= 3; dz++) level.getChunk(cx + dx, cz + dz);
                var gen = level.getChunkSource().getGenerator();
                var start = s.generate(level.registryAccess(), gen, gen.getBiomeSource(), level.getChunkSource().randomState(),
                        level.getServer().getStructureManager(), level.getSeed(), new ChunkPos(cx, cz), 0, level, b -> true);
                if (!start.isValid()) continue;
                found++;
                if (k.nether) {
                    // The test world is an Overworld: carve a Nether-like cavern with a floor at y = 50 and a ceiling at y = 80.
                    for (int x = (cx - 2) << 4; x < (cx + 4) << 4; x++) for (int z = (cz - 2) << 4; z < (cz + 4) << 4; z++) {
                        for (int y = 20; y < 50; y++) level.setBlock(new BlockPos(x, y, z), Blocks.NETHERRACK.defaultBlockState(), 2);
                        for (int y = 50; y < 80; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                        for (int y = 80; y < 84; y++) level.setBlock(new BlockPos(x, y, z), Blocks.NETHERRACK.defaultBlockState(), 2);
                    }
                }
                h.assertTrue(start.getPieces().size() == 1 && start.getPieces().get(0) instanceof RuinPiece rp && rp.kind() == k, k.id + " start has one ruin piece");
                for (int dx = -2; dx <= 3; dx++) for (int dz = -2; dz <= 3; dz++) {
                    ChunkPos cp = new ChunkPos(cx + dx, cz + dz);
                    BoundingBox box = new BoundingBox(cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(),
                            cp.getMaxBlockX(), level.getMaxBuildHeight(), cp.getMaxBlockZ());
                    start.placeInChunk(level, level.structureManager(), gen, level.random, box, cp);
                }
                BoundingBox bb = start.getBoundingBox();
                for (BlockPos p : BlockPos.betweenClosed(bb.minX() - 1, bb.minY() - 1, bb.minZ() - 1, bb.maxX() + 1, bb.maxY() + 1, bb.maxZ() + 1)) {
                    if (level.getBlockState(p).is(Blocks.CHEST) && level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity c
                            && lootKey(k).equals(c.getLootTable())) placedChests++;
                }
                if (!k.nether) h.assertTrue(placedChests == k.chests, k.id + " placed " + placedChests + " loot chests through worldgen, box " + bb);
                else {
                    h.assertTrue(placedChests == k.chests, k.id + " placed " + placedChests + " loot chests through worldgen, box " + bb);
                    h.assertTrue(bb.minY() == 50, k.id + " stands on the cavern floor, box " + bb);
                }
            }
            h.assertTrue(found >= 1, k.id + " never generated a start with its ruin" + (k.nether ? " (nether ruins need a cavern floor)" : ""));
        }
        h.succeed();
    }

    @GameTest(template = ROOM)
    public static void netherFloorsRejectLavaAndTheBedrockRoof(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos base = h.absolutePos(new BlockPos(1, 0, 1));
        int x = 30000, z = 30000;
        level.getChunk(x >> 4, z >> 4);
        // A cavern: lava sea at the bottom, a netherrack floor, open space, a ceiling, and bedrock roof on top.
        for (int y = 0; y < 128; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        for (int y = 0; y <= 31; y++) level.setBlock(new BlockPos(x, y, z), Blocks.LAVA.defaultBlockState(), 2);
        level.setBlock(new BlockPos(x, 32, z), Blocks.NETHERRACK.defaultBlockState(), 2);
        for (int y = 40; y <= 45; y++) level.setBlock(new BlockPos(x, y, z), Blocks.NETHERRACK.defaultBlockState(), 2);
        for (int y = 123; y <= 127; y++) level.setBlock(new BlockPos(x, y, z), Blocks.BEDROCK.defaultBlockState(), 2);
        int floor = RuinPiece.netherFloor(level, x, z, 7);
        h.assertTrue(floor == 32, "the cavern floor above the lava sea, got " + floor);
        // Lava on the floor: no floor there.
        level.setBlock(new BlockPos(x, 33, z), Blocks.LAVA.defaultBlockState(), 2);
        int flooded = RuinPiece.netherFloor(level, x, z, 7);
        h.assertTrue(flooded != 32, "a floor covered by lava is rejected, got " + flooded);
        level.setBlock(new BlockPos(x, 33, z), Blocks.AIR.defaultBlockState(), 2);
        // Only the top of the bedrock roof left: nothing above it, so it is not a floor.
        for (int y = 0; y <= 45; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        int roof = RuinPiece.netherFloor(level, x, z, 7);
        h.assertTrue(roof == Integer.MIN_VALUE, "the bedrock roof is not a floor, got " + roof);
        for (int y = 0; y < 128; y++) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        h.succeed();
    }
}
