package ferroworks.mod.combat;

import ferroworks.mod.combat.Arsenal.Loaded;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Hold right-click to shoot. Ammunition in the other hand goes first, then the first in the inventory. */
public final class GunItem extends Item {
    public final Gun gun;

    public GunItem(Properties properties, Gun gun) {
        super(properties);
        this.gun = gun;
    }

    public static Loaded loaded(ItemStack gun) {
        return gun.getOrDefault(Arsenal.LOADED.get(), Loaded.NOTHING);
    }

    private boolean fits(ItemStack s) {
        Ammo a = s.isEmpty() ? null : Arsenal.ammo(s.getItem());
        return a != null && a.type() == gun.ammo;
    }

    /** The next ammunition to load, or an empty stack. */
    private ItemStack next(Player p) {
        for (InteractionHand hand : new InteractionHand[]{InteractionHand.OFF_HAND, InteractionHand.MAIN_HAND}) if (fits(p.getItemInHand(hand))) return p.getItemInHand(hand);
        Inventory all = p.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) if (fits(all.getItem(i))) return all.getItem(i);
        return p.hasInfiniteMaterials() ? new ItemStack(Arsenal.plain(gun.ammo)) : ItemStack.EMPTY;
    }

    /** The kind of ammunition that is shot next, for the display beside the hotbar. */
    public ItemStack shows(Player p, ItemStack gun) {
        Loaded l = loaded(gun);
        return l.rounds() > 0 ? new ItemStack(l.ammo()) : next(p);
    }

    /** Shots of this ammunition that a player carries, without what is in the gun. */
    public int spare(Player p, Item ammo) {
        Ammo a = Arsenal.ammo(ammo);
        return a == null ? 0 : p.getInventory().countItem(ammo) * a.rounds();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack stack = p.getItemInHand(hand);
        if (loaded(stack).rounds() == 0 && next(p).isEmpty()) {
            empty(level, p);
            return InteractionResultHolder.fail(stack);
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private void empty(Level level, Player p) {
        if (level.isClientSide) return;
        level.playSound(null, p, SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6F, 1.6F);
        p.displayClientMessage(Component.translatable("message.ferroworks.gun.empty", Arsenal.plain(gun.ammo).getDescription()), true);
    }

    @Override
    public void onUseTick(Level level, LivingEntity by, ItemStack stack, int left) {
        if (!(level instanceof ServerLevel server) || !(by instanceof Player p)) return;
        Loaded l = loaded(stack);
        long now = level.getGameTime();
        // The time also runs differently in worlds that a gun was carried over to.
        if (now < l.ready() && l.ready() - now <= gun.pause) return;
        if (l.rounds() == 0) {
            ItemStack more = next(p);
            if (more.isEmpty()) {
                p.stopUsingItem();
                empty(level, p);
                return;
            }
            l = new Loaded(more.getItem(), Arsenal.ammo(more.getItem()).rounds(), 0);
            more.consume(1, p);
        }
        stack.set(Arsenal.LOADED.get(), new Loaded(l.ammo(), l.rounds() - 1, now + gun.pause));
        Shots.fire(server, p, gun, l.ammo());
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity by) {
        return 72_000;
    }

    // Every shot changes the stack. That must neither stop the shooting nor lower the gun.

    @Override
    public boolean canContinueUsing(ItemStack old, ItemStack now) {
        return now.is(this);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean moved) {
        return moved || !now.is(this);
    }

    // ---- What it shows ----

    @Override
    public boolean isBarVisible(ItemStack stack) {
        Loaded l = loaded(stack);
        return l.rounds() > 0 && Arsenal.ammo(l.ammo()) != null;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        Loaded l = loaded(stack);
        return Math.max(1, Math.min(13, l.rounds() * 13 / Arsenal.ammo(l.ammo()).rounds()));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xE6B84A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.gun.help").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("message.ferroworks.gun." + gun.ammo.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("message.ferroworks.gun.numbers", gun.range, String.valueOf(Math.round(200.0 / gun.pause) / 10.0)).withStyle(ChatFormatting.GRAY));
        Loaded l = loaded(stack);
        if (l.rounds() > 0) lines.add(Component.translatable("message.ferroworks.gun.loaded", l.ammo().getDescription(), l.rounds()).withStyle(ChatFormatting.GOLD));
    }
}
