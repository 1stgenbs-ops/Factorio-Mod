package ferroworks.mod.card;

import ferroworks.core.Card;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.mod.FactoryLevel;
import net.minecraft.ChatFormatting;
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

import java.util.List;

/** An upgrade card. Sneaking and clicking a machine puts in as many as fit. */
public class CardItem extends Item {
    public final Card card;

    public CardItem(Properties properties, Card card) {
        super(properties);
        this.card = card;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Player player = c.getPlayer();
        if (player == null || !player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        FactoryLevel here = FactoryLevel.get(level);
        Node n = here.factory.masterAt(c.getClickedPos().asLong());
        if (!(n instanceof Machine m) || m.cardSlots() == 0) {
            say(player, "card.none");
            return InteractionResult.CONSUME;
        }
        ItemStack stack = c.getItemInHand();
        int put = here.addCards(m, stack);
        if (put > 0) {
            if (!player.hasInfiniteMaterials()) stack.shrink(put);
            level.playSound(null, c.getClickedPos(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 1.6F);
            say(player, "card.put", put, m.cards.total(), m.cardSlots());
        } else {
            say(player, m.proto.takes(card) ? "card.full" : "beacon.no_extra", m.cards.total(), m.cardSlots());
        }
        return InteractionResult.CONSUME;
    }

    private static void say(Player p, String key, Object... with) {
        p.displayClientMessage(Component.translatable("message.ferroworks." + key, with), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        line(lines, "speed", card.speed(), card.speed() > 0);
        line(lines, "power", card.power(), card.power() < 0);
        line(lines, "pollution", card.pollution(), card.pollution() < 0);
        line(lines, "extra", card.extra(), true);
        if (card.extra() > 0) {
            lines.add(Component.translatable("message.ferroworks.card.parts").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("message.ferroworks.beacon.no_extra").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("message.ferroworks.card.help").withStyle(ChatFormatting.GRAY));
    }

    private static void line(List<Component> lines, String what, int percent, boolean good) {
        if (percent == 0) return;
        lines.add(Component.translatable("message.ferroworks.card." + what).append(" ").append((percent > 0 ? "+" : "") + percent + "%")
                .withStyle(good ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
