package ferroworks.mod.swarm;

import ferroworks.mod.FactoryLevel;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/** Right-click on a damaged machine to repair it. */
public final class RepairItem extends Item {
    private static final int POINTS = 100;

    public RepairItem(Properties properties) {
        super(properties);
    }

    /** Before the block gets the click, because machines open their screen. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext c) {
        if (!(c.getLevel().getBlockState(c.getClickedPos()).getBlock() instanceof MachineBlock)) return InteractionResult.PASS;
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (FactoryLevel.get(level).repair(c.getClickedPos(), POINTS)) {
            level.playSound(null, c.getClickedPos(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.6F, 1.3F);
            if (c.getPlayer() != null) stack.hurtAndBreak(1, c.getPlayer(), LivingEntity.getSlotForHand(c.getHand()));
        }
        return InteractionResult.CONSUME;
    }
}
