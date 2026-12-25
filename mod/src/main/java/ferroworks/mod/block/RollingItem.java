package ferroworks.mod.block;

import ferroworks.core.Dir;
import ferroworks.core.rail.Rail;
import ferroworks.core.rail.RollingStock;
import ferroworks.mod.FactoryLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

/** A locomotive, cargo wagon or fluid wagon. Right-click a rail to put it on the track. */
public class RollingItem extends Item {
    public final String proto;

    public RollingItem(Properties properties, String proto) {
        super(properties);
        this.proto = proto;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        FactoryLevel fl = FactoryLevel.get(level);
        BlockPos pos = c.getClickedPos();
        if (!(fl.factory.at(pos.asLong()) instanceof Rail)) {
            // Clicking the side of a rail, or the block under it.
            pos = pos.above();
            if (!(fl.factory.at(pos.asLong()) instanceof Rail)) {
                if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Component.translatable("message.ferroworks.train.needs_rail").withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
        }
        Dir dir = Dir.valueOf(c.getHorizontalDirection().name());
        RollingStock car = fl.factory.railway.place(proto, pos.asLong(), dir);
        if (car == null) {
            if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Component.translatable("message.ferroworks.train.taken").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (c.getPlayer() == null || !c.getPlayer().getAbilities().instabuild) c.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.help." + proto).withStyle(ChatFormatting.GRAY));
    }
}
