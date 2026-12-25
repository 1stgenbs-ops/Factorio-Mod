package ferroworks.mod.robot;

import ferroworks.core.Research;
import ferroworks.mod.ClientHooks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Locale;

/** A robot at rest. It does nothing before it is in a roboport. */
public final class RobotItem extends Item {
    private final boolean builder;

    RobotItem(Properties properties, boolean builder) {
        super(properties);
        this.builder = builder;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.help." + (builder ? "construction_robot" : "logistic_robot")).withStyle(ChatFormatting.GRAY));
        Research r = ClientHooks.research.get();
        double speed = (builder ? 3.6 : 3) * (100 + r.robotSpeed()) / 100;
        lines.add(Component.translatable("message.ferroworks.fact.robot", String.format(Locale.ROOT, "%.1f", speed), 1 + r.robotCargo()).withStyle(ChatFormatting.BLUE));
    }
}
