package ferroworks.mod.research;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.core.Research;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Something to research, from {@code data/<pack>/ferroworks/technology}.
 *
 * @param science  science packs per unit
 * @param seconds  time per unit in one lab
 * @param labSpeed how much faster all labs get, in percent
 * @param damage   how much harder all turrets hit, in percent
 * @param speed    how much faster robots fly, in percent
 * @param cargo    how many more items each robot carries
 * @param mining   how much more drills and pumpjacks get out of the ground, in percent
 * @param endless  true when it can be researched again and again, for half as much more each time
 * @param unlocks  items that cannot be made before
 * @param recipes  machine recipes that cannot be used before
 */
public record Technology(Item icon, List<ResourceLocation> requires, Map<Item, Integer> science, int units, int seconds,
                         int labSpeed, int damage, int speed, int cargo, int mining, boolean endless, List<Item> unlocks, List<ResourceLocation> recipes) {
    public static final ResourceKey<Registry<Technology>> REGISTRY = ResourceKey.createRegistryKey(Ferroworks.id("technology"));

    public static final Codec<Technology> CODEC = RecordCodecBuilder.create(i -> i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("icon").forGetter(Technology::icon),
            ResourceLocation.CODEC.listOf().optionalFieldOf("requires", List.of()).forGetter(Technology::requires),
            Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(), Codec.intRange(1, 100)).fieldOf("science").forGetter(Technology::science),
            Codec.intRange(1, 1_000_000).fieldOf("units").forGetter(Technology::units),
            Codec.intRange(1, 3600).fieldOf("seconds").forGetter(Technology::seconds),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("lab_speed", 0).forGetter(Technology::labSpeed),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("turret_damage", 0).forGetter(Technology::damage),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("robot_speed", 0).forGetter(Technology::speed),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("robot_cargo", 0).forGetter(Technology::cargo),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("mining", 0).forGetter(Technology::mining),
            Codec.BOOL.optionalFieldOf("endless", false).forGetter(Technology::endless),
            BuiltInRegistries.ITEM.byNameCodec().listOf().optionalFieldOf("unlocks", List.of()).forGetter(Technology::unlocks),
            ResourceLocation.CODEC.listOf().optionalFieldOf("recipes", List.of()).forGetter(Technology::recipes)
    ).apply(i, Technology::new));

    /** Fills in all technologies of the loaded datapacks, cheap ones first. */
    public static void load(Research r, RegistryAccess registries) {
        Registry<Technology> all = registries.registryOrThrow(REGISTRY);
        r.setTechs(all.holders()
                .map(h -> h.value().toCore(h.key().location()))
                .sorted(java.util.Comparator.comparingLong((Research.Tech t) -> (long) t.units() * java.util.Arrays.stream(t.packs()).sum())
                        .thenComparing(Research.Tech::name)).toList());
    }

    private Research.Tech toCore(ResourceLocation id) {
        return new Research.Tech(id.toString(), requires.stream().map(ResourceLocation::toString).toList(),
                Content.PACKS.stream().mapToInt(p -> science.getOrDefault(p.get(), 0)).toArray(), units, seconds, labSpeed, damage, speed, cargo, mining, endless,
                Stream.concat(unlocks.stream().map(BuiltInRegistries.ITEM::getKey), recipes.stream()).map(ResourceLocation::toString).toList());
    }

    public static Component title(String id) {
        return Component.translatable("technology." + id.replace(':', '.').replace('/', '.'));
    }

    /** With the level that comes next, when there are several. */
    public static Component title(Research r, Research.Tech t) {
        return title(t, r.level(t.name()) + 1);
    }

    public static Component title(Research.Tech t, int level) {
        return t.endless() ? Component.translatable("message.ferroworks.research.level", title(t.name()), level) : title(t.name());
    }
}
