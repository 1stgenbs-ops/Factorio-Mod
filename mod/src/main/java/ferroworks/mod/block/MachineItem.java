package ferroworks.mod.block;

import ferroworks.core.Dir;
import ferroworks.core.Proto;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.AABB;

/** Places a whole machine, with the clicked block in the middle of its near side. */
public class MachineItem extends BlockItem {
    private final MachineBlock machine;

    public MachineItem(MachineBlock block, Properties properties) {
        super(block, properties);
        machine = block;
    }

    /** Where the controller goes when a player who looks towards {@code dir} clicks {@code clicked}. */
    public static BlockPos controllerFor(Proto p, BlockPos clicked, Dir dir) {
        return MachineBlock.cell(clicked, dir, -((p.w() - 1) / 2), 0, -(p.d() / 2));
    }

    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext c) {
        Proto p = machine.proto;
        Dir dir = Dir.valueOf(c.getHorizontalDirection().name());
        BlockPos controller = controllerFor(p, c.getClickedPos(), dir);
        Level level = c.getLevel();
        for (int up = 0; up < p.h(); up++) {
            for (int right = 0; right < p.w(); right++) {
                for (int back = 0; back < p.d(); back++) {
                    BlockPos cell = MachineBlock.cell(controller, dir, right, up, back);
                    if (level.isOutsideBuildHeight(cell) || !level.getWorldBorder().isWithinBounds(cell)) return null;
                    if (!level.isLoaded(cell) || !level.getBlockState(cell).canBeReplaced()) return refuse(c, "blocked");
                }
            }
        }
        if (p.kind() == Proto.Kind.PUMP && !level.getFluidState(controller.below()).is(FluidTags.WATER)
                && !level.getFluidState(controller).is(FluidTags.WATER)) {
            return refuse(c, "needs_water");
        }
        if (p.w() * p.d() * p.h() > 1) {
            BlockPos far = MachineBlock.cell(controller, dir, p.w() - 1, p.h() - 1, p.d() - 1);
            if (!level.isUnobstructed(null, Shapes.create(AABB.encapsulatingFullBlocks(controller, far)))) return refuse(c, "blocked");
        }
        return BlockPlaceContext.at(c, controller, Direction.UP);
    }

    private static BlockPlaceContext refuse(BlockPlaceContext c, String why) {
        Player player = c.getPlayer();
        if (player != null && c.getLevel().isClientSide) {
            player.displayClientMessage(Component.translatable("message.ferroworks." + why), true);
        }
        return null;
    }
}
