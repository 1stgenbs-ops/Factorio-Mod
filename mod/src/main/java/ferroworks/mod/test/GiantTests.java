package ferroworks.mod.test;

import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.Body;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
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

import java.util.List;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.node;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Machines that are a single item but take up many blocks. */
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
        h.assertTrue(node(h, new BlockPos(7, 4, 4)) != null && node(h, new BlockPos(6, 2, 2)) != null, "the mast and an outlet stand where they should");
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
        for (BlockPos broken : List.of(new BlockPos(7, 4, 4), new BlockPos(8, 2, 6), new BlockPos(6, 2, 2), new BlockPos(7, 2, 2))) {
            giant(h);
            h.getLevel().destroyBlock(h.absolutePos(broken), true);
            h.assertTrue(machines(h) == 0, "something is left after breaking " + broken);
            h.assertTrue(dropped(h, "giant_pumpjack") == 1, "one item, not " + dropped(h, "giant_pumpjack"));
            h.killAllEntitiesOfClass(ItemEntity.class);
        }
        // Enemies leave nothing.
        Pumpjack p = giant(h);
        Node mast = node(h, new BlockPos(7, 4, 4));
        h.assertFalse(FactoryLevel.get(h.getLevel()).hurt(mast, 1000), "still stands");
        h.assertTrue(p.damage == 1000 && mast.damage == 0, "all blocks share their health");
        h.assertTrue(FactoryLevel.get(h.getLevel()).hurt(node(h, new BlockPos(8, 2, 5)), 300), "destroyed");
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
        for (BlockPos wrong : List.of(new BlockPos(8, 2, 6), new BlockPos(7, 5, 3))) {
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
        BlockPos pos = BlockPos.of(p.pos), mast = h.absolutePos(new BlockPos(7, 4, 4));
        for (BlockPos at : List.of(pos, mast)) {
            BlockState s = h.getLevel().getBlockState(at);
            h.getLevel().setBlockAndUpdate(at, s.cycle(MachineBlock.FACING));
            h.assertTrue(h.getLevel().getBlockState(at) == s, "turns back");
        }
        h.assertTrue(machines(h) == all && p.body().complete(), "nothing has changed");
        Blueprint b = Blueprint.copy(h.getLevel(), factory(h), h.absolutePos(new BlockPos(6, 2, 2)), h.absolutePos(new BlockPos(8, 5, 6)));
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
}
