package ferroworks.mod.link;

import ferroworks.core.Factory;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.core.power.Coupler;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** What cables of other mods see of an electric machine or a power coupler. */
final class EnergyLink implements IEnergyStorage {
    /** One unit of energy of other mods. A steam engine makes 450 of them in a tick. */
    static final int JOULES = 100;

    private final Factory f;
    private final long pos;

    EnergyLink(Factory f, long pos) {
        this.f = f;
        this.pos = pos;
    }

    private Node node() {
        return f.masterAt(pos);
    }

    @Override
    public int receiveEnergy(int max, boolean simulate) {
        long room = switch (node()) {
            case Coupler c -> c.gives() ? 0 : c.room();
            case Machine m -> m.intakeLimit() - m.intake();
            case null, default -> 0;
        };
        int n = (int) Math.min(max, room / JOULES);
        if (n <= 0) return 0;
        if (!simulate) {
            if (node() instanceof Coupler c) c.add((long) n * JOULES);
            else f.feed((Machine) node(), (long) n * JOULES);
        }
        return n;
    }

    @Override
    public int extractEnergy(int max, boolean simulate) {
        if (!(node() instanceof Coupler c) || !c.gives()) return 0;
        int n = (int) Math.max(0, Math.min(max, c.stored() / JOULES));
        if (!simulate) c.take((long) n * JOULES);
        return n;
    }

    @Override
    public int getEnergyStored() {
        return (int) switch (node()) {
            case Coupler c -> c.stored() / JOULES;
            case Machine m -> m.intake() / JOULES;
            case null, default -> 0;
        };
    }

    @Override
    public int getMaxEnergyStored() {
        return (int) switch (node()) {
            case Coupler c -> (c.stored() + c.room()) / JOULES;
            case Machine m -> m.intakeLimit() / JOULES;
            case null, default -> 0;
        };
    }

    @Override
    public boolean canExtract() {
        return node() instanceof Coupler c && c.gives();
    }

    @Override
    public boolean canReceive() {
        return node() instanceof Coupler c ? !c.gives() : node() instanceof Machine m && m.intakeLimit() > 0;
    }
}
