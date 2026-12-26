package ferroworks.mod.armor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Equipment for an armour. */
public final class GearItem extends Item {
    public final Gear gear;

    GearItem(Properties properties, Gear gear) {
        super(properties);
        this.gear = gear;
    }

    static Component number(String key, Object... args) {
        return Component.translatable("message.ferroworks.armor." + key, args);
    }

    /** Kilowatts or kilojoules as people write them. */
    public static String amount(double kilo, String unit) {
        if (kilo < 1000) return Math.round(kilo) + " k" + unit;
        double mega = kilo / 1000;
        return (mega >= 100 || mega == Math.rint(mega) ? String.valueOf(Math.round(mega)) : String.format(java.util.Locale.ROOT, "%.1f", mega)) + " M" + unit;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(number("help." + gear.id()).copy().withStyle(ChatFormatting.GRAY));
        lines.add(number("size", gear.width, gear.height).copy().withStyle(ChatFormatting.DARK_GRAY));
        if (gear.makes > 0) lines.add(number("makes", amount(gear.makes, "W")).copy().withStyle(ChatFormatting.DARK_GRAY));
        if (gear.uses > 0) lines.add(number("uses", amount(gear.uses, "W")).copy().withStyle(ChatFormatting.DARK_GRAY));
        if (gear.stores >= 1000) lines.add(number("stores", amount(gear.stores, "J")).copy().withStyle(ChatFormatting.DARK_GRAY));
    }
}
