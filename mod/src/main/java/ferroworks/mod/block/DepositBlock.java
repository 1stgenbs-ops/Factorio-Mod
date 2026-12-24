package ferroworks.mod.block;

import ferroworks.mod.FactoryLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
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
        if (level instanceof ServerLevel server) {
            if (FactoryLevel.get(server).factory.deposits.mine(pos.asLong()) != 0) {
                popResource(level, pos.above(), new ItemStack(gives.get()));
            }
        }
        return false;
    }
}
