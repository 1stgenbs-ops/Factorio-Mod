package ferroworks.mod.block;

import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/** Ore that lasts for hundreds of items, but only for drills. Breaking the block gives nothing, and the ore in it is lost. */
public class DepositBlock extends Block {
    public final Supplier<Item> gives;

    public DepositBlock(Supplier<Item> gives, Properties properties) {
        super(properties);
        this.gives = gives;
    }

    /** Says so before anyone spends time on it. */
    @Override
    protected void attack(BlockState s, Level level, BlockPos pos, Player player) {
        if (level.isClientSide && !player.isCreative()) {
            player.displayClientMessage(Component.translatable(isUranium() ? "message.ferroworks.uranium.by_hand" : "message.ferroworks.deposit.by_hand"), true);
        }
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && level instanceof ServerLevel server) FactoryLevel.get(server).factory.deposits.forget(pos.asLong());
        super.onRemove(s, level, pos, now, moved);
    }

    private boolean isUranium() {
        return gives.get() == Content.RAW_URANIUM.get();
    }

    /** Uranium makes whoever walks on it without boots a little sick. Poison never kills. */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState s, Entity e) {
        if (!level.isClientSide && isUranium() && e instanceof Player p && !p.isCreative() && p.getItemBySlot(EquipmentSlot.FEET).isEmpty() && !p.hasEffect(MobEffects.POISON)) {
            p.addEffect(new MobEffectInstance(MobEffects.POISON, 60));
        }
        super.stepOn(level, pos, s, e);
    }
}
