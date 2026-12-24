package ferroworks.mod.link;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.power.Coupler;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.Map;
import java.util.WeakHashMap;

/** Hands the power that couplers give away to the cables and machines of other mods next to them. */
public final class Wiring {
    private final ServerLevel level;
    private final Factory f;
    /** For every coupler what is on each of its sides. */
    private final Map<Coupler, BlockCapabilityCache<IEnergyStorage, Direction>[]> sides = new WeakHashMap<>();

    public Wiring(ServerLevel level, Factory f) {
        this.level = level;
        this.f = f;
    }

    public void tick() {
        for (Coupler c : f.couplers()) {
            if (!c.gives() || c.stored() < EnergyLink.JOULES) continue;
            var around = sides.computeIfAbsent(c, this::look);
            for (int i = 0; i < around.length; i++) {
                // The first side takes turns, so that every neighbour gets its share.
                int d = (int) ((i + f.time()) % around.length);
                if (f.at(Pos.step(c.pos, Dir.ALL[d])) != null) continue;
                IEnergyStorage other = around[d].getCapability();
                if (other == null || !other.canReceive()) continue;
                int sent = other.receiveEnergy((int) (c.stored() / EnergyLink.JOULES), false);
                c.take((long) sent * EnergyLink.JOULES);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private BlockCapabilityCache<IEnergyStorage, Direction>[] look(Coupler c) {
        BlockCapabilityCache<IEnergyStorage, Direction>[] around = new BlockCapabilityCache[Dir.ALL.length];
        for (Dir d : Dir.ALL) {
            around[d.ordinal()] = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, BlockPos.of(Pos.step(c.pos, d)),
                    MachineBlock.direction(d.opposite()));
        }
        return around;
    }
}
