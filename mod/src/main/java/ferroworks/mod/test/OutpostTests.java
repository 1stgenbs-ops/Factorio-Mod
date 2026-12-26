package ferroworks.mod.test;

import com.mojang.authlib.GameProfile;
import ferroworks.core.Deposits;
import ferroworks.core.Factory;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.block.DepositBlock;
import ferroworks.mod.worldgen.Outposts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Nether and End outposts: deposits, where they lie, their tags and the dimensional recipe gates. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class OutpostTests {
    private static final String ROOM = "empty";

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(Ferroworks.id(name));
    }

    private static void drill(GameTestHelper h, String deposit, Item gives, String name) {
        Block b = block(deposit);
        h.assertTrue(b instanceof DepositBlock, deposit + " is a deposit");
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) h.setBlock(x, 1, z, b);
        give(h, put(h, "burner_drill", 1, 2, 1, Direction.EAST), Items.COAL, 5);
        Node chest = put(h, "iron_chest", 2, 2, 1, Direction.WEST);
        h.succeedWhen(() -> h.assertTrue(count(h, chest, gives) >= 1, "no " + name + " yet, status " + ((Drill) factory(h).at(h.absolutePos(new BlockPos(1, 2, 1)).asLong())).status));
    }

    @GameTest(template = ROOM, timeoutTicks = 800)
    public static void drillsMineNetherQuartz(GameTestHelper h) {
        drill(h, "nether_quartz_deposit", Items.QUARTZ, "quartz");
    }

    @GameTest(template = ROOM, timeoutTicks = 800)
    public static void drillsMineBrimstone(GameTestHelper h) {
        drill(h, "brimstone_deposit", ours("sulfur"), "sulfur");
    }

    @GameTest(template = ROOM, timeoutTicks = 800)
    public static void drillsMineAncientDebris(GameTestHelper h) {
        drill(h, "ancient_debris_vein", Items.ANCIENT_DEBRIS, "ancient debris");
    }

    @GameTest(template = ROOM, timeoutTicks = 800)
    public static void drillsMineVoidCrystals(GameTestHelper h) {
        drill(h, "void_crystal_deposit", ours("void_crystal"), "void crystals");
    }

    /** Nobody gets ore out of a deposit without a drill: it breaks slower than obsidian, is gone then and drops nothing. */
    @GameTest(template = ROOM, timeoutTicks = 100)
    public static void brokenDepositsGiveNothing(GameTestHelper h) {
        Deposits deposits = factory(h).deposits;
        FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "Miner"));
        p.setGameMode(GameType.SURVIVAL);
        p.setOnGround(true);
        BlockPos at = new BlockPos(4, 2, 4), abs = h.absolutePos(at);
        p.moveTo(abs.getX() + 1.5, abs.getY(), abs.getZ() + 0.5);
        List<DeferredBlock<DepositBlock>> all = new ArrayList<>(Content.DEPOSITS.keySet());
        all.addAll(Content.OUTPOSTS);
        for (DeferredBlock<DepositBlock> b : all) {
            String name = b.getId().getPath();
            for (Item tool : List.of(Items.AIR, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE)) {
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                h.setBlock(at, Blocks.OBSIDIAN);
                float obsidian = h.getBlockState(at).getDestroyProgress(p, h.getLevel(), abs);
                h.setBlock(at, b.get());
                float deposit = h.getBlockState(at).getDestroyProgress(p, h.getLevel(), abs);
                h.assertTrue(deposit > 0 && deposit < obsidian, name + " breaks faster than obsidian with " + tool);
                h.assertTrue(deposits.amount(abs.asLong()) > 1, name + " holds ore");
                h.assertTrue(p.gameMode.destroyBlock(abs), name + " breaks with " + tool);
                h.assertBlockPresent(Blocks.AIR, at);
                h.assertTrue(deposits.known(abs.asLong()) == null, name + " is forgotten");
            }
        }
        h.assertEntityNotPresent(EntityType.ITEM);
        h.succeed();
    }

    /** A drill goes on with what is left when a player breaks a deposit under it, and stops when all are gone. */
    @GameTest(template = ROOM, timeoutTicks = 800)
    public static void drillOutlivesABrokenDeposit(GameTestHelper h) {
        BlockPos first = new BlockPos(0, 1, 0), second = new BlockPos(1, 1, 1);
        h.setBlock(first, block("iron_deposit"));
        h.setBlock(second, block("iron_deposit"));
        Drill d = (Drill) put(h, "burner_drill", 1, 2, 1, Direction.EAST);
        give(h, d, Items.COAL, 5);
        Node chest = put(h, "iron_chest", 2, 2, 1, Direction.WEST);
        int[] had = {0};
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(count(h, chest, Items.RAW_IRON) >= 1, "no ore yet"))
                .thenExecute(() -> {
                    h.assertTrue(d.cellCount() == 2, "two deposits in reach");
                    had[0] = count(h, chest, Items.RAW_IRON);
                    h.destroyBlock(first);
                })
                .thenWaitUntil(() -> h.assertTrue(d.cellCount() == 1 && count(h, chest, Items.RAW_IRON) >= had[0] + 2, "the other deposit still gives ore"))
                .thenExecute(() -> h.destroyBlock(second))
                .thenWaitUntil(() -> h.assertTrue(d.status == Node.Status.NO_RESOURCES, "still " + d.status))
                .thenSucceed();
    }

    /** A drill on a platform mines the ore far below it, and the block farthest to the side turns to stone first. */
    @GameTest(template = "huge", timeoutTicks = 800)
    public static void drillOnAPlatform(GameTestHelper h) {
        BlockPos under = new BlockPos(1, 1, 1), aside = new BlockPos(0, 1, 0);
        for (BlockPos p : List.of(under, aside)) h.setBlock(p, block("iron_deposit"));
        int up = under.getY() + Drill.GAP + 1;
        h.setBlock(1, up - 1, 1, Blocks.OAK_PLANKS);
        for (BlockPos p : List.of(under, aside)) factory(h).deposits.set(h.absolutePos(p).asLong(), id(h, Items.RAW_IRON), 2);
        Drill d = (Drill) put(h, "burner_drill", 1, up, 1, Direction.EAST);
        give(h, d, Items.COAL, 5);
        Node chest = put(h, "iron_chest", 2, up, 1, Direction.WEST);
        h.startSequence()
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.STONE, aside))
                .thenExecute(() -> h.assertBlockPresent(block("iron_deposit"), under))
                .thenWaitUntil(() -> h.assertBlockPresent(Blocks.STONE, under))
                .thenWaitUntil(() -> h.assertTrue(count(h, chest, Items.RAW_IRON) == 4 && d.status == Node.Status.NO_RESOURCES, "still " + d.status))
                .thenSucceed();
    }

    /** Outpost deposits keep hundreds of items, like those of the Overworld, and leave their own rock when used up. */
    @GameTest(template = ROOM)
    public static void outpostDepositsHoldOreAndLeaveTheirRock(GameTestHelper h) {
        Factory f = factory(h);
        for (String deposit : List.of("nether_quartz_deposit", "brimstone_deposit", "ancient_debris_vein", "void_crystal_deposit")) {
            BlockPos pos = new BlockPos(1, 1, 1);
            h.setBlock(pos, block(deposit));
            BlockPos abs = h.absolutePos(pos);
            f.deposits.forget(abs.asLong());
            int amount = f.deposits.amount(abs.asLong());
            h.assertTrue(amount > 1, deposit + " holds " + amount);
            h.assertTrue(f.deposits.mine(abs.asLong()) != 0 && f.deposits.amount(abs.asLong()) == amount - 1, deposit + " gives one item at a time");
            f.deposits.forget(abs.asLong());
            h.setBlock(pos, Blocks.AIR);
        }
        h.assertTrue(Outposts.spent(block("void_crystal_deposit")).is(Blocks.END_STONE), "void crystal leaves end stone");
        h.assertTrue(Outposts.spent(block("brimstone_deposit")).is(Blocks.NETHERRACK), "brimstone leaves netherrack");
        h.succeed();
    }

    /** Void crystals lie only on the outer End islands, more than 500 blocks from the middle. */
    @GameTest(template = ROOM)
    public static void voidCrystalsStayOffTheMainIsland(GameTestHelper h) {
        h.assertFalse(Outposts.outerEnd(0, 0), "middle of the End");
        h.assertFalse(Outposts.outerEnd(500, 0), "500 blocks out");
        h.assertFalse(Outposts.outerEnd(350, 350), "inside 500 blocks");
        h.assertTrue(Outposts.outerEnd(501, 0), "501 blocks out");
        h.assertTrue(Outposts.outerEnd(-1200, 900), "far outer islands");
        var end = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.END);
        if (end != null) {
            for (int x = -480; x <= 480; x += 16) {
                for (int z = -480; z <= 480; z += 16) {
                    if (Outposts.outerEnd(x, z)) continue;
                    h.assertTrue(Outposts.kind(end, x, z) < 0, "a deposit on the main island at " + x + ", " + z);
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = ROOM)
    public static void outpostDepositsAreOres(GameTestHelper h) {
        TagKey<Block> ores = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores"));
        Map<String, String> kinds = Map.of("nether_quartz_deposit", "quartz", "brimstone_deposit", "sulfur", "ancient_debris_vein", "netherite_scrap", "void_crystal_deposit", "ender");
        kinds.forEach((deposit, ore) -> {
            Block b = block(deposit);
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores/" + ore));
            h.assertTrue(h.getLevel().registryAccess().registryOrThrow(Registries.BLOCK).wrapAsHolder(b).is(tag), deposit + " is c:ores/" + ore);
            h.assertTrue(h.getLevel().registryAccess().registryOrThrow(Registries.BLOCK).wrapAsHolder(b).is(ores), deposit + " is c:ores");
        });
        TagKey<Item> ender = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "gems/ender"));
        h.assertTrue(ours("void_crystal").getDefaultInstance().is(ender), "void crystal is c:gems/ender");
        h.succeed();
    }

    private static MachineRecipe recipe(GameTestHelper h, String name) {
        var holder = h.getLevel().getRecipeManager().byKey(Ferroworks.id("crafting/" + name));
        h.assertTrue(holder.isPresent() && holder.get().value() instanceof MachineRecipe, "recipe " + name);
        return (MachineRecipe) holder.get().value();
    }

    private static boolean takes(MachineRecipe r, Item item, int count) {
        for (MachineRecipe.Part p : r.ingredients()) {
            if (p.count() != count) continue;
            if (p.items().contains(item)) return true;
        }
        return false;
    }

    /** Dimensional gates: Nether materials mid-game, boss drops once for the silo, void crystals for every rocket. */
    @GameTest(template = ROOM)
    public static void recipesNeedTheOtherDimensions(GameTestHelper h) {
        h.assertTrue(takes(recipe(h, "processing_unit"), Items.QUARTZ, 5), "processing units need quartz");
        h.assertTrue(takes(recipe(h, "rocket_fuel"), Items.BLAZE_POWDER, 1), "rocket fuel needs blaze powder");
        h.assertTrue(takes(recipe(h, "nuclear_reactor"), Items.NETHERITE_INGOT, 4), "nuclear reactors need netherite");
        MachineRecipe silo = recipe(h, "rocket_silo");
        h.assertTrue(takes(silo, Items.NETHERITE_INGOT, 10), "the rocket silo needs netherite");
        h.assertTrue(takes(silo, Items.NETHER_STAR, 1), "the rocket silo needs a nether star");
        h.assertTrue(takes(silo, Items.DRAGON_BREATH, 4), "the rocket silo needs dragon's breath");
        h.assertTrue(takes(recipe(h, "rocket_control_unit"), ours("void_crystal"), 2), "rocket control units need void crystals");
        MachineRecipe satellite = recipe(h, "satellite");
        h.assertTrue(takes(satellite, ours("void_crystal"), 20), "satellites need void crystals");
        h.assertTrue(takes(satellite, Items.ENDER_EYE, 4), "satellites need eyes of ender");
        // Boss drops are not a tax on every launch.
        h.assertFalse(takes(recipe(h, "rocket_control_unit"), Items.NETHER_STAR, 1) || takes(satellite, Items.NETHER_STAR, 1), "no nether star in repeatable parts");
        h.succeed();
    }
}
