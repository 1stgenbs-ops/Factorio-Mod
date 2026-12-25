package ferroworks.mod.robot;

import com.mojang.serialization.Codec;
import ferroworks.core.robot.LogisticChest.Role;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

/** Robots, what they are made of, and the tools that give them orders. */
public final class Robots {
    private Robots() {}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ferroworks.ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ferroworks.ID);

    private static final DeferredItem<Item> FRAME = ITEMS.registerSimpleItem("flying_robot_frame", new Item.Properties().stacksTo(50));
    public static final DeferredItem<RobotItem> LOGISTIC = ITEMS.register("logistic_robot", () -> new RobotItem(new Item.Properties().stacksTo(50), false)),
            CONSTRUCTION = ITEMS.register("construction_robot", () -> new RobotItem(new Item.Properties().stacksTo(50), true));

    /** The first corner that a planner was used on, and the place of its mode in {@link PlannerItem#modes}. */
    static final Supplier<DataComponentType<BlockPos>> CORNER = COMPONENTS.registerComponentType("planner_corner",
            b -> b.persistent(BlockPos.CODEC).networkSynchronized(BlockPos.STREAM_CODEC));
    static final Supplier<DataComponentType<Integer>> MODE = COMPONENTS.registerComponentType("planner_mode",
            b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    static final Supplier<DataComponentType<BookItem.Book>> BOOK_DATA = COMPONENTS.registerComponentType("blueprint_book",
            b -> b.persistent(BookItem.Book.CODEC).networkSynchronized(BookItem.Book.STREAM).cacheEncoding());

    public static final DeferredItem<PlannerItem> REMOVAL = ITEMS.register("removal_planner", () -> new PlannerItem(new Item.Properties().stacksTo(1),
            PlannerItem.Mode.MACHINES, PlannerItem.Mode.EVERYTHING, PlannerItem.Mode.CANCEL)),
            UPGRADE = ITEMS.register("upgrade_planner", () -> new PlannerItem(new Item.Properties().stacksTo(1), PlannerItem.Mode.UPGRADE, PlannerItem.Mode.CANCEL));
    public static final DeferredItem<BookItem> BOOK = ITEMS.register("blueprint_book", () -> new BookItem(new Item.Properties().stacksTo(1)));

    /** In the order of the creative tab. */
    public static final List<DeferredItem<?>> TAB = List.of(BOOK, REMOVAL, UPGRADE, FRAME, LOGISTIC, CONSTRUCTION);

    /** The name of the chest with this role. */
    public static String chest(Role role) {
        return switch (role) {
            case PASSIVE -> "passive_provider_chest";
            case ACTIVE -> "active_provider_chest";
            case STORAGE -> "logistic_storage_chest";
            case BUFFER -> "buffer_chest";
            case REQUESTER -> "requester_chest";
        };
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
    }
}
