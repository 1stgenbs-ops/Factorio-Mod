package ferroworks.mod.test;

import ferroworks.mod.Ferroworks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.HashMap;
import java.util.Map;

/** Plays the machines of other mods in tests: in development a sponge is a tank and a lodestone a battery. */
@EventBusSubscriber(modid = Ferroworks.ID, bus = EventBusSubscriber.Bus.MOD)
final class Strangers {
    private Strangers() {}

    static final Map<BlockPos, FluidTank> TANKS = new HashMap<>();
    static final Map<BlockPos, EnergyStorage> BATTERIES = new HashMap<>();

    @SubscribeEvent
    static void register(RegisterCapabilitiesEvent e) {
        if (FMLEnvironment.production) return;
        e.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, entity, side) -> TANKS.get(pos), Blocks.SPONGE);
        e.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, entity, side) -> BATTERIES.get(pos), Blocks.LODESTONE);
    }
}
