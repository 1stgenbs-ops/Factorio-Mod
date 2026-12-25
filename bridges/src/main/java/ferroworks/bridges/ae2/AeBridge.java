package ferroworks.bridges.ae2;

import appeng.api.AECapabilities;
import ferroworks.core.Proto;
import ferroworks.mod.Content;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/** Lets the pattern providers of Applied Energistics 2 use our machines the way they use a molecular assembler. */
public final class AeBridge {
    private AeBridge() {}

    public static void init(IEventBus bus) {
        bus.addListener(AeBridge::register);
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) Orders.of(level).tick(level);
        });
    }

    private static void register(RegisterCapabilitiesEvent e) {
        for (DeferredBlock<MachineBlock> b : Content.MACHINES.values()) {
            Proto p = b.get().proto;
            boolean makes = p.kind() == Proto.Kind.CRAFTER || p.kind() == Proto.Kind.FURNACE;
            // Larger machines also take their orders at an input block.
            if (!makes && !(p.kind() == Proto.Kind.PORT && p.supply() == 0)) continue;
            e.registerBlock(AECapabilities.CRAFTING_MACHINE, (level, pos, state, entity, side) ->
                    level instanceof ServerLevel s && side != null ? new Maker(s, pos.immutable(), side) : null, b.get());
        }
    }
}
