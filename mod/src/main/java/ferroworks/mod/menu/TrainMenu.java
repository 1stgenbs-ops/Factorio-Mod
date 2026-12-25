package ferroworks.mod.menu;

import ferroworks.core.Factory;
import ferroworks.core.node.Node;
import ferroworks.core.rail.RollingStock;
import ferroworks.core.rail.Train;
import ferroworks.core.rail.TrainStop;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The window of a locomotive, a cargo wagon, a fluid wagon or a train stop. */
public final class TrainMenu extends AbstractContainerMenu {
    public static final int LOCOMOTIVE = 0, CARGO = 1, FLUID = 2, STOP = 3;
    /** Numbers sent to the client: kind, state, automatic, fuel in thousandths, fluid, fluid amount, capacity, schedule index, parked. */
    public static final int KIND = 0, STATE = 1, AUTO = 2, FUEL = 3, FLUID_ID = 4, AMOUNT = 5, CAPACITY = 6, INDEX = 7, PARKED = 8, SIZE = 9;

    public final int kind;
    public final long id;
    public final BlockPos pos;
    public final int width, top;
    private final Factory factory;
    private final RollingStock car;
    private final TrainStop stop;
    private final Container container;
    private final ContainerData data;

    /** Client side. */
    public TrainMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, buf.readByte(), buf.readLong(), buf.readBlockPos(), null);
    }

    public TrainMenu(int id, Inventory inv, Factory factory, RollingStock car) {
        this(id, inv, car.locomotive() ? LOCOMOTIVE : car.cargo() ? CARGO : FLUID, car.id, BlockPos.of(car.cell), factory);
    }

    public TrainMenu(int id, Inventory inv, Factory factory, TrainStop stop) {
        this(id, inv, STOP, stop.id, BlockPos.of(stop.pos), factory);
    }

    private TrainMenu(int id, Inventory inv, int kind, long target, BlockPos pos, Factory factory) {
        super(Content.TRAIN_MENU.get(), id);
        this.kind = kind;
        this.id = target;
        this.pos = pos;
        this.factory = factory;
        this.car = factory == null || kind == STOP ? null : factory.railway.byId(target);
        this.stop = factory == null || kind != STOP ? null : factory.at(pos.asLong()) instanceof TrainStop s ? s : null;
        int slots = kind == CARGO ? 40 : kind == LOCOMOTIVE ? 1 : 0;
        container = factory == null ? new SimpleContainer(slots) : new StockContainer();
        data = factory == null ? new SimpleContainerData(SIZE) : new Data();
        width = 176;
        if (kind == CARGO) {
            top = 18 + 5 * 18 + 14;
            for (int i = 0; i < 40; i++) addSlot(new StockSlot(i, 8 + i % 8 * 18, 18 + i / 8 * 18));
        } else if (kind == LOCOMOTIVE) {
            top = 150;
            addSlot(new StockSlot(0, 8, 20));
        } else if (kind == FLUID) {
            top = 110;
        } else {
            top = 120;
        }
        int left = (width - 9 * 18) / 2 + 1;
        for (int i = 0; i < 27; i++) addSlot(new Slot(inv, 9 + i, left + i % 9 * 18, top + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, left + i * 18, top + 58));
        addDataSlots(data);
    }

    public static void open(Player player, Factory factory, RollingStock car) {
        int kind = car.locomotive() ? LOCOMOTIVE : car.cargo() ? CARGO : FLUID;
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new TrainMenu(id, inv, factory, car),
                net.minecraft.network.chat.Component.translatable("block.ferroworks." + car.proto.name())), buf -> {
            buf.writeByte(kind);
            buf.writeLong(car.id);
            buf.writeBlockPos(BlockPos.of(car.cell));
        });
    }

    public static void open(Player player, Factory factory, TrainStop stop) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new TrainMenu(id, inv, factory, stop),
                net.minecraft.network.chat.Component.translatable("block.ferroworks.train_stop")), buf -> {
            buf.writeByte(STOP);
            buf.writeLong(stop.id);
            buf.writeBlockPos(BlockPos.of(stop.pos));
        });
    }

    public RollingStock car() {
        return car;
    }

    public Train train() {
        return car == null ? null : car.train;
    }

    public TrainStop stop() {
        return stop;
    }

    public int number(int i) {
        return data.get(i);
    }

    /** A change from the window. */
    public void edit(Player player, ferroworks.mod.net.Packets.TrainEdit e) {
        if (factory == null || !stillValid(player)) return;
        String text = e.text().length() > TrainStop.NAME ? e.text().substring(0, TrainStop.NAME) : e.text();
        if (kind == STOP) {
            if (stop != null && e.action() == A_NAME) stop.name(text.strip());
            return;
        }
        if (car == null) return;
        Train t = car.train;
        switch (e.action()) {
            case A_AUTO -> t.automatic = !t.automatic;
            case A_STEP -> {
                if (!t.automatic) t.step(true);
            }
            case A_ADD -> {
                if (t.schedule.size() < ferroworks.core.rail.Railway.STOPS && !text.isBlank()) t.schedule.add(new Train.Stop(text, Train.Wait.TIME, 5));
            }
            case A_REMOVE -> {
                if (e.index() >= 0 && e.index() < t.schedule.size()) t.schedule.remove(e.index());
                if (t.index >= t.schedule.size()) t.index = 0;
            }
            case A_WAIT -> {
                if (e.index() >= 0 && e.index() < t.schedule.size()) {
                    Train.Stop s = t.schedule.get(e.index());
                    Train.Wait[] all = Train.Wait.values();
                    t.schedule.set(e.index(), new Train.Stop(s.name(), all[(s.condition().ordinal() + 1) % all.length], s.seconds()));
                }
            }
            case A_SECONDS -> {
                if (e.index() >= 0 && e.index() < t.schedule.size()) {
                    Train.Stop s = t.schedule.get(e.index());
                    t.schedule.set(e.index(), new Train.Stop(s.name(), s.condition(), s.seconds() + e.value()));
                }
            }
            case A_RENAME -> {
                if (e.index() >= 0 && e.index() < t.schedule.size() && !text.isBlank()) {
                    Train.Stop s = t.schedule.get(e.index());
                    t.schedule.set(e.index(), new Train.Stop(text, s.condition(), s.seconds()));
                }
            }
            default -> {}
        }
    }

    public static final int A_AUTO = 0, A_STEP = 1, A_ADD = 2, A_REMOVE = 3, A_WAIT = 4, A_SECONDS = 5, A_RENAME = 6, A_NAME = 7;

    @Override
    public boolean stillValid(Player player) {
        if (factory == null) return true;
        if (kind == STOP) return stop != null && factory.at(stop.pos) == stop && player.distanceToSqr(stop.pos == 0 ? player.position() : net.minecraft.world.phys.Vec3.atCenterOf(BlockPos.of(stop.pos))) < 100;
        return car != null && factory.railway.byId(car.id) == car && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(BlockPos.of(car.cell))) < 144;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot from = slots.get(index);
        ItemStack stack = from.getItem().copy();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        int before = stack.getCount(), own = container.getContainerSize();
        if (index < own) moveItemStackTo(stack, own, own + 36, true);
        else for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) for (int i = 0; i < own && !stack.isEmpty(); i++) {
            Slot to = slots.get(i);
            if (to.hasItem() == (pass == 0)) stack = to.safeInsert(stack);
        }
        if (stack.getCount() != before) from.setByPlayer(stack);
        return ItemStack.EMPTY;
    }

    private final class StockSlot extends Slot {
        StockSlot(int slot, int x, int y) {
            super(TrainMenu.this.container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            return container.canPlaceItem(getContainerSlot(), s);
        }
    }

    private final class StockContainer implements Container {
        @Override
        public int getContainerSize() {
            return kind == CARGO ? 40 : kind == LOCOMOTIVE ? 1 : 0;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) return false;
            return true;
        }

        private ItemStack stack(int item, int count) {
            return count <= 0 || item == 0 ? ItemStack.EMPTY : new ItemStack(Content.item(factory.catalog, item), count);
        }

        @Override
        public ItemStack getItem(int slot) {
            if (car == null) return ItemStack.EMPTY;
            if (kind == LOCOMOTIVE) return stack(car.burner.item, car.burner.count);
            if (kind == CARGO) return stack(car.item[slot], car.count[slot]);
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            ItemStack all = getItem(slot);
            ItemStack taken = all.split(amount);
            if (!taken.isEmpty()) setItem(slot, all);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return removeItem(slot, Integer.MAX_VALUE);
        }

        @Override
        public void setItem(int slot, ItemStack s) {
            if (car == null) return;
            int item = Content.id(factory.catalog, s.getItem()), count = s.getCount();
            if (kind == LOCOMOTIVE) {
                car.burner.item = count == 0 ? 0 : item;
                car.burner.count = count;
            } else if (kind == CARGO) {
                car.item[slot] = count == 0 ? 0 : item;
                car.count[slot] = count;
                car.train.touched();
            }
            car.changed();
        }

        @Override
        public void setChanged() {}

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack s) {
            if (!s.isComponentsPatchEmpty()) return false;
            if (kind == LOCOMOTIVE) return factory.catalog.fuel(Content.id(factory.catalog, s.getItem())) > 0;
            return kind == CARGO;
        }

        @Override
        public void clearContent() {}
    }

    private final class Data implements ContainerData {
        @Override
        public int get(int i) {
            if (kind == STOP) return 0;
            if (car == null) return 0;
            Train t = car.train;
            return switch (i) {
                case KIND -> kind;
                case STATE -> t.state.ordinal();
                case AUTO -> t.automatic ? 1 : 0;
                case FUEL -> car.burner == null ? 0 : car.burner.count * 1000 + (car.burner.energyMax > 0 ? (int) (car.burner.energy * 999 / car.burner.energyMax) : 0);
                case FLUID_ID -> car.fluid == 0 ? 0 : net.minecraft.core.registries.BuiltInRegistries.FLUID.getId(ferroworks.mod.link.FluidNames.own(factory.catalog.fluids.name(car.fluid))) + 1;
                case AMOUNT -> (int) (car.fluidAmount / RollingStock.UNIT);
                case CAPACITY -> (int) (car.capacity() / RollingStock.UNIT);
                case INDEX -> t.schedule.isEmpty() ? -1 : t.index;
                case PARKED -> t.parked() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int i, int value) {}

        @Override
        public int getCount() {
            return SIZE;
        }
    }
}
