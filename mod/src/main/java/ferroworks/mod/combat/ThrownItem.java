package ferroworks.mod.combat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Locale;

/** Grenades and capsules. */
public final class ThrownItem extends Item {
    public enum Kind {GRENADE, CLUSTER_GRENADE, POISON_CAPSULE, SLOWDOWN_CAPSULE}

    private static final int PAUSE = 10;

    public final Kind kind;

    public ThrownItem(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            Thrown t = Arsenal.THROWN_ENTITY.get().create(server);
            t.setItem(stack.copyWithCount(1));
            t.setOwner(p);
            t.setPos(p.getX(), p.getEyeY() - 0.1, p.getZ());
            t.shootFromRotation(p, p.getXRot(), p.getYRot(), 0, 1.1F, 0.5F);
            server.addFreshEntity(t);
            level.playSound(null, p, SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.6F, 0.6F);
        }
        for (var other : Arsenal.THROWN.values()) p.getCooldowns().addCooldown(other.get(), PAUSE);
        stack.consume(1, p);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.help." + kind.name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.GRAY));
    }
}
