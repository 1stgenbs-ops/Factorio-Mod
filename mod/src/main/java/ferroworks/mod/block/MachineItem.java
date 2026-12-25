package ferroworks.mod.block;

import ferroworks.core.Proto;
import ferroworks.mod.Content;
import ferroworks.mod.worldgen.DepositMap;
import ferroworks.mod.worldgen.OilFields;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;

import java.util.List;

/** Places one machine block. */
public class MachineItem extends BlockItem {
    private final MachineBlock machine;

    public MachineItem(MachineBlock block, Properties properties) {
        super(block, properties);
        machine = block;
    }

    /** Pumps go on or into water, which a click would otherwise pass through, and pumpjacks on oil. */
    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext c) {
        Level level = c.getLevel();
        BlockPos pos = c.getClickedPos();
        String missing;
        if (machine.proto.kind() == Proto.Kind.PUMP) {
            if (level.getFluidState(pos).is(FluidTags.WATER) || level.getFluidState(pos.below()).is(FluidTags.WATER)) return c;
            missing = "needs_water";
        } else if (machine.proto.kind() == Proto.Kind.PUMPJACK) {
            if (level.getBlockState(pos.below()).is(Content.OIL_SEEP)) return c;
            missing = "needs_oil";
        } else {
            return c;
        }
        Player player = c.getPlayer();
        if (player != null && level.isClientSide) player.displayClientMessage(Component.translatable("message.ferroworks." + missing), true);
        return null;
    }

    /** A pumpjack that is used in the air tells where the next oil is. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (machine.proto.kind() != Proto.Kind.PUMPJACK) return super.use(level, player, hand);
        if (level instanceof ServerLevel server) {
            BlockPos here = player.blockPosition(), oil = server.dimension() == Level.OVERWORLD ? DepositMap.of(server).oil.nearest(server, here) : null;
            player.displayClientMessage(oil == null ? Component.translatable("message.ferroworks.oil.none")
                    : Component.translatable("message.ferroworks.oil.near", (int) OilFields.flat(oil, here), oil.getX(), oil.getZ()), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        String help = switch (machine.proto.kind()) {
            case PUMPJACK -> "pumpjack";
            case TUNNEL -> "tunnel";
            case COUPLER -> "coupler";
            case SPLITTER -> "splitter";
            case PORT -> machine.proto.name();
            case CASING -> "casing";
            case GLASS, INNER, TURBINE, VAT -> machine.proto.name();
            case INSERTER -> machine.proto.supply() > 1 ? machine.proto.name() : null;
            case CRAFTER, FURNACE -> machine.proto.isControl() || machine.proto.ports().size() > 0 ? machine.proto.name() : null;
            default -> null;
        };
        if (help != null) lines.add(Component.translatable("message.ferroworks.help." + help).withStyle(ChatFormatting.GRAY));
    }
}
