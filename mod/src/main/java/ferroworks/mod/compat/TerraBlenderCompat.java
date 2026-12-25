package ferroworks.mod.compat;

import com.mojang.datafixers.util.Pair;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.worldgen.AshenCraters;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import terrablender.api.Region;
import terrablender.api.RegionType;
import terrablender.api.Regions;
import terrablender.api.SurfaceRuleManager;

import java.util.List;
import java.util.function.Consumer;

/** Gives the Ashen Craters a place in the world. TerraBlender divides the world into regions, and in ours they replace dry land. */
public final class TerraBlenderCompat {
    private static final int WEIGHT = 6;

    private TerraBlenderCompat() {}

    public static void init(IEventBus bus) {
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            Regions.register(new Dry());
            SurfaceRuleManager.addSurfaceRules(SurfaceRuleManager.RuleCategory.OVERWORLD, Ferroworks.ID, ground());
        }));
    }

    private static final class Dry extends Region {
        private Dry() {
            super(Ferroworks.id("overworld"), RegionType.OVERWORLD, WEIGHT);
        }

        @Override
        public void addBiomes(Registry<Biome> registry, Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> mapper) {
            addModifiedVanillaOverworldBiomes(mapper, b -> List.of(Biomes.DESERT, Biomes.BADLANDS, Biomes.ERODED_BADLANDS, Biomes.SAVANNA, Biomes.SAVANNA_PLATEAU,
                    Biomes.WINDSWEPT_HILLS, Biomes.WINDSWEPT_GRAVELLY_HILLS).forEach(old -> b.replaceBiome(old, AshenCraters.BIOME)));
        }
    }

    /** Ash that the wind has blown together, on grey rock. */
    private static SurfaceRules.RuleSource ground() {
        SurfaceRules.RuleSource ash = SurfaceRules.state(Content.ASH.get().defaultBlockState()), rock = SurfaceRules.state(Content.ASH_ROCK.get().defaultBlockState());
        return SurfaceRules.ifTrue(SurfaceRules.isBiome(AshenCraters.BIOME), SurfaceRules.ifTrue(SurfaceRules.abovePreliminarySurface(), SurfaceRules.sequence(
                // Falling ash needs something below.
                SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, SurfaceRules.ifTrue(SurfaceRules.not(SurfaceRules.steep()),
                        SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.ON_CEILING, rock), ash))),
                SurfaceRules.ifTrue(SurfaceRules.UNDER_FLOOR, rock),
                SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, rock))));
    }
}
