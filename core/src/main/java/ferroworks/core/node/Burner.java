package ferroworks.core.node;

import ferroworks.core.Factory;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Fuel slot of a machine that burns things. */
public final class Burner {
    /** Automation tops fuel up to this many items for each machine. Players can add a full stack. */
    static final int AUTO_FUEL = 5;

    public int item;
    public int count;
    /** Joules left from the item that is burning, and what it had at first. */
    public long energy, energyMax;

    /** Burns up to {@code joules} and returns how much was available. */
    public long use(Factory f, Node owner, long joules) {
        while (energy < joules && count > 0) {
            energyMax = f.catalog.fuel(item);
            energy += energyMax;
            if (--count == 0) item = 0;
            owner.changed();
        }
        long used = Math.min(energy, joules);
        energy -= used;
        return used;
    }

    public boolean empty() {
        return energy <= 0 && count == 0;
    }

    public int accepts(Factory f, int fuel) {
        return accepts(f, fuel, 1);
    }

    /** @param machines how many small machines burn it together */
    public int accepts(Factory f, int fuel, int machines) {
        if (f.catalog.fuel(fuel) == 0 || count > 0 && item != fuel) return 0;
        return Math.max(0, AUTO_FUEL * machines - count);
    }

    public void insert(int fuel, int n) {
        item = fuel;
        count += n;
    }

    void save(Factory f, DataOutput out) throws IOException {
        Node.saveItem(f, out, item);
        out.writeInt(count);
        out.writeLong(energy);
        out.writeLong(energyMax);
    }

    void load(Factory f, DataInput in) throws IOException {
        item = Node.loadItem(f, in);
        count = in.readInt();
        energy = in.readLong();
        energyMax = in.readLong();
    }
}
