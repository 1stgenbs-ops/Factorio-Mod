package ferroworks.mod.compat;

import com.mojang.datafixers.util.Pair;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.worldgen.WildLand;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Noises;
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
import java.util.function.Supplier;

/**
 * Gives our biomes a place in the world. TerraBlender divides the world into regions. In ours the Ashen Craters replace
 * dry land, the Rust Flats replace plains and the Tar Basin replaces swamps and dark forests.
 */
public final class TerraBlenderCompat {
    private static final int WEIGHT = 6;

    private TerraBlenderCompat() {}

    public static void init(IEventBus bus) {
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            Regions.register(new Wild());
            SurfaceRuleManager.addSurfaceRules(SurfaceRuleManager.RuleCategory.OVERWORLD, Ferroworks.ID, ground());
        }));
    }

    private static final class Wild extends Region {
        private Wild() {
            super(Ferroworks.id("overworld"), RegionType.OVERWORLD, WEIGHT);
        }

        @Override
        public void addBiomes(Registry<Biome> registry, Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> mapper) {
            addModifiedVanillaOverworldBiomes(mapper, b -> {
                List.of(Biomes.DESERT, Biomes.BADLANDS, Biomes.ERODED_BADLANDS, Biomes.SAVANNA, Biomes.SAVANNA_PLATEAU,
                    Biomes.WINDSWEPT_HILLS, Biomes.WINDSWEPT_GRAVELLY_HILLS).forEach(old -> b.replaceBiome(old, WildLand.ASHEN_CRATERS));
                List.of(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS).forEach(old -> b.replaceBiome(old, WildLand.RUST_FLATS));
                List.of(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.DARK_FOREST).forEach(old -> b.replaceBiome(old, WildLand.TAR_BASIN));
            });
        }
    }

    private static SurfaceRules.RuleSource ground() {
        SurfaceRules.RuleSource ash = state(Content.ASH), ashRock = state(Content.ASH_ROCK), soil = state(Content.RUST_SOIL), rustRock = state(Content.RUST_ROCK);
        SurfaceRules.RuleSource oily = state(Content.OILY_GROUND), mud = SurfaceRules.state(Blocks.MUD.defaultBlockState());
        SurfaceRules.ConditionSource flat = SurfaceRules.not(SurfaceRules.steep());
        return SurfaceRules.ifTrue(SurfaceRules.abovePreliminarySurface(), SurfaceRules.sequence(
                // Ash that the wind has blown together, on grey rock. Falling ash needs something below.
                in(WildLand.ASHEN_CRATERS, SurfaceRules.ifTrue(flat, SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.ON_CEILING, ashRock), ash)), ashRock),
                // Bare rock shows through the soil in places.
                in(WildLand.RUST_FLATS, SurfaceRules.ifTrue(flat, SurfaceRules.sequence(
                        SurfaceRules.ifTrue(SurfaceRules.noiseCondition(Noises.SURFACE, 0.22), rustRock), soil)), rustRock),
                in(WildLand.TAR_BASIN, SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.noiseCondition(Noises.SURFACE, -0.05), oily), mud), mud)));
    }

    /** One material on top and another one below, and where the first one leaves something out. */
    private static SurfaceRules.RuleSource in(ResourceKey<Biome> biome, SurfaceRules.RuleSource top, SurfaceRules.RuleSource below) {
        return SurfaceRules.ifTrue(SurfaceRules.isBiome(biome), SurfaceRules.sequence(SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, top),
                SurfaceRules.ifTrue(SurfaceRules.UNDER_FLOOR, below), SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, below)));
    }

    private static SurfaceRules.RuleSource state(Supplier<? extends Block> block) {
        return SurfaceRules.state(block.get().defaultBlockState());
    }
}
