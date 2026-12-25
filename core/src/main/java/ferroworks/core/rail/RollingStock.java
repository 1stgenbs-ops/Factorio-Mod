package ferroworks.core.rail;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.node.Burner;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Node;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * One locomotive, cargo wagon or fluid wagon on the rails. It is no block: it stands on a rail and moves along the
 * track. Cargo wagons are chests with 40 slots, locomotives burn fuel, and fluid wagons hold 25 units of one fluid.
 */
public final class RollingStock extends Chest {
    /** Thousandths of a unit in one unit of fluid, as in {@link ferroworks.core.fluid.FluidNode}. */
    public static final long UNIT = 1000;

    public Train train;
    /** The rail that it stands on. */
    public long cell;
    /** The rail that it came from, or 0. Together with the cell this tells which way it looks. */
    public long prev;
    /** Fuel of a locomotive. */
    public final Burner burner;
    /** Fluid wagon: what is in it, in thousandths of a unit, and which fluid. */
    public long fluidAmount;
    public int fluid;

    RollingStock(Factory f, long id, Proto proto, long cell, Dir dir, Train train) {
        super(f, id, proto, cell, dir);
        this.cell = cell;
        this.train = train;
        burner = proto.kind() == Proto.Kind.LOCOMOTIVE ? new Burner() : null;
    }

    public boolean locomotive() {
        return proto.kind() == Proto.Kind.LOCOMOTIVE;
    }

    public boolean cargo() {
        return proto.kind() == Proto.Kind.CARGO_WAGON;
    }

    public boolean fluidWagon() {
        return proto.kind() == Proto.Kind.FLUID_WAGON;
    }

    /** How much fluid fits in a fluid wagon, in thousandths of a unit. */
    public long capacity() {
        return proto.supply() * UNIT;
    }

    /** True while the train stands still at a train stop, so that inserters and pumps can reach it. */
    public boolean parked() {
        return train.parked();
    }

    @Override
    public int accepts(int id) {
        if (burner != null) return burner.accepts(train.factory(), id);
        return cargo() && parked() ? super.accepts(id) : 0;
    }

    @Override
    public void insert(int id, int n) {
        if (burner != null) {
            burner.insert(id, n);
            changed();
            return;
        }
        super.insert(id, n);
        train.touched();
    }

    @Override
    public int offers(java.util.function.IntPredicate wanted) {
        return cargo() && parked() ? super.offers(wanted) : 0;
    }

    @Override
    public int extract(int id, int max) {
        int n = cargo() && parked() ? super.extract(id, max) : 0;
        if (n > 0) train.touched();
        return n;
    }

    @Override
    public void set(int slot, int id, int n) {
        super.set(slot, id, n);
        train.touched();
    }

    /** True when every slot holds a full stack. */
    public boolean full() {
        for (int i = 0; i < item.length; i++) {
            if (count[i] == 0 || count[i] < train.factory().catalog.stackSize(item[i])) return false;
        }
        return true;
    }

    public boolean empty() {
        for (int c : count) if (c > 0) return false;
        return true;
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        super.drops(f, sink);
        if (burner != null && burner.count > 0) sink.accept(burner.item, burner.count);
    }

    void saveStock(Factory f, DataOutput out) throws IOException {
        out.writeLong(cell);
        out.writeLong(prev);
        if (burner != null) {
            Node.saveItem(f, out, burner.item);
            out.writeInt(burner.count);
            out.writeLong(burner.energy);
            out.writeLong(burner.energyMax);
        } else if (cargo()) {
            super.save(f, out);
        } else {
            out.writeUTF(fluid == 0 ? "" : f.catalog.fluids.name(fluid));
            out.writeLong(fluidAmount);
        }
    }

    void loadStock(Factory f, DataInput in) throws IOException {
        cell = in.readLong();
        prev = in.readLong();
        if (burner != null) {
            burner.item = Node.loadItem(f, in);
            burner.count = in.readInt();
            burner.energy = in.readLong();
            burner.energyMax = in.readLong();
        } else if (cargo()) {
            super.load(f, in, 13);
        } else {
            String name = in.readUTF();
            fluid = name.isEmpty() ? 0 : f.catalog.fluids.id(name);
            fluidAmount = in.readLong();
        }
    }
}
