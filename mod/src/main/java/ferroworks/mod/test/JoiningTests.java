package ferroworks.mod.test;

import ferroworks.core.Shape;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Drill;
import ferroworks.core.node.Lab;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.node.Port;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Reason;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

import static ferroworks.mod.test.BigTests.body;
import static ferroworks.mod.test.BigTests.build;
import static ferroworks.mod.test.BigTests.fill;
import static ferroworks.mod.test.BigTests.join;
import static ferroworks.mod.test.BigTests.pipe;
import static ferroworks.mod.test.BigTests.port;
import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.count;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.node;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** The wrench that makes one machine out of several blocks, five joined furnaces, and cubes with one core. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class JoiningTests {
    private static final String HALL = "large";

    private JoiningTests() {}

    /** What the player reads. */
    private static String key(Component c) {
        return c.getContents() instanceof TranslatableContents t ? t.getKey().replace("message.ferroworks.", "") : c.getString();
    }

    private static String click(GameTestHelper h, Node n) {
        return key(FactoryLevel.get(h.getLevel()).join(BlockPos.of(n.pos)));
    }

    private static Reason reason(GameTestHelper h, Node n) {
        return Reason.of(factory(h), n).why();
    }

    /** A 2 x 2 x 2 furnace bank behind its control block, with casing and two ports. */
    private static Crafter furnaces(GameTestHelper h, String casing) {
        Crafter c = (Crafter) put(h, "furnace_bank", 4, 2, 3, Direction.NORTH);
        Body b = c.body();
        Shape.Size size = b.size();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    if (b.shape.cell(size, x, y, z) == Shape.Cell.CONTROL) continue;
                    String block = casing;
                    if (x == 0 && y == 0 && z == 0) block = "input_block";
                    if (x == 0 && y == 1 && z == 1) block = "output_block";
                    BlockPos at = BlockPos.of(b.at(x, y, z)).subtract(h.absolutePos(BlockPos.ZERO));
                    put(h, block, at.getX(), at.getY(), at.getZ(), Direction.NORTH);
                }
            }
        }
        factory(h).nets();
        return c;
    }

    /** Five furnaces do nothing together until somebody joins them, and then one belt feeds all of them. */
    @GameTest(template = ROOM, timeoutTicks = 500)
    public static void wrenchJoinsFiveFurnaces(GameTestHelper h) {
        Crafter c = furnaces(h, "firebrick_casing");
        // Ports beside the inserters: input above the left front, output behind the left bottom.
        h.getLevel().destroyBlock(h.absolutePos(new BlockPos(3, 3, 3)), false);
        h.getLevel().destroyBlock(h.absolutePos(new BlockPos(3, 2, 4)), false);
        put(h, "input_block", 3, 3, 3, Direction.NORTH);
        put(h, "output_block", 3, 2, 4, Direction.NORTH);
        factory(h).nets();
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Node chest = put(h, "iron_chest", 1, 3, 3, Direction.NORTH), to = put(h, "iron_chest", 1, 2, 4, Direction.NORTH);
        give(h, chest, Items.RAW_IRON, 40);
        give(h, chest, Items.COAL, 10);
        for (Node arm : new Node[] {put(h, "burner_inserter", 2, 3, 3, Direction.EAST), put(h, "burner_inserter", 2, 2, 4, Direction.WEST)}) give(h, arm, Items.COAL, 2);
        h.runAfterDelay(20, () -> {
            h.assertTrue(body(c).complete() && body(c).units() == 5 && c.speed() == 5000, "forms by itself as five, speed " + c.speed() + " fault " + body(c).fault() + " at " + BlockPos.of(body(c).faultAt()) + " cell " + body(c).faultCell() + " dir " + c.dir + " block " + h.getLevel().getBlockState(BlockPos.of(body(c).faultAt())));
            h.assertTrue(click(h, c).equals("big.join.already"), "says so");
        });
        h.succeedWhen(() -> {
            h.assertTrue(count(h, to, ours("iron_plate")) >= 10, "no plates, status " + c.status);
            h.assertTrue(body(c).complete(), "still formed");
        });
    }

    /** A click tells what is still missing. */
    @GameTest(template = ROOM)
    public static void wrenchSaysWhatIsMissing(GameTestHelper h) {
        Crafter c = furnaces(h, "firebrick_casing");
        String was = click(h, c);
        h.assertTrue(was.equals("big.join.already"), "formed, not " + was);
        Body b = body(c);
        long gap = b.at(0, 1, 0);
        h.getLevel().destroyBlock(BlockPos.of(gap), false);
        factory(h).nets();
        h.assertTrue(click(h, c).startsWith("big.missing"), "missing casing, not " + click(h, c));
        h.assertFalse(b.gaps(factory(h)).isEmpty(), "hologram has a gap");
        BlockPos rel = BlockPos.of(gap).subtract(h.absolutePos(BlockPos.ZERO));
        put(h, "iron_chest", rel.getX(), rel.getY(), rel.getZ(), Direction.NORTH);
        factory(h).nets();
        h.assertTrue(click(h, c).startsWith("big.wrong"), "wrong block, not " + click(h, c));
        h.getLevel().destroyBlock(BlockPos.of(gap), false);
        put(h, "firebrick_casing", rel.getX(), rel.getY(), rel.getZ(), Direction.NORTH);
        factory(h).nets();
        h.assertTrue(body(c).complete(), "goes on by itself after a repair");
        h.assertTrue(click(h, put(h, "stone_furnace", 8, 2, 1, Direction.NORTH)).equals("big.join.none"), "nothing to join there");
        h.succeed();
    }

    /** An empty blueprint adds the rest of the eight blocks. */
    @GameTest(template = ROOM)
    public static void blueprintAddsFurnaces(GameTestHelper h) {
        Crafter c = (Crafter) put(h, "furnace_bank", 4, 2, 2, Direction.NORTH);
        BlockPos pos = BlockPos.of(c.pos);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.getInventory().setItem(0, new ItemStack(ours("firebrick_casing"), 9));
        p.getInventory().setItem(1, new ItemStack(ours("input_block")));
        p.getInventory().setItem(2, new ItemStack(ours("output_block")));
        BlueprintItem.paste(h.getLevel(), p, Blueprint.plan(h.getLevel(), pos), Blueprint.planTarget(h.getLevel(), pos));
        factory(h).nets();
        h.assertFalse(Blueprint.needsPlan(h.getLevel(), pos), "nothing is missing");
        factory(h).nets();
        h.assertTrue(body(c).complete(), "blueprint build forms by itself, not " + body(c).fault());
        h.succeed();
    }

    /** One furnace after the other is replaced. In between the machine waits. */
    @GameTest(template = ROOM)
    public static void furnacesAreReplacedInPlace(GameTestHelper h) {
        Crafter c = furnaces(h, "firebrick_casing");
        click(h, c);
        give(h, c, Items.RAW_IRON, 20);
        FactoryLevel home = FactoryLevel.get(h.getLevel());
        Body b = body(c);
        Shape.Size size = b.size();
        for (int y = 0; y < size.height(); y++) for (int z = 0; z < size.depth(); z++) for (int x = 0; x < size.width(); x++) {
            Node old = factory(h).at(b.at(x, y, z));
            if (old == null || old == c || old instanceof Port) continue;
            home.replace(old, (MachineBlock) Content.MACHINES.get("steel_casing").get(), (item, count) -> {});
        }
        factory(h).nets();
        h.assertTrue(b.complete() && b.steel(), "steel casing keeps the bank formed");
        h.assertTrue(c.speed() == 10_000 && c.inputCount(0) == 20, "goes on faster, with all that was inside: " + c.speed() + ", " + c.inputCount(0));
        h.succeed();
    }

    /** Two machines side by side are copied and turned. Both copies work at once, and each one has its own furnaces. */
    @GameTest(template = HALL)
    public static void copiesAreJoinedAlready(GameTestHelper h) {
        for (int i = 0; i < 2; i++) {
            Crafter c = (Crafter) put(h, "furnace_bank", 3 + 2 * i, 2, 2, Direction.NORTH);
            Body body = c.body();
            Shape.Size size = body.size();
            for (int y = 0; y < size.height(); y++) for (int z = 0; z < size.depth(); z++) for (int x = 0; x < size.width(); x++) {
                if (body.shape.cell(size, x, y, z) == Shape.Cell.CONTROL) continue;
                String block = x == 0 && y == 0 && z == 0 ? "input_block" : x == 0 && y == 1 && z == 1 ? "output_block" : "firebrick_casing";
                BlockPos at = BlockPos.of(body.at(x, y, z)).subtract(h.absolutePos(BlockPos.ZERO));
                put(h, block, at.getX(), at.getY(), at.getZ(), Direction.NORTH);
            }
            factory(h).nets();
            h.assertTrue(body.complete(), "machine " + i + ": " + body.fault());
        }
        Blueprint b = Blueprint.copy(h.getLevel(), factory(h), h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(5, 3, 3)));
        h.assertTrue(b != null && b.blocks().size() == 16, "16 blocks");
        Player p = h.makeMockPlayer(GameType.CREATIVE);
        for (int turns = 0; turns < 4; turns++, b = b.turned()) {
            BlockPos at = h.absolutePos(new BlockPos(3 + 6 * (turns % 2), 2, 7 + 5 * (turns / 2)));
            BlueprintItem.paste(h.getLevel(), p, b, at);
            factory(h).nets();
            int whole = 0;
            for (Blueprint.Entry e : b.blocks()) {
                if (factory(h).at(b.origin(at).offset(b.turnedOffset(e.offset())).asLong()) instanceof Big g && g.body() != null && g.body().complete()) whole++;
            }
            h.assertTrue(whole == 2, whole + " of 2 copies work after " + turns + " turns");
        }
        h.succeed();
    }

    /** Each control block of a cube gets its walls and its core from the blueprint, and is worth four machines. */
    @GameTest(template = HALL)
    public static void cubesAreCompletedByTheBlueprint(GameTestHelper h) {
        Map<String, String> cores = Map.of("large_electric_furnace", "heating_core", "large_electric_drill", "drill_head", "large_lab", "research_lens", "large_pumpjack", "pump_plunger",
                "large_chemical_plant", "stirrer", "large_centrifuge", "centrifuge_rotor", "large_boiler", "firebox", "large_heat_exchanger", "tube_bundle", "large_steam_engine", "crankshaft");
        int i = 0;
        for (var e : cores.entrySet()) {
            Node c = put(h, e.getKey(), 2 + 4 * (i % 3), 1 + 4 * (i / 9), 1 + 4 * (i / 3 % 3), Direction.NORTH);
            boolean engine = e.getKey().equals("large_steam_engine");
            // The long one needs more room than the grid has.
            if (engine) {
                h.setBlock(2 + 4 * (i % 3), 1, 1 + 4 * (i / 3 % 3), Blocks.AIR);
                c = put(h, e.getKey(), 12, 6, 4, Direction.NORTH);
            }
            h.assertTrue(Blueprint.needed(h.getLevel(), BlockPos.of(c.pos)).get(ours(e.getValue())) == (engine ? 3 : 1), e.getKey() + " needs its core");
            build(h, c);
            h.assertTrue(body(c).units() == (engine ? 8 : 4), e.getKey() + " is worth " + body(c).units());
            h.assertTrue(!(c instanceof Machine m) || !m.needsElectricity() || m.watts() > 0, e.getKey() + " uses power");
            i++;
        }
        h.succeed();
    }

    /** The drill looks for ore under its middle and puts it onto a belt on the ground. */
    @GameTest(template = HALL, timeoutTicks = 400)
    public static void largeDrillFillsABelt(GameTestHelper h) {
        Block iron = Content.DEPOSITS.keySet().iterator().next().get();
        for (int x = 3; x < 12; x++) for (int z = 3; z < 12; z++) h.setBlock(x, 1, z, iron);
        Drill d = (Drill) put(h, "large_electric_drill", 7, 2, 6, Direction.NORTH);
        build(h, d);
        Port out = port(h, d, true, 0);
        BlockPos front = BlockPos.of(out.pos).relative(Direction.fromDelta(body(d).outward(out.pos).dx, 0, body(d).outward(out.pos).dz)).subtract(h.absolutePos(BlockPos.ZERO));
        for (int i = 0; i < 3; i++) put(h, "transport_belt", front.getX(), front.getY() - 1, front.getZ() + i, Direction.SOUTH);
        Node chest = put(h, "iron_chest", front.getX() + 1, front.getY() - 1, front.getZ() + 3, Direction.NORTH);
        give(h, put(h, "burner_inserter", front.getX(), front.getY() - 1, front.getZ() + 3, Direction.EAST), Items.COAL, 2);
        IEnergyStorage wall = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(d.pos), Direction.NORTH);
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
        h.succeedWhen(() -> h.assertTrue(count(h, chest, Items.RAW_IRON) >= 5 || d.status == Node.Status.WORKING && factory(h).belts.itemCount() > 8, "no ore, status " + d.status));
    }

    /** Packs go in at one block for four labs. */
    @GameTest(template = HALL, timeoutTicks = 300)
    public static void largeLabTakesPacks(GameTestHelper h) {
        Lab lab = (Lab) put(h, "large_lab", 6, 1, 2, Direction.NORTH);
        build(h, lab);
        Port in = port(h, lab, false, 0);
        int red = id(h, ours("red_science"));
        h.assertTrue(in.accepts(red) > 0 && in.accepts(id(h, Items.DIRT)) == 0, "only packs");
        h.succeed();
    }

    /** Three fluids at once, each through a block of its own. */
    @GameTest(template = HALL, timeoutTicks = 300)
    public static void largeChemicalPlantCracksOil(GameTestHelper h) {
        Crafter c = (Crafter) put(h, "large_chemical_plant", 6, 1, 2, Direction.NORTH);
        build(h, c);
        c.setRecipe(factory(h).catalog.recipes.get("ferroworks:chemistry/heavy_oil_cracking"), (i, n) -> {});
        factory(h).segments();
        h.assertTrue(fill(pipe(h, c, port(h, c, false, 0)), "water", 4000) + fill(pipe(h, c, port(h, c, false, 0)), "heavy_oil", 4000) == 4000, "one block takes one of the two");
        h.assertTrue(fill(pipe(h, c, port(h, c, false, 1)), "water", 4000) + fill(pipe(h, c, port(h, c, false, 1)), "heavy_oil", 4000) == 4000, "the other one takes the other");
        IEnergyStorage wall = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(c.pos), Direction.NORTH);
        h.onEachTick(() -> wall.receiveEnergy(100_000, false));
        var out = pipe(h, c, port(h, c, true, 0));
        h.succeedWhen(() -> h.assertTrue(out.getFluidInTank(0).getAmount() >= 240, "no light oil, status " + c.status));
    }

    /** Water and coal in, power out: a large boiler and a large engine. */
    @GameTest(template = HALL, timeoutTicks = 400)
    public static void largeBoilerAndEngine(GameTestHelper h) {
        Node boiler = put(h, "large_boiler", 3, 1, 1, Direction.NORTH), engine = put(h, "large_steam_engine", 10, 1, 1, Direction.NORTH);
        build(h, boiler);
        Player p = build(h, engine);
        Port in = port(h, boiler, false, 0);
        for (Port port : body(boiler).ports()) if (!port.gives() && port.accepts(id(h, Items.COAL)) > 0) in = port;
        in.insert(id(h, Items.COAL), 20);
        for (Port port : body(boiler).ports()) if (!port.gives()) fill(pipe(h, boiler, port), "water", 1000);
        h.assertTrue(fill(pipe(h, engine, port(h, engine, false, 0)), "steam", 1000) > 0, "takes steam");
        var steam = pipe(h, boiler, port(h, boiler, true, 0));
        Crafter user = (Crafter) put(h, "assembler", 7, 1, 1, Direction.NORTH);
        put(h, "small_pole", 7, 1, 2, Direction.NORTH);
        user.setRecipe(factory(h).catalog.recipes.get("ferroworks:crafting/iron_gear"), (i, n) -> {});
        give(h, user, ours("iron_plate"), 4);
        for (Node n : new Node[] {boiler, engine}) {
            NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), n);
            h.assertTrue(menu.data.get(NodeMenu.UNITS) == (n == boiler ? 4 : 8), "the window knows the size");
        }
        h.succeedWhen(() -> {
            h.assertTrue(steam.getFluidInTank(0).getAmount() > 200, "no steam, status " + boiler.status);
            h.assertTrue(user.outputCount(0) == 2, "no power, engine " + engine.status + ", assembler " + user.status);
        });
    }

    /** Whatever joined furnaces need can be made with the first belts, before any research. */
    @GameTest(template = ROOM)
    public static void joiningNeedsNoResearch(GameTestHelper h) {
        var research = factory(h).research;
        for (String item : List.of("joining_wrench", "furnace_bank", "kiln_bank", "input_block", "output_block")) {
            h.assertTrue(research.needed("ferroworks:" + item) == null && research.techs().stream().noneMatch(t -> t.unlocks().contains("ferroworks:" + item)), item + " needs no research");
        }
        ItemStack plate = new ItemStack(ours("iron_plate")), gear = new ItemStack(ours("iron_gear")), none = ItemStack.EMPTY;
        CraftingInput grid = CraftingInput.of(3, 2, List.of(plate, gear, plate, none, new ItemStack(ours("iron_chest")), none));
        var made = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, h.getLevel());
        h.assertTrue(made.isPresent() && made.get().value().assemble(grid, h.getLevel().registryAccess()).is(ours("input_block")), "an input block out of iron");
        h.succeed();
    }

    /** Every message about joining has words. */
    @GameTest(template = ROOM)
    public static void messagesAreComplete(GameTestHelper h) {
        Language words = Language.getInstance();
        for (var b : Content.MACHINES.values()) {
            var proto = ((MachineBlock) b.get()).proto;
            if (proto.shape() == null) continue;
            h.assertTrue(words.has(((TranslatableContents) Bodies.worth(proto, 4).getContents()).getKey()), "worth of " + proto.name());
            for (Body.Fault fault : Body.Fault.values()) {
                if (fault == Body.Fault.NONE || fault == Body.Fault.EMPTY && (proto.shape().isFixed() || proto.shape() == Shape.TANK)) continue;
                boolean joined = proto.shape() == Shape.JOINED;
                if (!joined && List.of(Body.Fault.NO_INPUT, Body.Fault.NO_OUTPUT, Body.Fault.PORTS, Body.Fault.MIXED).contains(fault)) continue;
                for (var cell : Shape.Cell.values()) {
                    if (cell == Shape.Cell.OUTSIDE || joined != (cell == Shape.Cell.MEMBER)) continue;
                    for (int n = 1; n < 3; n++) {
                        TranslatableContents t = (TranslatableContents) Bodies.fault(proto, 0, fault, cell, n, n).getContents();
                        h.assertTrue(words.has(t.getKey()), "no words for " + t.getKey());
                        for (Object o : t.getArgs()) if (o instanceof Component c && c.getContents() instanceof TranslatableContents in) h.assertTrue(words.has(in.getKey()), "no words for " + in.getKey());
                    }
                }
            }
        }
        h.succeed();
    }
}
