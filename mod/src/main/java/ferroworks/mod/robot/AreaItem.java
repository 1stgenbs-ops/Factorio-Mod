package ferroworks.mod.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Works on blocks between two corners, or on a whole place, also from far away. */
public abstract class AreaItem extends Item {
    private static final double RANGE = 40;

    protected AreaItem(Properties properties) {
        super(properties);
    }

    /** A click on this side of this block. */
    protected abstract void click(ServerLevel level, Player player, ItemStack stack, BlockPos pos, Direction side);

    /** A click while sneaking. */
    protected abstract void clear(ItemStack stack, Player player);

    /** The player has pressed the key that turns things. */
    public abstract void turn(ItemStack stack, Player player);

    /** The block the player looks at, also far away, because large areas need some distance. */
    public static BlockHitResult aim(Player player, float partial) {
        Vec3 eye = player.getEyePosition(partial);
        return player.level().clip(new ClipContext(eye, eye.add(player.getViewVector(partial).scale(RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }

    /** Before the block gets the click, because machines and chests would open their screen. */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext c) {
        Player player = c.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) clear(stack, player);
        else click(level, player, stack, c.getClickedPos(), c.getClickedFace());
        return InteractionResult.SUCCESS;
    }

    /** Called when no block is within the normal reach. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = aim(player, 1);
        boolean clear = player.isSecondaryUseActive();
        if (!clear && hit.getType() == HitResult.Type.MISS) return InteractionResultHolder.pass(stack);
        if (level instanceof ServerLevel server) {
            if (clear) clear(stack, player);
            else click(server, player, stack, hit.getBlockPos(), hit.getDirection());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
