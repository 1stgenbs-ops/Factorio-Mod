package ferroworks.mod.block;

import ferroworks.core.Proto;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;

/** Places one machine block. */
public class MachineItem extends BlockItem {
    private final MachineBlock machine;

    public MachineItem(MachineBlock block, Properties properties) {
        super(block, properties);
        machine = block;
    }

    /** Pumps go on or into water, which a click would otherwise pass through. */
    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext c) {
        if (machine.proto.kind() != Proto.Kind.PUMP) return c;
        Level level = c.getLevel();
        BlockPos pos = c.getClickedPos();
        if (level.getFluidState(pos).is(FluidTags.WATER) || level.getFluidState(pos.below()).is(FluidTags.WATER)) return c;
        Player player = c.getPlayer();
        if (player != null && level.isClientSide) player.displayClientMessage(Component.translatable("message.ferroworks.needs_water"), true);
        return null;
    }
}
