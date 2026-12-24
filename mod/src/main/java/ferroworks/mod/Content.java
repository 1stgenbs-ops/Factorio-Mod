package ferroworks.mod;

import ferroworks.core.Catalog;
import ferroworks.core.Proto;
import ferroworks.core.Proto.Kind;
import ferroworks.core.node.Inserter;
import ferroworks.mod.block.DepositBlock;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.block.MachineItem;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.ResearchedRecipe;
import ferroworks.mod.worldgen.DepositFeature;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Every block and item, together with the numbers of the machines. */
public final class Content {
    private Content() {}

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Ferroworks.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ferroworks.ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Ferroworks.ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Ferroworks.ID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Ferroworks.ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Ferroworks.ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ferroworks.ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Ferroworks.ID);

    /** Machine blocks by the name of their type, in the order of the creative tab. */
    public static final Map<String, DeferredBlock<MachineBlock>> MACHINES = new LinkedHashMap<>();
    /** Deposit blocks and the item that each one gives. */
    public static final Map<DeferredBlock<DepositBlock>, Supplier<Item>> DEPOSITS = new LinkedHashMap<>();
    private static final List<DeferredItem<?>> TAB = new ArrayList<>();

    private static final DeferredItem<Item> RAW_TIN = ITEMS.registerSimpleItem("raw_tin");

    public static final Supplier<DataComponentType<Blueprint>> BLUEPRINT_DATA = COMPONENTS.registerComponentType("blueprint",
            b -> b.persistent(Blueprint.CODEC).networkSynchronized(Blueprint.STREAM).cacheEncoding());
    public static final DeferredItem<BlueprintItem> BLUEPRINT = ITEMS.register("blueprint", () -> new BlueprintItem(new Item.Properties().stacksTo(1)));

    /** All science packs, in the order of the slots in a lab. New ones go at the end. */
    public static final List<DeferredItem<Item>> PACKS = List.of(ITEMS.registerSimpleItem("red_science"), ITEMS.registerSimpleItem("green_science"));

    static {
        TAB.add(BLUEPRINT);
        TAB.addAll(PACKS);
        TAB.add(RAW_TIN);
        // Belt speed is in 1/256 block per tick; 24 is 15 items per second.
        machine(Proto.belt("transport_belt", 24));
        machine(Proto.belt("fast_transport_belt", 48));
        machine(Proto.underground("underground_belt", 24, 4));
        machine(Proto.underground("fast_underground_belt", 48, 6));
        machine(Proto.splitter("splitter", 24));
        machine(Proto.splitter("fast_splitter", 48));
        machine(Proto.inserter("burner_inserter", swing(13), 1, 94_200, 0, true));
        machine(Proto.inserter("inserter", swing(14), 1, 13_200, 400, false));
        machine(Proto.inserter("long_inserter", swing(20), 2, 18_000, 400, false));
        machine(Proto.inserter("fast_inserter", swing(40), 1, 46_200, 500, false));
        machine(Proto.chest("wooden_chest", 16));
        machine(Proto.chest("iron_chest", 32));
        machine(Proto.drill("burner_drill", 250, 1, 150_000, true, 12_000));
        machine(Proto.drill("electric_drill", 500, 2, 90_000, false, 10_000));
        machine(Proto.furnace("stone_furnace", 1000, 90_000, true, 2_000));
        machine(Proto.furnace("steel_furnace", 2000, 90_000, true, 4_000));
        machine(Proto.crafter("alloy_kiln", 1000, 90_000, true, "alloying", 2_000));
        machine(Proto.crafter("assembler", 500, 75_000, false, "crafting", 4_000));
        machine(Proto.crafter("assembler_2", 750, 150_000, false, "crafting", 3_000));
        machine(Proto.frame("alloy_frame"));
        machine(Proto.control("assembly_hall", "crafting"));
        machine(Proto.fluid("offshore_pump", Kind.PUMP, 0, false, 0));
        machine(Proto.fluid("pipe", Kind.PIPE, 0, false, 0));
        machine(Proto.fluid("boiler", Kind.BOILER, 1_800_000, true, 30_000));
        machine(Proto.fluid("steam_engine", Kind.ENGINE, 900_000, false, 0));
        machine(Proto.lab("lab", 1000, 60_000));
        // Wire reach is in quarter blocks.
        machine(Proto.pole("small_pole", 30, 5));
        machine(Proto.pole("medium_pole", 36, 7));
        deposit("iron_deposit", () -> Items.RAW_IRON, MapColor.COLOR_LIGHT_BLUE);
        deposit("copper_deposit", () -> Items.RAW_COPPER, MapColor.COLOR_ORANGE);
        deposit("coal_deposit", () -> Items.COAL, MapColor.COLOR_BLACK);
        deposit("stone_deposit", () -> Items.COBBLESTONE, MapColor.SAND);
        deposit("tin_deposit", () -> RAW_TIN.get(), MapColor.COLOR_LIGHT_GRAY);
        for (String name : List.of("stone_brick", "iron_plate", "copper_plate", "tin_plate", "bronze_plate", "steel_plate", "iron_gear", "iron_stick", "copper_cable", "circuit")) {
            TAB.add(ITEMS.registerSimpleItem(name, new Item.Properties().stacksTo(99)));
        }
    }

    public static final Supplier<MenuType<NodeMenu>> MENU = MENUS.register("node", () -> IMenuTypeExtension.create(NodeMenu::new));
    public static final Supplier<RecipeType<MachineRecipe>> RECIPE_TYPE = RECIPE_TYPES.register("machine", () -> RecipeType.simple(Ferroworks.id("machine")));
    public static final Supplier<RecipeSerializer<MachineRecipe>> RECIPE_SERIALIZER = SERIALIZERS.register("machine", MachineRecipe.Serializer::new);
    public static final Supplier<RecipeSerializer<ResearchedRecipe>> RESEARCHED_SERIALIZER = SERIALIZERS.register("researched", ResearchedRecipe.Serializer::new);
    public static final Supplier<DepositFeature> DEPOSIT_FEATURE = FEATURES.register("deposits", () -> new DepositFeature(NoneFeatureConfiguration.CODEC));

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.ferroworks"))
                .icon(() -> MACHINES.get("assembler").toStack())
                .displayItems((p, out) -> TAB.forEach(out::accept))
                .build());
    }

    private static int swing(int thousandthsPerFactorioTick) {
        return (int) (Inserter.CYCLE * 3L * thousandthsPerFactorioTick / 1000);
    }

    private static BlockBehaviour.Properties machineProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F, 6).sound(SoundType.METAL)
                .noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                .pushReaction(PushReaction.BLOCK);
    }

    private static void machine(Proto p) {
        DeferredBlock<MachineBlock> b = BLOCKS.register(p.name(), () -> new MachineBlock(p, machineProperties()));
        MACHINES.put(p.name(), b);
        TAB.add(ITEMS.register(p.name(), () -> new MachineItem(b.get(), new Item.Properties())));
    }

    private static void deposit(String name, Supplier<Item> gives, MapColor color) {
        DeferredBlock<DepositBlock> b = BLOCKS.register(name, () -> new DepositBlock(gives,
                BlockBehaviour.Properties.of().mapColor(color).strength(2, 6).sound(SoundType.STONE).noLootTable()
                        .pushReaction(PushReaction.BLOCK)));
        DEPOSITS.put(b, gives);
        TAB.add(ITEMS.register(name, () -> new BlockItem(b.get(), new Item.Properties())));
    }

    static void register(IEventBus bus) {
        for (DeferredRegister<?> r : List.of(BLOCKS, ITEMS, TABS, MENUS, RECIPE_TYPES, SERIALIZERS, COMPONENTS, FEATURES)) r.register(bus);
    }

    /** A catalog with all machines and stack sizes but without recipes. */
    public static Catalog newCatalog() {
        Catalog c = new Catalog();
        for (DeferredBlock<MachineBlock> b : MACHINES.values()) c.add(b.get().proto);
        c.packs = PACKS.stream().mapToInt(p -> id(c, p.get())).toArray();
        return c;
    }

    public static Item item(Catalog c, int id) {
        return id == 0 ? Items.AIR : BuiltInRegistries.ITEM.get(ResourceLocation.parse(c.items.name(id)));
    }

    /** Splits an amount into stacks. */
    public static void stacks(Catalog c, int item, int count, Consumer<ItemStack> to) {
        while (count > 0) {
            ItemStack s = new ItemStack(item(c, item));
            s.setCount(Math.min(count, s.getMaxStackSize()));
            count -= s.getCount();
            to.accept(s);
        }
    }

    public static int id(Catalog c, Item item) {
        if (item == Items.AIR) return 0;
        int id = c.items.id(BuiltInRegistries.ITEM.getKey(item).toString());
        c.stackSize(id, item.getDefaultMaxStackSize());
        return id;
    }
}
