package ferroworks.mod.robot;

import ferroworks.mod.Ferroworks;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

/** Robots and what they are made of. */
public final class Robots {
    private Robots() {}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ferroworks.ID);

    /** In the order of the creative tab. */
    public static final List<DeferredItem<?>> TAB = new ArrayList<>();

    static {
        TAB.add(ITEMS.registerSimpleItem("flying_robot_frame", new Item.Properties().stacksTo(50)));
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
