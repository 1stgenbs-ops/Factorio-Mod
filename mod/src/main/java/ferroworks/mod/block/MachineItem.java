package ferroworks.mod.block;

import ferroworks.core.Proto;
import ferroworks.mod.Compass;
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
    final MachineBlock machine;

    public MachineItem(MachineBlock block, Properties properties) {
        super(block, properties);
        machine = block;
    }

    public Proto proto() {
        return machine.proto;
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
        } else if (machine.proto.kind() == Proto.Kind.PUMPJACK && !machine.proto.isControl()) {
            if (level.getBlockState(pos.below()).is(Content.OIL_SEEP)) return c;
            missing = "needs_oil";
        } else {
            return c;
        }
        Player player = c.getPlayer();
        if (player != null && level.isClientSide) player.displayClientMessage(Component.translatable("message.ferroworks." + missing), true);
        return null;
    }

    private boolean isCentrifuge() {
        return machine.proto.category().equals("centrifuging");
    }

    private static Component near(String what, BlockPos at, BlockPos here) {
        return at == null ? Component.translatable("message.ferroworks." + what + ".none")
                : Component.translatable("message.ferroworks." + what + ".near", (int) OilFields.flat(at, here), Compass.towards(here, at), at.getX(), at.getZ());
    }

    /** A pumpjack that is used in the air tells where the next oil is, and a centrifuge finds uranium. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (machine.proto.kind() != Proto.Kind.PUMPJACK && !isCentrifuge()) return super.use(level, player, hand);
        if (level instanceof ServerLevel server) {
            BlockPos here = player.blockPosition();
            DepositMap map = server.dimension() == Level.OVERWORLD ? DepositMap.of(server) : null;
            player.displayClientMessage(isCentrifuge() ? near("uranium", map == null ? null : map.uranium(here), here)
                    : near("oil", map == null ? null : map.oil.nearest(server, here), here), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        String help = machine.proto.isControl() ? machine.proto.name() : switch (machine.proto.kind()) {
            case PUMPJACK -> "pumpjack";
            case SOLAR, BATTERY, MOVER, BEACON, ROBOPORT -> machine.proto.name();
            case CHEST -> machine.proto.category().isEmpty() ? null : machine.proto.name();
            case TUNNEL -> "tunnel";
            case COUPLER -> "coupler";
            case SPLITTER -> "splitter";
            case PORT -> machine.proto.name();
            case CASING -> machine.proto.isShield() ? machine.proto.name() : "casing";
            case GLASS, INNER, HEAT_PIPE, EXCHANGER -> machine.proto.name();
            case INSERTER -> machine.proto.supply() > 1 ? machine.proto.name() : null;
            case CRAFTER -> isCentrifuge() || machine.proto.ports().size() > 0 ? machine.proto.name() : null;
            default -> null;
        };
        if (help != null) lines.add(Component.translatable("message.ferroworks.help." + help).withStyle(ChatFormatting.GRAY));
        lines.addAll(Facts.of(machine.proto));
    }
}
