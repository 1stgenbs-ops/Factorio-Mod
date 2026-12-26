package ferroworks.mod.armor;

import ferroworks.mod.Ferroworks;
import ferroworks.mod.robot.Crew;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Armour and what goes into it. */
public final class Armory {
    private Armory() {}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ferroworks.ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ferroworks.ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Ferroworks.ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Ferroworks.ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Ferroworks.ID);

    public static final Supplier<DataComponentType<Grid>> GRID = COMPONENTS.registerComponentType("equipment",
            b -> b.persistent(Grid.CODEC).networkSynchronized(Grid.STREAM).cacheEncoding());
    public static final Supplier<DataComponentType<Charge>> CHARGE = COMPONENTS.registerComponentType("charge",
            b -> b.persistent(Charge.CODEC).networkSynchronized(Charge.STREAM));

    public static final Supplier<MenuType<SuitMenu>> MENU = MENUS.register("armor", () -> IMenuTypeExtension.create(SuitMenu::new));
    /** The robots of a player that are in the air, so that a save never loses them. */
    public static final Supplier<AttachmentType<Crew>> CREW = ATTACHMENTS.register("crew", () -> AttachmentType.builder(Crew::new).serialize(Crew.SAVED).build());

    public static final Map<Suit, DeferredItem<SuitItem>> SUITS = new EnumMap<>(Suit.class);
    public static final Map<Gear, DeferredItem<GearItem>> GEAR = new EnumMap<>(Gear.class);
    /** In the order of the creative tab. */
    public static final List<DeferredItem<?>> TAB = new ArrayList<>();

    static {
        for (Suit s : Suit.values()) {
            Holder<ArmorMaterial> material = MATERIALS.register(s.id(), () -> new ArmorMaterial(
                    Util.make(new EnumMap<>(ArmorItem.Type.class), m -> m.put(ArmorItem.Type.CHESTPLATE, s.armor)), 12,
                    s.compareTo(Suit.POWER_ARMOR) < 0 ? SoundEvents.ARMOR_EQUIP_IRON : SoundEvents.ARMOR_EQUIP_NETHERITE, () -> Ingredient.EMPTY,
                    List.of(new ArmorMaterial.Layer(Ferroworks.id(s.id()))), s.toughness, s.knockback));
            SUITS.put(s, ITEMS.register(s.id(), () -> {
                Item.Properties p = new Item.Properties().stacksTo(1);
                return new SuitItem(material, s.compareTo(Suit.POWER_ARMOR) < 0 ? p : p.fireResistant(), s);
            }));
        }
        for (Gear g : Gear.values()) GEAR.put(g, ITEMS.register(g.id(), () -> new GearItem(new Item.Properties().stacksTo(20), g)));
        TAB.addAll(SUITS.values());
        TAB.addAll(GEAR.values());
    }

    public static void register(IEventBus bus) {
        for (DeferredRegister<?> r : List.of(ITEMS, COMPONENTS, MATERIALS, MENUS, ATTACHMENTS)) r.register(bus);
        bus.addListener((RegisterCapabilitiesEvent e) -> SUITS.forEach((suit, item) -> {
            if (suit.hasGrid()) e.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> SuitItem.store(stack), item.get());
        }));
        Suits.register(net.neoforged.neoforge.common.NeoForge.EVENT_BUS);
    }
}
