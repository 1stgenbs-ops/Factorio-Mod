package ferroworks.mod.test;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Research;
import ferroworks.core.belt.Belt;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.swarm.Cell;
import ferroworks.core.swarm.Hive;
import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.ResearchData;
import ferroworks.mod.swarm.Skitter;
import ferroworks.mod.worldgen.DepositMap;
import ferroworks.mod.worldgen.WorldRules;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Builds small factories out of real blocks. Run with {@code ./gradlew :mod:runGameTestServer}. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class FactoryTests {
    public static final String ROOM = "empty";

    public static Factory factory(GameTestHelper h) {
        return FactoryLevel.get(h.getLevel()).factory;
    }

    public static Node put(GameTestHelper h, String machine, int x, int y, int z, Direction facing) {
        BlockPos pos = new BlockPos(x, y, z);
        BlockState s = Content.MACHINES.get(machine).get().defaultBlockState();
        h.setBlock(pos, s.setValue(MachineBlock.FACING, h.getTestRotation().rotate(facing)));
        return node(h, pos);
    }

    static Node node(GameTestHelper h, BlockPos pos) {
        return factory(h).at(h.absolutePos(pos).asLong());
    }

    static int id(GameTestHelper h, Item item) {
        return Content.id(factory(h).catalog, item);
    }

    public static Item ours(String name) {
        return BuiltInRegistries.ITEM.get(Ferroworks.id(name));
    }

    public static int count(GameTestHelper h, Node chest, Item item) {
        Chest c = (Chest) chest;
        int id = id(h, item), sum = 0;
        for (int i = 0; i < c.item.length; i++) if (c.item[i] == id) sum += c.count[i];
        return sum;
    }

    public static void give(GameTestHelper h, Node n, Item item, int count) {
        h.assertTrue(n.accepts(id(h, item)) > 0, n.proto.name() + " does not take " + item);
        n.insert(id(h, item), count);
    }

    /** Ore in the ground becomes plates in a chest: drill, belt, inserter, furnace, inserter, chest. */
    @GameTest(template = ROOM, timeoutTicks = 800)
    public static void drillToPlates(GameTestHelper h) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) h.setBlock(x, 1, z, Content.DEPOSITS.keySet().iterator().next().get());
        give(h, put(h, "burner_drill", 1, 2, 1, Direction.EAST), Items.COAL, 5);
        for (int x = 2; x < 5; x++) put(h, "transport_belt", x, 2, 1, Direction.EAST);
        give(h, put(h, "burner_inserter", 5, 2, 1, Direction.EAST), Items.COAL, 2);
        give(h, put(h, "stone_furnace", 6, 2, 1, Direction.NORTH), Items.COAL, 5);
        give(h, put(h, "burner_inserter", 7, 2, 1, Direction.EAST), Items.COAL, 2);
        Node chest = put(h, "iron_chest", 8, 2, 1, Direction.NORTH);
        h.succeedWhen(() -> h.assertTrue(count(h, chest, ours("iron_plate")) >= 2, "no plates yet"));
    }

    /** Steam power with one-block machines: the engine stands on the boiler, the pump next to it. */
    @GameTest(template = ROOM, timeoutTicks = 400)
    public static void steamRunsAnAssembler(GameTestHelper h) {
        h.setBlock(1, 1, 1, Blocks.WATER);
        put(h, "offshore_pump", 1, 2, 1, Direction.NORTH);
        give(h, put(h, "boiler", 2, 2, 1, Direction.NORTH), Items.COAL, 5);
        put(h, "steam_engine", 2, 3, 1, Direction.NORTH);
        put(h, "small_pole", 3, 2, 2, Direction.NORTH);
        Crafter a = (Crafter) put(h, "assembler", 4, 2, 3, Direction.NORTH);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        give(h, a, ours("iron_plate"), 4);
        h.succeedWhen(() -> h.assertTrue(a.outputCount(0) == 2, "no gears, status " + a.status));
    }

    /** Whoever breaks a machine gets the block and everything that was inside. */
    @GameTest(template = ROOM)
    public static void brokenMachineDropsItsContents(GameTestHelper h) {
        Node chest = put(h, "iron_chest", 2, 2, 2, Direction.NORTH);
        give(h, chest, Items.DIAMOND, 70);
        BlockPos pos = new BlockPos(2, 2, 2);
        h.getLevel().destroyBlock(h.absolutePos(pos), true);
        h.assertTrue(node(h, pos) == null, "the machine is still there");
        h.assertItemEntityCountIs(Items.DIAMOND, pos, 3, 70);
        h.assertItemEntityCountIs(ours("iron_chest"), pos, 3, 1);
        h.succeed();
    }

    @GameTest(template = ROOM)
    public static void screenMovesItemsWithoutLosingAny(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Node chest = put(h, "wooden_chest", 2, 2, 2, Direction.NORTH);
        p.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 1)));
        p.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 40));
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), chest);
        int first = menu.layout.size();
        menu.clicked(first, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(count(h, chest, Items.DIAMOND) == 40 && p.getInventory().getItem(9).isEmpty(), "shift-click into the chest");
        menu.clicked(0, 1, ClickType.PICKUP, p);
        h.assertTrue(count(h, chest, Items.DIAMOND) == 20 && menu.getCarried().getCount() == 20, "right click takes half");
        menu.clicked(3, 0, ClickType.PICKUP, p);
        h.assertTrue(count(h, chest, Items.DIAMOND) == 40 && menu.getCarried().isEmpty(), "put down again");
        menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(count(h, chest, Items.DIAMOND) == 20 && p.getInventory().countItem(Items.DIAMOND) == 20, "shift-click out");
        ItemStack named = new ItemStack(Items.STICK);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Stick"));
        p.getInventory().setItem(9, named);
        menu.clicked(first, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(!p.getInventory().getItem(9).isEmpty(), "items with own data stay with the player");
        h.succeed();
    }

    /** Copies an assembler and an inserter with their settings, turns the copy and pays for it from the inventory. */
    @GameTest(template = ROOM)
    public static void blueprintCopiesBlocksAndSettings(GameTestHelper h) {
        Crafter a = (Crafter) put(h, "assembler", 1, 2, 1, Direction.NORTH);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        give(h, a, ours("iron_plate"), 2);
        ((Inserter) put(h, "inserter", 2, 2, 1, Direction.EAST)).setFilter(id(h, ours("iron_gear")));
        ((Chest) put(h, "iron_chest", 3, 2, 1, Direction.NORTH)).limit = 3;
        Blueprint b = Blueprint.copy(h.getLevel(), factory(h), h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(3, 2, 1)));
        h.assertTrue(b != null && b.blocks().size() == 3, "three blocks are copied");

        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.getInventory().setItem(0, new ItemStack(ours("assembler"), 2));
        p.getInventory().setItem(1, new ItemStack(ours("inserter")));
        BlockPos at = h.absolutePos(new BlockPos(6, 2, 3));
        BlueprintItem.paste(h.getLevel(), p, b.turned(), at);
        // Turned once, what ran along x now runs along z.
        Crafter copy = (Crafter) node(h, new BlockPos(6, 2, 2));
        Inserter arm = (Inserter) node(h, new BlockPos(6, 2, 3));
        h.assertTrue(copy != null && copy.recipe() == a.recipe() && copy.inputCount(0) == 0, "recipe without contents");
        h.assertTrue(arm != null && arm.filter() == id(h, ours("iron_gear")) && arm.dir == Dir.SOUTH, "filter and direction");
        h.assertTrue(node(h, new BlockPos(6, 2, 4)) == null, "there was no chest to place");
        h.assertTrue(p.getInventory().countItem(ours("assembler")) == 1 && p.getInventory().countItem(ours("inserter")) == 0, "paid once");

        p.getInventory().setItem(2, new ItemStack(ours("iron_chest")));
        BlueprintItem.paste(h.getLevel(), p, b.turned(), at);
        h.assertTrue(node(h, new BlockPos(6, 2, 4)) instanceof Chest c && c.limit == 3, "the second click adds the chest");
        h.assertTrue(p.getInventory().countItem(ours("assembler")) == 1, "nothing is paid twice");
        h.succeed();
    }

    /** An empty blueprint on a control block adds what is missing, and the finished cube works as one machine. */
    @GameTest(template = ROOM, timeoutTicks = 200)
    public static void blueprintCompletesAnAssemblyHall(GameTestHelper h) {
        Crafter hall = (Crafter) put(h, "assembly_hall", 3, 3, 1, Direction.NORTH);
        put(h, "assembler", 3, 2, 1, Direction.EAST);
        BlockPos pos = h.absolutePos(new BlockPos(3, 3, 1));
        h.assertTrue(Blueprint.needsPlan(h.getLevel(), pos), "something is missing");
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.getInventory().setItem(0, new ItemStack(ours("steel_casing"), 32));
        p.getInventory().setItem(1, new ItemStack(ours("machine_glass"), 16));
        p.getInventory().setItem(2, new ItemStack(ours("input_block")));
        p.getInventory().setItem(3, new ItemStack(ours("output_block")));
        BlockState control = h.getLevel().getBlockState(pos);
        BlueprintItem.paste(h.getLevel(), p, Blueprint.plan(h.getLevel(), pos), Blueprint.planTarget(h.getLevel(), pos));
        h.assertTrue(p.getInventory().countItem(ours("steel_casing")) < 32 || p.getInventory().countItem(ours("machine_glass")) < 16, "pays for casing or glass");
        h.assertTrue(p.getInventory().countItem(ours("input_block")) <= 1 && p.getInventory().countItem(ours("output_block")) <= 1, "ports are optional for forming");
        h.assertFalse(Blueprint.needsPlan(h.getLevel(), pos), "nothing is missing");
        h.runAfterDelay(1, () -> {
            h.assertTrue(hall.body().complete() && hall.worth() == 18 && hall.speed() == 10800, "forms by itself, speed " + hall.speed() + " fault " + hall.body().fault());
        });
        h.runAfterDelay(2, () -> {
            h.assertTrue(hall.body().complete() && hall.speed() == 10800, "works as one, speed " + hall.speed());
            h.getLevel().destroyBlock(BlockPos.of(hall.body().at(0, 1, 1)), false);
        });
        h.runAfterDelay(5, () -> {
            h.assertFalse(hall.body().complete(), "a missing wall stops the hall");
            h.succeed();
        });
    }

    /** A lab with packs and power works on the chosen technology, and only then can its items be crafted. */
    @GameTest(template = ROOM, timeoutTicks = 400)
    public static void labResearchesAndUnlocksCrafting(GameTestHelper h) {
        Research r = factory(h).research;
        String tech = "ferroworks:electric_mining";
        // The test world keeps its research from one run to the next.
        r.restore(List.of(), Map.of(), List.of());
        CraftingInput grid = CraftingInput.of(3, 3, Stream.of("iron_plate", "circuit", "iron_plate", "iron_gear", "circuit", "iron_gear",
                "iron_plate", "iron_gear", "iron_plate").map(n -> new ItemStack(ours(n))).toList());
        var recipes = h.getLevel().getRecipeManager();
        h.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel()).isEmpty(), "locked at first");
        h.assertTrue(r.enqueue(tech), "can be started");
        h.setBlock(1, 1, 1, Blocks.WATER);
        put(h, "offshore_pump", 1, 2, 1, Direction.NORTH);
        give(h, put(h, "boiler", 2, 2, 1, Direction.NORTH), Items.COAL, 5);
        put(h, "steam_engine", 2, 3, 1, Direction.NORTH);
        put(h, "small_pole", 3, 2, 2, Direction.NORTH);
        give(h, put(h, "lab", 4, 2, 3, Direction.NORTH), ours("red_science"), 2);
        h.succeedWhen(() -> {
            // A unit takes ten seconds; a twentieth of it shows that the lab works.
            h.assertTrue(r.isDone(tech) || r.progress().getOrDefault(tech, 0L) > Research.UNIT / 20, "no progress yet");
            r.finish(tech);
            h.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel()).isPresent(), "unlocked");
        });
    }

    @GameTest(template = ROOM)
    public static void researchSurvivesSavingTheWorld(GameTestHelper h) {
        var server = h.getLevel().getServer();
        ResearchData a = ResearchData.load(server, new CompoundTag());
        a.research.enqueue("ferroworks:logistics");
        a.research.enqueue("ferroworks:steel_processing");
        a.research.advance(12345);
        a.research.finish("ferroworks:automation");
        ResearchData b = ResearchData.load(server, a.save(new CompoundTag(), server.registryAccess()));
        h.assertTrue(b.research.done().equals(a.research.done()) && b.research.queue().equals(a.research.queue())
                && b.research.progress().equals(a.research.progress()) && b.research.remaining() == a.research.remaining(), "same after loading");
        h.assertTrue(b.research.unlocked("ferroworks:assembler") && !b.research.unlocked("ferroworks:splitter"), "same items unlocked");
        h.succeed();
    }

    @GameTest(template = ROOM)
    public static void technologiesFitTogether(GameTestHelper h) {
        Research r = factory(h).research;
        h.assertTrue(r.techs().size() >= 12, "technologies are loaded");
        for (Research.Tech t : r.techs()) {
            for (String before : t.requires()) h.assertTrue(r.tech(before) != null, t.name() + " needs the unknown " + before);
            for (String item : t.unlocks()) {
                h.assertTrue(factory(h).catalog.recipes.values().stream().anyMatch(x -> x.name().equals(item)
                        || Stream.of(x.out()).anyMatch(o -> factory(h).catalog.items.name(o.item()).equals(item))), "nothing makes " + item);
            }
        }
        h.succeed();
    }

    /** The command takes the name of a technology with and without the name of the mod in front. */
    @GameTest(template = ROOM)
    public static void researchCommandTakesShortNames(GameTestHelper h) throws CommandSyntaxException {
        Research r = factory(h).research;
        var commands = h.getLevel().getServer().getCommands().getDispatcher();
        CommandSourceStack from = h.getLevel().getServer().createCommandSourceStack().withSuppressedOutput();
        // Both are finished already when the test runs again in the same world, but the command still says that it knows them.
        for (String name : List.of("automation", "ferroworks:logistics")) h.assertTrue(commands.execute("ferroworks research " + name, from) == 1, "knows " + name);
        h.assertTrue(r.isDone("ferroworks:automation") && r.isDone("ferroworks:logistics"), "both are finished");
        h.assertTrue(commands.execute("ferroworks research nonsense", from) == 0, "does not know this one");
        h.succeed();
    }

    /** Oil from the ground becomes plastic: pumpjack, refinery behind it, a pipe, and a chemical plant with coal. */
    @GameTest(template = ROOM, timeoutTicks = 900)
    public static void seepToPlastic(GameTestHelper h) {
        Factory f = factory(h);
        h.setBlock(1, 1, 2, Content.OIL_SEEP.get());
        put(h, "pumpjack", 1, 2, 2, Direction.NORTH);
        Crafter refinery = (Crafter) put(h, "oil_refinery", 1, 2, 1, Direction.NORTH);
        refinery.setRecipe(f.catalog.recipes.get("ferroworks:oil_processing/basic_oil_processing"), (i, n) -> {});
        put(h, "pipe", 2, 2, 1, Direction.NORTH);
        Crafter plant = (Crafter) put(h, "chemical_plant", 3, 2, 1, Direction.EAST);
        plant.setRecipe(f.catalog.recipes.get("ferroworks:chemistry/plastic"), (i, n) -> {});
        give(h, plant, Items.COAL, 2);
        put(h, "small_pole", 2, 2, 3, Direction.NORTH);
        h.setBlock(5, 1, 4, Blocks.WATER);
        put(h, "offshore_pump", 5, 2, 4, Direction.NORTH);
        give(h, put(h, "boiler", 4, 2, 4, Direction.NORTH), Items.COAL, 5);
        put(h, "steam_engine", 4, 3, 4, Direction.NORTH);
        h.succeedWhen(() -> h.assertTrue(plant.outputCount(0) >= 2, "no plastic, refinery " + refinery.status + ", plant " + plant.status));
    }

    /** The second end of an underground pipe turns to the first by itself. */
    @GameTest(template = ROOM)
    public static void undergroundPipesPairUp(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        // The player walks east and looks that way.
        p.setYRot(Direction.EAST.toYRot());
        ItemStack stack = new ItemStack(ours("underground_pipe"), 2);
        for (int x : new int[] {1, 7}) {
            BlockPos floor = h.absolutePos(new BlockPos(x, 1, 2));
            h.setBlock(x, 1, 2, Blocks.STONE);
            var hit = new BlockHitResult(floor.getCenter().add(0, 0.5, 0), Direction.UP, floor, false);
            stack.useOn(new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack, hit));
        }
        Node a = node(h, new BlockPos(1, 2, 2)), b = node(h, new BlockPos(7, 2, 2));
        h.assertTrue(a != null && b != null, "both are placed");
        h.assertTrue(b.dir == a.dir.opposite(), "they look at each other");
        factory(h).segments();
        h.assertTrue(a.boxes()[0].segment == b.boxes()[0].segment, "they are connected");
        h.succeed();
    }

    /** Recipes for fluids are researched on their own, and a blueprint copies them only when they are known. */
    @GameTest(template = ROOM, batch = "oil")
    public static void blueprintKeepsRefinerySides(GameTestHelper h) {
        factory(h).research.restore(List.of(), Map.of(), List.of());
        Crafter a = (Crafter) put(h, "oil_refinery", 1, 2, 1, Direction.NORTH);
        a.setRecipe(factory(h).catalog.recipes.get("ferroworks:oil_processing/advanced_oil_processing"), (i, n) -> {});
        h.assertFalse(factory(h).unlocked(a.recipe()), "locked at first");
        factory(h).research.finish("ferroworks:advanced_oil");
        put(h, "underground_pipe", 2, 2, 1, Direction.WEST);
        Blueprint b = Blueprint.copy(h.getLevel(), factory(h), h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(2, 2, 1)));
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.getInventory().setItem(0, new ItemStack(ours("oil_refinery")));
        p.getInventory().setItem(1, new ItemStack(ours("underground_pipe")));
        BlueprintItem.paste(h.getLevel(), p, b.turned(), h.absolutePos(new BlockPos(6, 2, 3)));
        List<Node> made = BlockPos.betweenClosedStream(5, 2, 1, 8, 2, 5).map(q -> node(h, q.immutable())).filter(n -> n != null).toList();
        h.assertTrue(made.size() == 2, "both blocks are placed");
        for (Node n : made) {
            if (n instanceof Crafter c) h.assertTrue(c.recipe() == a.recipe() && c.dir == Dir.EAST, "recipe and sides, " + c.dir);
            else h.assertTrue(n.dir == Dir.NORTH, "the pipe is turned too, " + n.dir);
        }
        h.succeed();
    }

    /** A turret kills an enemy and then the nest next to it. */
    @GameTest(template = ROOM, timeoutTicks = 400, batch = "turret")
    public static void turretKillsEnemiesAndNests(GameTestHelper h) {
        BlockPos nest = new BlockPos(8, 2, 4);
        h.setBlock(nest, Content.NEST.get());
        var hive = FactoryLevel.get(h.getLevel()).swarm.hive;
        BlockPos at = h.absolutePos(nest);
        h.assertTrue(hive.nestsIn(Cell.at(at.getX(), at.getZ())).stream().anyMatch(n -> n.x == at.getX() && n.z == at.getZ()), "the nest is known");
        for (int x = 0; x < 9; x++) for (int z = 0; z < 6; z++) h.setBlock(x, 1, z, Blocks.STONE);
        Skitter s = h.spawn(Content.SKITTERS.get(Species.SMALL).get(), new BlockPos(5, 2, 2));
        // The turret may begin with the nest, and until that is gone the enemy would walk out of sight.
        s.setNoAi(true);
        Node turret = put(h, "gun_turret", 1, 2, 2, Direction.EAST);
        give(h, turret, ours("magazine"), 10);
        h.succeedWhen(() -> {
            h.assertFalse(s.isAlive(), "the enemy still lives");
            h.assertBlockNotPresent(Content.NEST.get(), nest);
            h.assertTrue(hive.nestsIn(Cell.at(at.getX(), at.getZ())).stream().noneMatch(n -> n.x == at.getX() && n.z == at.getZ()), "the nest is forgotten");
        });
    }

    /** A group breaks through a closed wall and destroys the furnace behind it. */
    @GameTest(template = ROOM, timeoutTicks = 1200, batch = "attack", skyAccess = true)
    public static void groupBreaksThroughAWall(GameTestHelper h) {
        // Machines of other tests nearby would be attacked too.
        for (Node n : List.copyOf(factory(h).nodes())) h.getLevel().removeBlock(BlockPos.of(n.pos), false);
        for (int x = 0; x < 10; x++) for (int z = 0; z < 6; z++) h.setBlock(x, 1, z, Blocks.STONE);
        for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) put(h, x == 2 && z == 2 ? "stone_furnace" : "wall", x, 2, z, Direction.NORTH);
        BlockPos furnace = h.absolutePos(new BlockPos(2, 2, 2)), from = h.absolutePos(new BlockPos(8, 2, 3));
        // Attacks only come while a player is around. One without a connection is enough.
        var player = FakePlayerFactory.getMinecraft(h.getLevel());
        h.getLevel().players().add(player);
        player.moveTo(furnace.getX(), furnace.getY() + 5, furnace.getZ());
        var swarm = FactoryLevel.get(h.getLevel()).swarm;
        long target = Cell.at(furnace.getX(), furnace.getZ());
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) h.getLevel().setChunkForced(Cell.x(target) * 2 + x, Cell.z(target) * 2 + z, true);
        Hive.Group[] group = {null};
        int[] most = {0};
        h.succeedWhen(() -> {
            // A group that finds no way at once gives up. Nests would send the next one.
            if (!swarm.hive.groups().contains(group[0])) group[0] = swarm.hive.muster(from.getX(), from.getZ(), target, Species.SMALL, 8);
            most[0] = Math.max(most[0], group[0].out[0]);
            h.assertTrue(node(h, new BlockPos(2, 2, 2)) == null, "the furnace still stands, " + most[0] + " came");
            h.assertTrue(most[0] == 8, "all of them came: " + most[0]);
            swarm.hive.disband(group[0]);
            h.killAllEntitiesOfClass(Skitter.class);
            h.getLevel().players().remove(player);
        });
    }

    @GameTest(template = ROOM)
    public static void repairKitRepairs(GameTestHelper h) {
        Node wall = put(h, "wall", 2, 2, 2, Direction.NORTH);
        FactoryLevel l = FactoryLevel.get(h.getLevel());
        h.assertFalse(l.hurt(wall, 150), "still stands");
        h.assertTrue(l.repair(h.absolutePos(new BlockPos(2, 2, 2)), 100) && wall.damage == 50, "repaired a part");
        h.assertTrue(l.hurt(wall, 300) && node(h, new BlockPos(2, 2, 2)) == null, "destroyed");
        h.succeed();
    }

    @GameTest(template = ROOM)
    public static void allRecipesAreLoaded(GameTestHelper h) {
        var recipes = factory(h).catalog.recipes;
        h.assertTrue(recipes.containsKey("ferroworks:alloying/bronze_plate"), "bronze is missing");
        boolean tin = BuiltInRegistries.ITEM.getTag(ItemTags.create(ResourceLocation.parse("c:ingots/tin"))).isPresent();
        h.assertTrue(recipes.containsKey("ferroworks:crafting/tin_plate_from_ingot") == tin, "a recipe for ingots only when another mod has them");
        h.assertTrue(factory(h).catalog.fuel(id(h, Items.COAL)) == 4_000_000, "coal holds 4 MJ");
        h.assertTrue(factory(h).catalog.fuel(id(h, ours("solid_fuel"))) == 12_000_000, "solid fuel holds 12 MJ");
        h.assertTrue(factory(h).catalog.fuel(id(h, ours("rocket_fuel"))) == 100_000_000, "rocket fuel holds 100 MJ");
        h.assertTrue(recipes.get("ferroworks:oil_processing/advanced_oil_processing").fluidOut().length == 3, "three fluids come out");
        h.succeed();
    }

    private FactoryTests() {}

    /** Clicks set a splitter, and a blueprint copies what was set. */
    @GameTest(template = ROOM)
    public static void splitterKeepsItsSettings(GameTestHelper h) {
        BeltNode a = (BeltNode) put(h, "splitter", 1, 2, 1, Direction.SOUTH), b = (BeltNode) put(h, "splitter", 2, 2, 1, Direction.SOUTH);
        FactoryLevel f = FactoryLevel.get(h.getLevel());
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        f.setFilter(p, BlockPos.of(a.pos), new ItemStack(Items.COAL));
        f.setFilter(p, BlockPos.of(b.pos), new ItemStack(Items.DIRT));
        h.assertTrue(a.filter() == 0 && b.filter() == id(h, Items.DIRT), "only one half has a filter");
        // Machines count when they are in the other hand.
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ours("inserter")));
        f.use(p, BlockPos.of(b.pos));
        h.assertTrue(b.filter() == id(h, ours("inserter")) && b.belt.first() == 0, "the item of the other hand is the filter");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        f.use(p, BlockPos.of(b.pos));
        for (int i = 0; i < 6; i++) f.use(p, BlockPos.of(a.pos));
        h.assertTrue(b.belt.first() == Belt.FIRST_OUT && a.belt.first() == Belt.FIRST_IN, "an empty hand goes through the four ways");
        Blueprint copy = Blueprint.copy(h.getLevel(), factory(h), BlockPos.of(a.pos), BlockPos.of(b.pos));
        BlueprintItem.paste(h.getLevel(), p, copy, BlockPos.of(a.pos).above(2));
        List<BeltNode> made = factory(h).nodes().stream().filter(n -> n instanceof BeltNode s && Pos.y(n.pos) == Pos.y(a.pos) + 2 && s.isSplitter()
                && Math.abs(Pos.x(n.pos) - Pos.x(a.pos)) < 6 && Math.abs(Pos.z(n.pos) - Pos.z(a.pos)) < 6).map(n -> (BeltNode) n).toList();
        h.assertTrue(made.size() == 2, "the copy has two halves, not " + made.size());
        for (BeltNode n : made) {
            BeltNode like = n.filter() != 0 ? b : a;
            h.assertTrue(n.filter() == like.filter() && n.belt.first() == like.belt.first(), "the copy is set like the original");
        }
        h.succeed();
    }

    /** The game rules for new land change how much ore, oil and how many patches there are. */
    @GameTest(template = ROOM)
    public static void worldRulesShapeTheLand(GameTestHelper h) {
        GameRules rules = h.getLevel().getGameRules();
        int[] normal = survey(h);
        try {
            set(h, WorldRules.ORE_FREQUENCY, 200);
            int[] many = survey(h);
            near(h, normal[0] * 2, many[0], "twice as many patches cover twice the ground");
            set(h, WorldRules.ORE_FREQUENCY, 100);
            set(h, WorldRules.ORE_SIZE, 300);
            near(h, normal[0] * 3, survey(h)[0], "patches of three times the size cover three times the ground");
            set(h, WorldRules.ORE_SIZE, 100);
            set(h, WorldRules.ORE_RICHNESS, 50);
            set(h, WorldRules.OIL_RICHNESS, 200);
            int[] poor = survey(h);
            h.assertTrue(poor[0] == normal[0] && Math.abs(poor[1] * 2 - normal[1]) <= normal[0] * 2, "half the ore in the same places");
            near(h, normal[2] * 2, poor[2], "twice the oil");
            set(h, WorldRules.ORE_FREQUENCY, -5);
            survey(h);
        } finally {
            for (var r : WorldRules.ALL) set(h, r, WorldRules.Preset.NORMAL.get(r));
        }
        h.assertTrue(WorldRules.Preset.of(rules) == WorldRules.Preset.NORMAL && Arrays.equals(normal, survey(h)), "all is as before");
        h.succeed();
    }

    private static void set(GameTestHelper h, GameRules.Key<GameRules.IntegerValue> rule, int value) {
        h.getLevel().getGameRules().getRule(rule).set(value, h.getLevel().getServer());
    }

    private static void near(GameTestHelper h, double expected, double found, String what) {
        h.assertTrue(Math.abs(found - expected) < 0.15 * expected, what + ": " + found + " instead of " + expected);
    }

    /** Columns with ore among many, the ore in them, and the yield of a seep. */
    private static int[] survey(GameTestHelper h) {
        DepositMap map = DepositMap.of(h.getLevel());
        int columns = 0, ore = 0;
        for (int x = -4000; x < 4000; x += 16) {
            for (int z = -4000; z < 4000; z += 16) {
                if (map.block(x, z) == null) continue;
                columns++;
                ore += map.amount(new BlockPos(x, 0, z));
            }
        }
        return new int[]{columns, ore, map.oil.yield(BlockPos.ZERO)};
    }
}
