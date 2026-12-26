package ferroworks.mod.armor;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;

/** An armour. The better ones have a grid for equipment. It does not wear out. */
public final class SuitItem extends ArmorItem {
    /** Kilojoules are ten units of energy of other mods, the same as at machines. */
    private static final int UNITS = 10;

    public final Suit suit;

    SuitItem(Holder<ArmorMaterial> material, Properties properties, Suit suit) {
        super(material, Type.CHESTPLATE, properties);
        this.suit = suit;
    }

    public static Grid grid(ItemStack s) {
        return s.getOrDefault(Armory.GRID.get(), Grid.EMPTY);
    }

    public static Charge charge(ItemStack s) {
        return s.getOrDefault(Armory.CHARGE.get(), Charge.EMPTY);
    }

    /** Whatever does not fit into the new equipment any more is lost. */
    static void refit(ItemStack s, Grid g) {
        s.set(Armory.GRID.get(), g);
        Charge c = charge(s);
        s.set(Armory.CHARGE.get(), new Charge(Math.min(c.energy(), g.capacity()), Math.min(c.shield(), g.shield()), c.firm() && g.count(Gear.BELT_IMMUNITY) > 0));
    }

    /** Sneaking opens the window of an armour in the hand. Otherwise it is put on, like any other. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!player.isSecondaryUseActive() || !suit.hasGrid()) return super.use(level, player, hand);
        if (player instanceof ServerPlayer p) SuitMenu.open(p, hand == InteractionHand.MAIN_HAND ? p.getInventory().selected : net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public boolean isBarVisible(ItemStack s) {
        return grid(s).capacity() > 0;
    }

    @Override
    public int getBarWidth(ItemStack s) {
        return (int) Math.min(13, 13L * charge(s).energy() / Math.max(1, grid(s).capacity()));
    }

    @Override
    public int getBarColor(ItemStack s) {
        return 0xF0B030;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(GearItem.number("whole").copy().withStyle(ChatFormatting.GRAY));
        lines.add(GearItem.number("resists", suit.fire, suit.blast, suit.acid).copy().withStyle(ChatFormatting.DARK_GRAY));
        if (!suit.hasGrid()) return;
        lines.add(GearItem.number("grid", suit.width, suit.height).copy().withStyle(ChatFormatting.DARK_GRAY));
        Grid g = grid(stack);
        Charge c = charge(stack);
        if (g.capacity() > 0) lines.add(GearItem.number("energy", GearItem.amount(c.energy(), "J"), GearItem.amount(g.capacity(), "J")).copy().withStyle(ChatFormatting.GOLD));
        if (g.shield() > 0) lines.add(GearItem.number("shield", c.shield() / 10, g.shield() / 10).copy().withStyle(ChatFormatting.AQUA));
        for (Gear gear : Gear.values()) {
            long n = g.pieces().stream().filter(p -> p.gear() == gear).count();
            if (n > 0) lines.add(Component.literal(" " + n + " × ").append(Armory.GEAR.get(gear).get().getDescription()).withStyle(ChatFormatting.GRAY));
        }
        lines.add(GearItem.number("open").copy().withStyle(ChatFormatting.DARK_GRAY));
    }

    /** Lets chargers of other mods fill an armour. */
    static IEnergyStorage store(ItemStack s) {
        return new IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                Charge c = charge(s);
                int n = Math.min(max / UNITS, grid(s).capacity() - c.energy());
                if (n <= 0) return 0;
                if (!simulate) s.set(Armory.CHARGE.get(), c.energy(c.energy() + n));
                return n * UNITS;
            }

            @Override
            public int extractEnergy(int max, boolean simulate) {
                return 0;
            }

            @Override
            public int getEnergyStored() {
                return charge(s).energy() * UNITS;
            }

            @Override
            public int getMaxEnergyStored() {
                return grid(s).capacity() * UNITS;
            }

            @Override
            public boolean canExtract() {
                return false;
            }

            @Override
            public boolean canReceive() {
                return grid(s).capacity() > 0;
            }
        };
    }
}
