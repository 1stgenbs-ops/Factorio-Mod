package ferroworks.mod.worldgen;

import ferroworks.mod.Ferroworks;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

/** The names of our biomes. What lies in them is written in data files. */
public final class WildLand {
    /** Grey land full of craters, where uranium is richer. */
    public static final ResourceKey<Biome> ASHEN_CRATERS = key("ashen_craters");
    /** Orange plains with large patches of iron and copper, where next to nothing cleans the air. */
    public static final ResourceKey<Biome> RUST_FLATS = key("rust_flats");
    /** Black pools and dead trees, with much oil. */
    public static final ResourceKey<Biome> TAR_BASIN = key("tar_basin");

    private WildLand() {}

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, Ferroworks.id(name));
    }
}
