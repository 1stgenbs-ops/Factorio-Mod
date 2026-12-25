package ferroworks.mod.test;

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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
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
