package ferroworks.mod.armor;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The window of an armour that is worn or held. */
public final class SuitMenu extends AbstractContainerMenu {
    /** Where the chestplate is in the inventory of a player. */
    public static final int CHEST = 38;
    /** Buttons: one of these times a hundred, plus the cell, row by row in rows of ten. */
    public static final int PUT = 0, SWITCH = 1, TAKE = 2;
    /** Numbers for the client, in tens of kilowatts. */
    public static final int MAKES = 0, USES = 1;

    public final Suit suit;
    /** The size of a cell in the window. The largest armour still has to fit on small screens. */
    public final int cell;
    public final int gridTop = 18, width = 236, top;
    private final Inventory inv;
    private final int source;
    private final ContainerData data;

    /** Client side. */
    public SuitMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, buf.readVarInt(), Suit.values()[buf.readVarInt()], new SimpleContainerData(2));
    }

    private SuitMenu(int id, Inventory inv, int source, Suit suit, ContainerData data) {
        super(Armory.MENU.get(), id);
        this.inv = inv;
        this.source = source;
        this.suit = suit;
        this.data = data;
        cell = Math.min(18, 130 / suit.height);
        top = gridTop + 130 + 8;
        addSlot(new Fixed(inv, source, width - 26, 6));
        int left = (width - 162) / 2 + 1;
        for (int i = 0; i < 27; i++) add(9 + i, left + i % 9 * 18, top + i / 9 * 18);
        for (int i = 0; i < 9; i++) add(i, left + i * 18, top + 58);
        addDataSlots(data);
    }

    private void add(int slot, int x, int y) {
        addSlot(slot == source ? new Fixed(inv, slot, x, y) : new Slot(inv, slot, x, y));
    }

    /** The armour stays where it is while its window is open. */
    private static final class Fixed extends Slot {
        Fixed(Container c, int slot, int x, int y) {
            super(c, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player p) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            return false;
        }
    }

    public static void open(ServerPlayer p, int source) {
        if (!(p.getInventory().getItem(source).getItem() instanceof SuitItem item) || !item.suit.hasGrid()) return;
        ContainerData data = new ContainerData() {
            @Override
            public int get(int i) {
                return source == CHEST ? Suits.power(p, i == MAKES) / 10 : 0;
            }

            @Override
            public void set(int i, int value) {}

            @Override
            public int getCount() {
                return 2;
            }
        };
        p.openMenu(new SimpleMenuProvider((id, inv, who) -> new SuitMenu(id, inv, source, item.suit, data), item.getDescription()), buf -> {
            buf.writeVarInt(source);
            buf.writeVarInt(item.suit.ordinal());
        });
    }

    public ItemStack armor() {
        return slots.get(0).getItem();
    }

    public boolean worn() {
        return source == CHEST;
    }

    public int number(int i) {
        return data.get(i) * 10;
    }

    private boolean valid() {
        return armor().getItem() instanceof SuitItem item && item.suit == suit;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        int x = id % 10, y = id % 100 / 10;
        if (id < 0 || !valid()) return false;
        Grid g = SuitItem.grid(armor());
        Grid.Piece here = g.at(x, y);
        switch (id / 100) {
            case PUT -> {
                if (getCarried().isEmpty()) {
                    if (here == null) return false;
                    SuitItem.refit(armor(), g.without(here));
                    setCarried(Armory.GEAR.get(here.gear()).toStack());
                    return true;
                }
                if (!(getCarried().getItem() instanceof GearItem item) || !Grid.inside(suit, item.gear, x, y)) return false;
                List<Grid.Piece> under = g.under(item.gear, x, y);
                if (under.isEmpty()) {
                    SuitItem.refit(armor(), g.with(item.gear, x, y));
                    getCarried().shrink(1);
                } else if (under.size() == 1 && getCarried().getCount() == 1) {
                    SuitItem.refit(armor(), g.without(under.get(0)).with(item.gear, x, y));
                    setCarried(Armory.GEAR.get(under.get(0).gear()).toStack());
                } else {
                    return false;
                }
                return true;
            }
            case SWITCH -> {
                if (here == null || !here.gear().canSwitch()) return false;
                SuitItem.refit(armor(), g.switched(here));
                return true;
            }
            case TAKE -> {
                if (here == null || !player.getInventory().add(Armory.GEAR.get(here.gear()).toStack())) return false;
                SuitItem.refit(armor(), g.without(here));
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot from = slots.get(index);
        if (index == 0 || !from.mayPickup(player) || !from.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = from.getItem();
        if (stack.getItem() instanceof GearItem item && valid()) {
            // Only as many as fit. The client waits for the server, which knows the armour best.
            if (player.level().isClientSide) return ItemStack.EMPTY;
            Grid g = SuitItem.grid(armor());
            boolean put = false;
            for (Grid next; !stack.isEmpty() && (next = g.with(suit, item.gear)) != null; put = true) {
                g = next;
                stack.shrink(1);
            }
            if (put) {
                SuitItem.refit(armor(), g);
                from.setChanged();
            }
            return ItemStack.EMPTY;
        }
        if (index < 28 ? !moveItemStackTo(stack, 28, 37, false) : !moveItemStackTo(stack, 1, 28, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) from.setByPlayer(ItemStack.EMPTY);
        else from.setChanged();
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && valid();
    }
}
