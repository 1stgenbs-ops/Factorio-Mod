package ferroworks.mod.worldgen;

import ferroworks.mod.Ferroworks;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

/** Grey land full of craters. What lies in it is written in data files; here is only its name. */
public final class AshenCraters {
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, Ferroworks.id("ashen_craters"));

    private AshenCraters() {}
}
