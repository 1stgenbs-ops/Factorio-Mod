package ferroworks.mod.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** Guns, ammunition and what players throw. */
public final class Arsenal {
    private Arsenal() {}

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ferroworks.ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ferroworks.ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Ferroworks.ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, Ferroworks.ID);

    /** In the order of the creative tab. */
    public static final List<DeferredItem<?>> TAB = new ArrayList<>();
    public static final Map<Gun, DeferredItem<GunItem>> GUNS = new EnumMap<>(Gun.class);
    /** Ammunition that only players use. Magazines are in {@link Content#AMMO}, because turrets take them as well. */
    private static final Map<DeferredItem<Item>, Ammo> AMMO = new LinkedHashMap<>();
    public static final Map<ThrownItem.Kind, DeferredItem<ThrownItem>> THROWN = new EnumMap<>(ThrownItem.Kind.class);

    /** What is left in a gun of the last magazine, and the game time at which it can shoot again. */
    public record Loaded(Item ammo, int rounds, long ready) {
        public static final Loaded NOTHING = new Loaded(Items.AIR, 0, 0);
        static final Codec<Loaded> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("ammo").forGetter(Loaded::ammo), Codec.INT.fieldOf("rounds").forGetter(Loaded::rounds),
                Codec.LONG.fieldOf("ready").forGetter(Loaded::ready)).apply(i, Loaded::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Loaded> STREAM = StreamCodec.composite(
                ByteBufCodecs.registry(Registries.ITEM), Loaded::ammo, ByteBufCodecs.VAR_INT, Loaded::rounds, ByteBufCodecs.VAR_LONG, Loaded::ready, Loaded::new);
    }

    public static final Supplier<DataComponentType<Loaded>> LOADED = COMPONENTS.registerComponentType("loaded",
            b -> b.persistent(Loaded.CODEC).networkSynchronized(Loaded.STREAM));

    public static final Supplier<EntityType<Rocket>> ROCKET = ENTITIES.register("rocket", () -> EntityType.Builder.<Rocket>of(Rocket::new, MobCategory.MISC)
            .sized(0.3F, 0.3F).clientTrackingRange(8).updateInterval(5).build("rocket"));
    public static final Supplier<EntityType<Thrown>> THROWN_ENTITY = ENTITIES.register("thrown", () -> EntityType.Builder.<Thrown>of(Thrown::new, MobCategory.MISC)
            .sized(0.25F, 0.25F).clientTrackingRange(6).updateInterval(10).build("thrown"));
    public static final Supplier<EntityType<PoisonCloud>> CLOUD = ENTITIES.register("poison_cloud", () -> EntityType.Builder.<PoisonCloud>of(PoisonCloud::new, MobCategory.MISC)
            .sized(1, 1).clientTrackingRange(6).updateInterval(Integer.MAX_VALUE).fireImmune().build("poison_cloud"));

    /** The streak of a bullet. Its speed is the way it flies in total. */
    public static final Supplier<SimpleParticleType> TRACER = PARTICLES.register("tracer", () -> new SimpleParticleType(true));
    /** The flash in front of a gun. */
    public static final Supplier<SimpleParticleType> FLASH = PARTICLES.register("flash", () -> new SimpleParticleType(true));

    static {
        for (Gun g : Gun.values()) {
            GUNS.put(g, ITEMS.register(g.name().toLowerCase(Locale.ROOT), () -> new GunItem(new Item.Properties().stacksTo(1), g)));
        }
        TAB.addAll(GUNS.values());
        ammo("shotgun_shells", new Ammo(Ammo.Type.SHELLS, 10, 5, 12, 0, 0, 0));
        ammo("piercing_shells", new Ammo(Ammo.Type.SHELLS, 10, 8, 16, 0, 0, 0));
        ammo("rocket", new Ammo(Ammo.Type.ROCKET, 1, 0, 1, 1.5, 200, 3));
        ammo("explosive_rocket", new Ammo(Ammo.Type.ROCKET, 1, 50, 1, 6, 100, 5));
        ammo("flame_fuel", new Ammo(Ammo.Type.FUEL, 100, 12, 1, 0, 0, 0));
        TAB.addAll(AMMO.keySet());
        for (ThrownItem.Kind k : ThrownItem.Kind.values()) {
            THROWN.put(k, ITEMS.register(k.name().toLowerCase(Locale.ROOT), () -> new ThrownItem(new Item.Properties().stacksTo(16), k)));
        }
        TAB.addAll(THROWN.values());
        TAB.add(ITEMS.registerSimpleItem("explosives"));
    }

    private static void ammo(String name, Ammo a) {
        AMMO.put(ITEMS.registerSimpleItem(name), a);
    }

    /** What a gun makes of this item, or null when it is no ammunition. */
    public static Ammo ammo(Item item) {
        for (Map.Entry<DeferredItem<Item>, Ammo> e : AMMO.entrySet()) if (e.getKey().get() == item) return e.getValue();
        for (Map.Entry<DeferredItem<Item>, Integer> e : Content.AMMO.entrySet()) {
            if (e.getKey().get() == item) return new Ammo(Ammo.Type.MAGAZINE, ferroworks.core.node.Turret.ROUNDS, e.getValue(), 1, 0, 0, 0);
        }
        return null;
    }

    /** The simplest ammunition of a type. */
    static Item plain(Ammo.Type type) {
        if (type == Ammo.Type.MAGAZINE) return Content.AMMO.keySet().iterator().next().get();
        return AMMO.entrySet().stream().filter(e -> e.getValue().type() == type).findFirst().orElseThrow().getKey().get();
    }

    public static void register(IEventBus bus) {
        for (DeferredRegister<?> r : List.of(ITEMS, COMPONENTS, ENTITIES, PARTICLES)) r.register(bus);
    }
}
