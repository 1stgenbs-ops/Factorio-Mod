package ferroworks.mod.link;

import ferroworks.core.Dir;
import ferroworks.core.Proto;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/** Opens the machines to the hoppers, pipes and cables of Minecraft and other mods. */
public final class Links {
    private Links() {}

    private static boolean hasFluids(Proto p) {
        // Big machines have input and output blocks for that.
        if (p.isControl()) return false;
        return switch (p.kind()) {
            case PIPE, TUNNEL, TANK, PUMP, PUMPJACK, BOILER, ENGINE, EXCHANGER, PORT, MOVER -> true;
            // For the acid that uranium needs.
            case DRILL -> !p.burner();
            default -> p.ports().size() > 0;
        };
    }

    private static boolean usesPower(Proto p) {
        return switch (p.kind()) {
            case ENGINE, TURBINE, REACTOR, EXCHANGER, SOLAR -> false;
            case CASING -> true;
            default -> p.isHall() || p.watts() > 0 && !p.burner();
        };
    }

    public static void register(RegisterCapabilitiesEvent e) {
        for (DeferredBlock<MachineBlock> b : Content.MACHINES.values()) {
            Proto p = b.get().proto;
            if (p.isFlat()) {
                e.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, entity, side) ->
                        level instanceof ServerLevel s ? new BeltLink(FactoryLevel.get(s).factory, pos.asLong()) : null, b.get());
            } else if (NodeMenu.hasSlots(p) || p.kind() == Proto.Kind.PORT) {
                e.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, entity, side) ->
                        level instanceof ServerLevel s ? new ItemLink(FactoryLevel.get(s).factory, pos.asLong()) : null, b.get());
            }
            if (usesPower(p)) {
                e.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, entity, side) ->
                        level instanceof ServerLevel s ? new EnergyLink(FactoryLevel.get(s).factory, pos.asLong()) : null, b.get());
            }
            if (hasFluids(p)) {
                e.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, entity, side) ->
                        level instanceof ServerLevel s ? FluidLink.of(FactoryLevel.get(s).factory, pos.asLong(), side == null ? null : Dir.valueOf(side.name())) : null, b.get());
            }
        }
    }
}
