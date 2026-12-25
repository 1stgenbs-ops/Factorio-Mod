package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Research;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Uses up science packs to work on the current technology. A big one is worth several. */
public final class Lab extends Machine implements Big {
    /** Inserters stop here for each lab that it is worth; players can put in more. */
    private static final int WANTED = 2;

    private final Factory f;
    private final int[] count;
    /** What is left of an opened pack of each kind, in parts of {@link Research#UNIT}. It fits any technology. */
    private final long[] opened;
    /** Only for big ones. */
    private final Body body;

    public Lab(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        count = new int[f.catalog.packs.length];
        opened = new long[count.length];
        body = proto.shape() == null ? null : new Body(this);
        tune();
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public void reshaped() {
        tune();
        changed();
    }

    @Override
    public boolean shut() {
        return body != null;
    }

    @Override
    protected int cardMachines() {
        return body == null ? 1 : body.units();
    }

    public int count(int kind) {
        return count[kind];
    }

    /** Direct access for the machine screen. */
    public void set(int kind, int n) {
        count[kind] = n;
        changed();
    }

    /** Thousandths of the packs in use that are left, for the screen. */
    public int left() {
        long max = 0;
        for (long o : opened) max = Math.max(max, o);
        return (int) (max * 1000 / Research.UNIT);
    }

    /** A science pack that the current technology needs and that is not here, or 0. */
    public int missing() {
        Research.Tech t = f.research.current();
        for (int i = 0; t != null && i < count.length; i++) {
            if (t.packs()[i] > 0 && (opened[i] + count[i] * Research.UNIT) / t.packs()[i] == 0) return f.catalog.packs[i];
        }
        return 0;
    }

    /** Thousandths of the work of a simple lab that it does while it has packs and power. */
    public long strength() {
        return net == null || net.satisfaction == 0 ? 0 : (long) proto.speed() * cardMachines() * (100 + f.research.labBonus()) / 100 * cardSpeed() / 1000 * (1000 + cardExtra()) / 1000;
    }

    @Override
    public int accepts(int item) {
        for (int i = 0; i < count.length; i++) if (f.catalog.packs[i] == item) return Math.max(0, WANTED * cardMachines() - count[i]);
        return 0;
    }

    @Override
    public void insert(int item, int n) {
        for (int i = 0; i < count.length; i++) if (f.catalog.packs[i] == item) count[i] += n;
        changed();
    }

    @Override
    public void tick(Factory f) {
        if (body != null && !body.complete()) {
            rest(Status.INCOMPLETE);
            return;
        }
        Research.Tech t = f.research.current();
        if (t == null) {
            rest(Status.NO_RESEARCH);
            return;
        }
        long most = f.research.remaining();
        for (int i = 0; i < count.length; i++) {
            if (t.packs()[i] > 0) most = Math.min(most, (opened[i] + count[i] * Research.UNIT) / t.packs()[i]);
        }
        if (most == 0) {
            rest(body == null || body.hasPort(false) ? Status.NO_INPUT : Status.NO_INPUT_BLOCK);
            return;
        }
        long speed = (long) work(f) * proto.speed() * cardMachines() / FULL * (100 + f.research.labBonus()) / 100 * cardSpeed() / 1000;
        long parts = Math.min(most, speed * Research.UNIT / (t.seconds() * 20_000L));
        if (parts == 0) return;
        for (int i = 0; i < count.length; i++) {
            opened[i] -= parts * t.packs()[i];
            boolean took = false;
            while (opened[i] < 0) {
                opened[i] += Research.UNIT;
                count[i]--;
                took = true;
            }
            if (took) changed();
        }
        f.research.advance(Math.min(f.research.remaining(), parts * (1000 + cardExtra()) / 1000));
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        super.drops(f, sink);
        for (int i = 0; i < count.length; i++) if (count[i] > 0) sink.accept(f.catalog.packs[i], count[i]);
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeInt(count.length);
        for (int i = 0; i < count.length; i++) {
            saveItem(f, out, f.catalog.packs[i]);
            out.writeInt(count[i]);
            out.writeLong(opened[i]);
        }
        if (body != null) body.save(out);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        for (int n = in.readInt(); n > 0; n--) {
            int item = loadItem(f, in), c = in.readInt();
            long o = in.readLong();
            for (int i = 0; i < count.length; i++) {
                if (f.catalog.packs[i] != item) continue;
                count[i] = c;
                opened[i] = o;
            }
        }
        if (body != null) body.load(in, version);
    }
}
