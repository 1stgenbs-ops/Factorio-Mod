package ferroworks.mod.block;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.circuit.Circuits;
import ferroworks.core.node.Node;
import ferroworks.mod.FactoryLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Red or green circuit wire. Right-click one block, then another, to join them with a wire of this colour, or to take
 * that wire away when there is one already. Clicking the first block again gives up. Sneaking and right-clicking a block
 * takes away all wires of this colour there.
 */
public final class WireItem extends Item {
    private record Start(ServerLevel level, long pos, int side) {}

    private static final Map<UUID, Start> STARTS = new HashMap<>();
    public final int color;

    public WireItem(Properties properties, int color) {
        super(properties);
        this.color = color;
    }

    public static void forget(Player player) {
        STARTS.remove(player.getUUID());
    }

    /** Before the block gets the click, because machines open their screen. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext c) {
        if (!(c.getLevel().getBlockState(c.getClickedPos()).getBlock() instanceof MachineBlock) || c.getPlayer() == null) return InteractionResult.PASS;
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = c.getPlayer();
        if (!player.mayBuild() || !level.mayInteract(player, c.getClickedPos())) return InteractionResult.FAIL;
        FactoryLevel here = FactoryLevel.get(level);
        Factory f = here.factory;
        BlockPos pos = c.getClickedPos();
        Node n = f.whole(f.at(pos.asLong()));
        if (n != null) n = n.master();
        if (!Circuits.connects(n)) {
            say(player, "wire.cannot", ChatFormatting.RED);
            return InteractionResult.CONSUME;
        }
        Circuits circuits = f.circuits;
        if (player.isSecondaryUseActive()) {
            int cut = circuits.cut(n.pos, color);
            STARTS.remove(player.getUUID());
            say(player, cut > 0 ? "wire.cut" : "wire.none", cut > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY, cut);
            return InteractionResult.CONSUME;
        }
        int side = Circuits.side(n, Dir.valueOf(c.getClickedFace().name()));
        Start start = STARTS.get(player.getUUID());
        if (start == null || start.level != level) {
            STARTS.put(player.getUUID(), new Start(level, n.pos, side));
            say(player, Circuits.directional(n) ? (side == Circuits.OUT ? "wire.start.out" : "wire.start.in") : "wire.start", ChatFormatting.WHITE);
            level.playSound(null, pos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 0.5F, 1.6F);
            return InteractionResult.CONSUME;
        }
        STARTS.remove(player.getUUID());
        if (start.pos == n.pos && (start.side == side || !Circuits.directional(n))) {
            say(player, "wire.cancel", ChatFormatting.GRAY);
            return InteractionResult.CONSUME;
        }
        int result = circuits.toggle(start.pos, start.side, n.pos, side, color);
        if (result < 0) {
            say(player, "wire.far", ChatFormatting.RED);
        } else {
            say(player, result == 1 ? "wire.joined" : "wire.removed", result == 1 ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
            level.playSound(null, pos, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 0.6F, result == 1 ? 1.2F : 0.8F);
        }
        return InteractionResult.CONSUME;
    }

    private void say(Player player, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable("message.ferroworks." + key, args).withStyle(color), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.help.wire").withStyle(ChatFormatting.GRAY));
    }
}
