package ferroworks.mod.test;

import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.gear.Gear;
import ferroworks.core.node.Body;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.net.Packets;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.List;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.node;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Machines that are a single item but take up many blocks, and gear wheels. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class GiantTests {
    private static final String HALL = "large";

    private GiantTests() {}

    /** A player with this in the hand who looks to the south of the test. */
    private static Player holding(GameTestHelper h, String item, int count) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setYRot(h.getTestRotation().rotate(Direction.SOUTH).toYRot());
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ours(item), count));
        return p;
    }

    private static boolean click(GameTestHelper h, Player p, int x, int y, int z, Direction side) {
        BlockPos pos = h.absolutePos(new BlockPos(x, y, z));
        Direction to = h.getTestRotation().rotate(side);
        Vec3 at = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(to.getNormal()).scale(0.5));
        ItemStack stack = p.getMainHandItem();
        return stack.useOn(new UseOnContext(h.getLevel(), p, InteractionHand.MAIN_HAND, stack, new BlockHitResult(at, to, pos, false))).consumesAction();
    }

    /** The control block is above a seep at 7, 1, 2, and the machine reaches to the south from there. */
    private static Pumpjack giant(GameTestHelper h) {
        h.setBlock(7, 1, 2, Content.OIL_SEEP.get());
        Player p = holding(h, "giant_pumpjack", 1);
        h.assertTrue(click(h, p, 7, 1, 2, Direction.UP), "it can be placed");
        h.assertTrue(p.getMainHandItem().isEmpty(), "it is a single item");
        factory(h).nets();
        return (Pumpjack) node(h, new BlockPos(7, 2, 2));
    }

    private static int machines(GameTestHelper h) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(0, 1, 0, 14, 10, 14)) {
            boolean block = h.getBlockState(p).getBlock() instanceof MachineBlock;
            h.assertTrue(block == (node(h, p) != null), "blocks and machines are the same at " + p);
            if (block) n++;
        }
        return n;
    }

    private static int dropped(GameTestHelper h, String item) {
        AABB room = AABB.encapsulatingFullBlocks(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(14, 11, 14)));
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, room, e -> e.getItem().is(ours(item))).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    /** One click puts down all of it, it needs no wrench, and with power it pumps like eight small ones. */
    @GameTest(template = HALL, batch = "giant_pumps", timeoutTicks = 400)
    public static void giantPumps(GameTestHelper h) {
        Pumpjack p = giant(h);
        Body b = p.body();
        h.assertTrue(b.complete(), "complete at once, but " + b.fault());
        h.assertTrue(machines(h) == 1 + b.brought().size(), "all of its blocks are there");
        h.assertTrue(node(h, new BlockPos(7, 6, 6)) != null && node(h, new BlockPos(6, 2, 2)) != null, "the mast and an outlet stand where they should");
        h.setBlock(5, 2, 2, Content.MACHINES.get("storage_tank").get());
        h.onEachTick(() -> factory(h).feed(p, Math.max(0, p.demand - p.intake())));
        h.succeedWhen(() -> {
            h.assertTrue(p.status == Node.Status.WORKING, "status " + p.status);
            h.assertTrue(node(h, new BlockPos(5, 2, 2)).boxes()[0].segment.amount > 2_000, "oil in the tank: " + node(h, new BlockPos(5, 2, 2)).boxes()[0].segment.amount);
        });
    }

    /** Any of its blocks takes all the others with it, and there is one item for all of them. */
    @GameTest(template = HALL, batch = "giant_breaks")
    public static void anyBlockTakesTheWholeGiant(GameTestHelper h) {
        for (BlockPos broken : List.of(new BlockPos(7, 4, 6), new BlockPos(8, 2, 10), new BlockPos(6, 2, 2), new BlockPos(7, 2, 2))) {
            giant(h);
            h.getLevel().destroyBlock(h.absolutePos(broken), true);
            h.assertTrue(machines(h) == 0, "something is left after breaking " + broken);
            h.assertTrue(dropped(h, "giant_pumpjack") == 1, "one item, not " + dropped(h, "giant_pumpjack"));
            h.killAllEntitiesOfClass(ItemEntity.class);
        }
        // Enemies leave nothing.
        Pumpjack p = giant(h);
        Node mast = node(h, new BlockPos(7, 4, 6));
        h.assertFalse(FactoryLevel.get(h.getLevel()).hurt(mast, 1000), "still stands");
        h.assertTrue(p.damage == 1000 && mast.damage == 0, "all blocks share their health");
        h.assertTrue(FactoryLevel.get(h.getLevel()).hurt(node(h, new BlockPos(8, 2, 9)), 300), "destroyed");
        h.assertTrue(machines(h) == 0 && dropped(h, "giant_pumpjack") == 0, "all of it is gone");
        h.succeed();
    }

    /** It is not placed without oil or room, and whatever was in the way stays. */
    @GameTest(template = HALL, batch = "giant_blocked")
    public static void giantNeedsOilAndRoom(GameTestHelper h) {
        Player p = holding(h, "giant_pumpjack", 1);
        h.setBlock(7, 1, 2, Blocks.STONE);
        h.assertFalse(click(h, p, 7, 1, 2, Direction.UP), "no oil");
        h.setBlock(7, 1, 2, Content.OIL_SEEP.get());
        // On the ground, and where the beam moves.
        for (BlockPos wrong : List.of(new BlockPos(8, 2, 10), new BlockPos(7, 7, 4))) {
            h.setBlock(wrong, Blocks.GLASS);
            h.assertFalse(click(h, p, 7, 1, 2, Direction.UP), "no room at " + wrong);
            h.assertTrue(machines(h) == 0 && p.getMainHandItem().getCount() == 1, "nothing is placed");
            h.assertBlockPresent(Blocks.GLASS, wrong);
            h.setBlock(wrong, Blocks.AIR);
        }
        h.assertTrue(click(h, p, 7, 1, 2, Direction.UP), "now there is room");
        h.succeed();
    }

    /** It does not turn, its blocks do not work on their own, and a blueprint copies it as one block. */
    @GameTest(template = HALL, batch = "giant_copy")
    public static void giantStaysInOnePiece(GameTestHelper h) {
        Pumpjack p = giant(h);
        int all = machines(h);
        BlockPos pos = BlockPos.of(p.pos), mast = h.absolutePos(new BlockPos(7, 4, 6));
        for (BlockPos at : List.of(pos, mast)) {
            BlockState s = h.getLevel().getBlockState(at);
            h.getLevel().setBlockAndUpdate(at, s.cycle(MachineBlock.FACING));
            h.assertTrue(h.getLevel().getBlockState(at) == s, "turns back");
        }
        h.assertTrue(machines(h) == all && p.body().complete(), "nothing has changed");
        Blueprint b = Blueprint.copy(h.getLevel(), factory(h), h.absolutePos(new BlockPos(6, 2, 2)), h.absolutePos(new BlockPos(8, 8, 10)));
        h.assertTrue(b.blocks().size() == 1, "a single block, not " + b.blocks().size());
        BlockState outlet = h.getLevel().getBlockState(h.absolutePos(new BlockPos(6, 2, 2)));
        h.getLevel().destroyBlock(pos, false);
        h.assertTrue(machines(h) == 0, "all of it is gone");
        h.getLevel().setBlock(mast, outlet, Block.UPDATE_ALL);
        h.assertTrue(machines(h) == 0, "a block without its machine goes away");
        BlockPos there = b.origin(pos).offset(b.blocks().get(0).offset());
        BlueprintItem.paste(h.getLevel(), holding(h, "giant_pumpjack", 1), b, pos.offset(pos.subtract(there)));
        h.assertTrue(machines(h) == all && ((Pumpjack) node(h, new BlockPos(7, 2, 2))).body() != null, "built again, " + machines(h) + " blocks");
        h.succeed();
    }

    // ---- Gears ----

    private static Gear gear(GameTestHelper h, int x, int y, int z) {
        factory(h).trains();
        return node(h, new BlockPos(x, y, z)) instanceof Gear g ? g : null;
    }

    /** Held against the side of another wheel, a wheel goes where their teeth meet. */
    @GameTest(template = HALL, batch = "gears")
    public static void wheelsGoWhereTheirTeethMeet(GameTestHelper h) {
        h.setBlock(3, 5, 7, Blocks.STONE);
        h.assertTrue(click(h, holding(h, "axle", 1), 3, 5, 7, Direction.NORTH), "an axle on a wall");
        h.assertTrue(click(h, holding(h, "gear_wheel", 1), 3, 5, 6, Direction.NORTH), "a wheel on the axle");
        Gear first = gear(h, 3, 5, 5), axle = gear(h, 3, 5, 6);
        h.assertTrue(first != null && first.axis() == axle.axis() && first.train() == axle.train(), "they turn together");
        h.assertTrue(click(h, holding(h, "giant_gear_wheel", 1), 3, 5, 5, Direction.EAST), "the next wheel");
        Gear second = gear(h, 7, 5, 5);
        h.assertTrue(second != null && second.train() == first.train(), "four blocks further");
        h.assertTrue(Math.abs(second.ratio() / first.ratio() + 0.6) < 1e-9, "slower and the other way round, " + second.ratio() / first.ratio());
        // Wheels do not cut into each other, but axles go anywhere.
        h.setBlock(5, 5, 6, Blocks.STONE);
        Player p = holding(h, "small_gear_wheel", 1);
        h.assertFalse(click(h, p, 5, 5, 6, Direction.NORTH), "no room between the two");
        h.assertTrue(p.getMainHandItem().getCount() == 1 && gear(h, 5, 5, 5) == null, "it is not placed");
        h.assertTrue(click(h, holding(h, "axle", 1), 5, 5, 6, Direction.NORTH), "an axle fits");
        // Upright, on the ground.
        h.setBlock(2, 1, 2, Blocks.STONE);
        h.assertTrue(click(h, holding(h, "small_gear_wheel", 1), 2, 1, 2, Direction.UP), "on the ground");
        h.assertTrue(click(h, holding(h, "small_gear_wheel", 1), 2, 2, 2, Direction.EAST), "beside it");
        h.assertTrue(gear(h, 3, 2, 2).axis() == ferroworks.core.Dir.UP && gear(h, 3, 2, 2).train() == gear(h, 2, 2, 2).train(), "both lie flat");
        h.getLevel().destroyBlock(h.absolutePos(new BlockPos(7, 5, 5)), true);
        h.assertTrue(dropped(h, "giant_gear_wheel") == 1 && gear(h, 7, 5, 5) == null, "it can be picked up");
        h.succeed();
    }

    /** They come back as they were, whichever way their axles go. */
    @GameTest(template = ROOM, batch = "gears")
    public static void gearsAreCopied(GameTestHelper h) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            BlockPos pos = new BlockPos(2 + 2 * axis.ordinal(), 2, 2);
            h.setBlock(pos, MachineBlock.along(Content.MACHINES.get("small_gear_wheel").get().defaultBlockState(), axis));
            Gear g = gear(h, pos.getX(), 2, 2);
            h.assertTrue(MachineBlock.direction(g.axis()).getAxis() == axis, "axle along " + axis);
            // Players are told the same.
            var b = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess(), ConnectionType.NEOFORGE);
            Packets.Nodes.CODEC.encode(b, Packets.Nodes.of(factory(h), List.of(g), new LongArrayList()));
            h.assertTrue(Packets.Nodes.CODEC.decode(b).added().get(0).dir() == g.dir, "sent along " + axis);
        }
        Blueprint b = Blueprint.copy(h.getLevel(), factory(h), h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(6, 2, 2)));
        h.assertTrue(b.blocks().size() == 3, "all three");
        for (Blueprint.Entry e : b.blocks()) h.assertTrue(e.state() == h.getLevel().getBlockState(h.absolutePos(new BlockPos(2, 2, 2)).offset(e.offset())), "as they are");
        h.succeed();
    }
}
