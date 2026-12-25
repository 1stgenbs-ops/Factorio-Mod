package ferroworks.mod.block;

import ferroworks.mod.FactoryLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

/** Optional inspector. Right-click a larger machine to toggle its hologram and hear what is missing. It never forms the machine. */
public final class JoiningItem extends Item {
    public JoiningItem(Properties properties) {
        super(properties);
    }

    /** Before the block gets the click, because machines open their screen. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext c) {
        if (!(c.getLevel().getBlockState(c.getClickedPos()).getBlock() instanceof MachineBlock) || c.getPlayer() == null) return InteractionResult.PASS;
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (!c.getPlayer().mayBuild() || !level.mayInteract(c.getPlayer(), c.getClickedPos())) return InteractionResult.FAIL;
        FactoryLevel here = FactoryLevel.get(level);
        c.getPlayer().displayClientMessage(here.join(c.getClickedPos()), true);
        here.preview(c.getPlayer(), c.getClickedPos(), true);
        level.playSound(null, c.getClickedPos(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.6F, 0.8F);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.help.joining_wrench").withStyle(ChatFormatting.GRAY));
    }
}
