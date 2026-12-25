package ferroworks.bridges.mekanism;

import ferroworks.mod.Content;
import ferroworks.mod.block.MachineBlock;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Steam and sulfuric acid are chemicals for Mekanism and run through its pressurized tubes. This joins them with our
 * pipes. The exchange of uranium is written as recipes.
 */
public final class MekanismBridge {
    private MekanismBridge() {}

    public static final BlockCapability<IChemicalHandler, Direction> CHEMICALS =
            BlockCapability.createSided(ResourceLocation.fromNamespaceAndPath("mekanism", "chemical_handler"), IChemicalHandler.class);

    public static void init(IEventBus bus) {
        bus.addListener(MekanismBridge::register);
    }

    private static void register(RegisterCapabilitiesEvent e) {
        for (DeferredBlock<MachineBlock> b : Content.MACHINES.values()) {
            if (!e.isBlockRegistered(Capabilities.FluidHandler.BLOCK, b.get())) continue;
            e.registerBlock(CHEMICALS, (level, pos, state, entity, side) -> {
                IFluidHandler pipe = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, state, entity, side);
                return pipe == null ? null : new PipeAsTube(pipe);
            }, b.get());
        }
        for (Block b : BuiltInRegistries.BLOCK) {
            if (b instanceof MachineBlock || !e.isBlockRegistered(CHEMICALS, b)) continue;
            e.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, entity, side) -> {
                // Only our pipes shall see this. The pipes of others would try to join it too.
                if (side == null || !(level.getBlockState(pos.relative(side)).getBlock() instanceof MachineBlock)) return null;
                IChemicalHandler tube = level.getCapability(CHEMICALS, pos, state, entity, side);
                return tube == null ? null : new TubeAsPipe(tube);
            }, b);
        }
    }
}
