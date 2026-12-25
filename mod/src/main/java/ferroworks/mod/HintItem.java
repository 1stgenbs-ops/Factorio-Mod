package ferroworks.mod;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** An item that says what it is for. */
final class HintItem extends Item {
    private final String name;

    HintItem(Properties properties, String name) {
        super(properties);
        this.name = name;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.help." + name).withStyle(ChatFormatting.GRAY));
    }
}
