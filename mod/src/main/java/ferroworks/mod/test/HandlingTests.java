package ferroworks.mod.test;

import ferroworks.core.Pos;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.block.Handling;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** What players do with machines: make them, feed them, turn them, replace them and read how they are doing. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class HandlingTests {
    private HandlingTests() {}

    /** Whatever can be made at a crafting table costs the same in an assembler. */
    @GameTest(template = ROOM)
    public static void assemblersCostTheSameAsHands(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager();
        List<RecipeHolder<MachineRecipe>> made = recipes.getAllRecipesFor(Content.RECIPE_TYPE.get());
        int checked = 0;
        for (var hand : recipes.getAllRecipesFor(RecipeType.CRAFTING)) {
            ItemStack result = hand.value().getResultItem(h.getLevel().registryAccess());
            if (!hand.id().getNamespace().equals(Ferroworks.ID) || !BuiltInRegistries.ITEM.getKey(result.getItem()).getNamespace().equals(Ferroworks.ID)) continue;
            // Turns something back into what it was made of.
            if (hand.id().getPath().contains("_from_")) continue;
            MachineRecipe same = made.stream().map(RecipeHolder::value).filter(r -> r.category().equals("crafting")
                    && r.results().size() == 1 && r.results().get(0).item() == result.getItem()).findFirst().orElse(null);
            h.assertTrue(same != null, "no assembler makes " + result);
            int out = same.results().get(0).count(), all = 0;
            for (MachineRecipe.Part p : same.ingredients()) {
                int n = 0;
                for (Ingredient i : hand.value().getIngredients()) if (!i.isEmpty() && p.test(i.getItems()[0])) n++;
                h.assertTrue(n * out == p.count() * result.getCount(), result + " takes " + n + " " + p.item() + " by hand, but " + p.count() + " for " + out);
                all += n;
            }
            h.assertTrue(all == hand.value().getIngredients().stream().filter(i -> !i.isEmpty()).count(), result + " needs something else by hand");
            checked++;
        }
        h.assertTrue(checked > 30, "only " + checked + " recipes");
        h.succeed();
    }

    /** Our furnaces also do what those of Minecraft do, and burn logs when they are cold. */
    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void furnacesSmeltOrdinaryThings(GameTestHelper h) {
        Crafter sand = (Crafter) put(h, "stone_furnace", 1, 2, 1, Direction.NORTH), logs = (Crafter) put(h, "stone_furnace", 3, 2, 1, Direction.NORTH);
        give(h, sand, Items.COAL, 1);
        give(h, sand, Items.SAND, 2);
        give(h, logs, Items.OAK_LOG, 1);
        h.assertTrue(logs.burner.count == 1 && logs.recipe() == null, "a cold furnace burns logs");
        give(h, logs, Items.OAK_LOG, 1);
        h.assertTrue(logs.burner.count == 1 && logs.inputCount(0) == 1, "with fuel they are smelted");
        h.assertTrue(logs.accepts(id(h, Items.DIRT)) == 0, "dirt is nothing for a furnace");
        h.assertTrue(factory(h).catalog.startingWith("smelting", id(h, Items.RAW_IRON)).get(0).out()[0].item() == id(h, ours("iron_plate")), "iron becomes plates, not ingots");
        h.succeedWhen(() -> {
            h.assertTrue(sand.recipe() != null && sand.outputCount(0) == 2 && sand.recipe().out()[0].item() == id(h, Items.GLASS), "no glass yet");
            h.assertTrue(logs.outputCount(0) == 1 && logs.recipe().out()[0].item() == id(h, Items.CHARCOAL), "no charcoal yet");
        });
    }

    private static ServerPlayer player(GameTestHelper h, Node near) {
        ServerPlayer p = FakePlayerFactory.getMinecraft(h.getLevel());
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.moveTo(Vec3.atCenterOf(BlockPos.of(near.pos).above()));
        return p;
    }

    /** Clicks a machine with something in the hand, the way the game does. */
    private static void click(ServerPlayer p, Node n, ItemStack with) {
        p.setItemInHand(InteractionHand.MAIN_HAND, with);
        BlockPos pos = BlockPos.of(n.pos);
        p.gameMode.useItemOn(p, p.serverLevel(), with, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static Node at(GameTestHelper h, Node was) {
        return factory(h).at(was.pos);
    }

    /** A better machine clicked onto an old one takes its place, with all that was inside. */
    @GameTest(template = ROOM)
    public static void betterMachinesTakeThePlaceOfOldOnes(GameTestHelper h) {
        Crafter old = (Crafter) put(h, "assembler", 2, 2, 2, Direction.EAST);
        ServerPlayer p = player(h, old);
        old.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        give(h, old, ours("iron_plate"), 3);
        click(p, old, new ItemStack(ours("assembler_2"), 2));
        Crafter now = (Crafter) at(h, old);
        h.assertTrue(now.proto.name().equals("assembler_2") && now.dir == old.dir && now.recipe() == old.recipe() && now.inputCount(0) == 3, "the new one goes on");
        h.assertTrue(h.getLevel().getBlockState(BlockPos.of(old.pos)).is(Content.MACHINES.get("assembler_2")), "the block is a new one");
        h.assertTrue(p.getMainHandItem().getCount() == 1 && p.getInventory().countItem(ours("assembler")) == 1, "one is used up, the old one comes back");
        click(p, now, new ItemStack(ours("inserter")));
        h.assertTrue(at(h, now) == now, "another kind of machine is built beside it");

        BeltNode belt = (BeltNode) put(h, "transport_belt", 5, 2, 2, Direction.EAST);
        factory(h).belts.put(belt.belt, 0, id(h, Items.COAL));
        click(p, belt, new ItemStack(ours("fast_transport_belt")));
        h.assertTrue(at(h, belt).proto.name().equals("fast_transport_belt") && factory(h).belts.tileItems(((BeltNode) at(h, belt)).belt)[0].length == 2, "a faster belt with the same coal");

        Chest box = (Chest) put(h, "iron_chest", 7, 2, 2, Direction.EAST);
        box.insert(id(h, Items.COAL), 100);
        click(p, box, new ItemStack(ours("wooden_chest")));
        h.assertTrue(at(h, box) == box, "a smaller chest does not");
        click(p, box, new ItemStack(ours("steel_chest")));
        h.assertTrue(count(h, at(h, box), Items.COAL) == 100, "nothing falls out");
        h.succeed();
    }

    /** The key turns machines without emptying them, and tools of other mods may do so, too. */
    @GameTest(template = ROOM)
    public static void machinesTurnInPlace(GameTestHelper h) {
        Inserter arm = (Inserter) put(h, "inserter", 2, 2, 2, Direction.EAST);
        arm.setFilter(id(h, Items.COAL));
        ServerPlayer p = player(h, arm);
        BlockPos pos = BlockPos.of(arm.pos);
        Handling.act(p, pos, Handling.Deed.TURN);
        Inserter now = (Inserter) at(h, arm);
        h.assertTrue(now.dir == arm.dir.right() && now.filter() == arm.filter() && MachineBlock.dir(h.getLevel().getBlockState(pos)) == now.dir, "turned clockwise");
        Handling.act(p, pos, Handling.Deed.TURN_BACK);
        h.assertTrue(at(h, arm).dir == arm.dir, "and back");
        h.getLevel().setBlockAndUpdate(pos, h.getLevel().getBlockState(pos).rotate(h.getLevel(), pos, Rotation.CLOCKWISE_180));
        h.assertTrue(at(h, arm).dir == arm.dir.opposite() && ((Inserter) at(h, arm)).filter() == arm.filter(), "another mod turned it");

        BeltNode in = (BeltNode) put(h, "underground_belt", 2, 2, 5, Direction.EAST);
        BlockPos far = BlockPos.of(Pos.step(in.pos, in.dir, 3));
        h.getLevel().setBlockAndUpdate(far, h.getLevel().getBlockState(BlockPos.of(in.pos)).setValue(MachineBlock.EXIT, true));
        p.moveTo(Vec3.atCenterOf(BlockPos.of(in.pos).above()));
        Handling.act(p, BlockPos.of(in.pos), Handling.Deed.TURN);
        BeltNode exit = (BeltNode) at(h, in), entry = (BeltNode) factory(h).at(far.asLong());
        h.assertTrue(exit.isExit() && !entry.isExit() && factory(h).mate(entry) == exit && entry.dir == in.dir.opposite(), "both ends turn round");
        h.succeed();
    }

    /** Settings go from one machine to another with two keys. */
    @GameTest(template = ROOM)
    public static void settingsCanBeCopied(GameTestHelper h) {
        Crafter a = (Crafter) put(h, "assembler_2", 2, 2, 2, Direction.EAST), b = (Crafter) put(h, "assembler_2", 4, 2, 2, Direction.EAST);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        a.addCards(factory(h), id(h, ours("speed_card")), 2);
        Node chest = put(h, "iron_chest", 3, 2, 4, Direction.EAST);
        ServerPlayer p = player(h, a);
        p.getInventory().add(new ItemStack(ours("speed_card"), 1));
        Handling.act(p, BlockPos.of(a.pos), Handling.Deed.COPY);
        Handling.act(p, BlockPos.of(chest.pos), Handling.Deed.PASTE);
        Handling.act(p, BlockPos.of(b.pos), Handling.Deed.PASTE);
        h.assertTrue(b.recipe() == a.recipe() && b.cards.total() == 1 && p.getInventory().countItem(ours("speed_card")) == 0, "the same recipe, and as many cards as there were");
        h.succeed();
    }
}
