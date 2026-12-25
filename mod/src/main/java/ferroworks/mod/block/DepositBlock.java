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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import java.util.function.Supplier;

/** Ore that lasts for hundreds of items. Mining it by hand gives one item and leaves the block in place. */
public class DepositBlock extends Block {
    public final Supplier<Item> gives;

    public DepositBlock(Supplier<Item> gives, Properties properties) {
        super(properties);
        this.gives = gives;
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState s, Level level, BlockPos pos, Player player, boolean harvest, FluidState fluid) {
        if (player.isCreative()) {
            if (level instanceof ServerLevel server) FactoryLevel.get(server).factory.deposits.forget(pos.asLong());
            return super.onDestroyedByPlayer(s, level, pos, player, harvest, fluid);
        }
        if (isUranium()) {
            if (level.isClientSide) player.displayClientMessage(Component.translatable("message.ferroworks.uranium.by_hand"), true);
        } else if (level instanceof ServerLevel server) {
            if (FactoryLevel.get(server).factory.deposits.mine(pos.asLong()) != 0) {
                popResource(level, pos.above(), new ItemStack(gives.get()));
            }
        }
        return false;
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
