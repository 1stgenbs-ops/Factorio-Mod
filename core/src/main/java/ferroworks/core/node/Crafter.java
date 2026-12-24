package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Recipe;
import ferroworks.core.Stack;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Assemblers, which need a chosen recipe, and furnaces, which pick one from what they are given. Also the control
 * block of a larger machine, which works with the strength of all machines in it, see {@link ferroworks.core.Halls}.
 */
public final class Crafter extends Machine {
    /** Room for each fluid, in thousandths of a unit. */
    private static final long BOX = 300 * FluidNode.UNIT;

    private final Factory f;
    private Recipe recipe;
    private int[] in = {}, out = {};
    /** Out of {@link #needed}; the ingredients of the running craft are already used up. */
    private long progress;
    private boolean running;
    /** Thousandths. */
    private int speed;
    /** The control block this machine works for, or null. Meanwhile its own recipe and items wait inside it. */
    private Crafter control;
    /** Control blocks: the machines that work for it. Empty while something is missing. */
    private List<Crafter> machines = List.of();
    private List<Port> ports = List.of();
    /** First the ways in, then the ways out, see {@link Proto.Ports}. */
    private final Box[] boxes;

    public Crafter(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        speed = proto.speed();
        Proto.Ports p = proto.ports();
        boxes = p.size() == 0 ? Box.NONE : new Box[p.size()];
        for (int i = 0; i < boxes.length; i++) {
            boolean in = i < p.in().size();
            boxes[i] = Box.of(this, in ? Box.Flow.IN : Box.Flow.OUT, BOX, Box.CLOSED, in ? p.in().get(i) : p.out().get(i - p.in().size()));
        }
    }

    // ---- Fluids ----

    @Override
    public Box[] boxes() {
        return boxes;
    }

    /** The box for a fluid of the recipe. */
    private Box in(Recipe r, int i) {
        int ways = proto.ports().in().size();
        if (r.fluidIn()[i].item() == f.catalog.fluids.id("water")) return boxes[ways - 1];
        return boxes[i > 0 && r.fluidIn()[0].item() == f.catalog.fluids.id("water") ? i - 1 : i];
    }

    private Box out(int i) {
        return boxes[proto.ports().in().size() + i];
    }

    /** False for a recipe with more fluids than the machine has openings. */
    public boolean handles(Recipe r) {
        return r.fluidIn().length <= proto.ports().in().size() && r.fluidOut().length <= proto.ports().out().size();
    }

    private void setUpBoxes(Recipe r) {
        if (boxes.length == 0) return;
        f.loosenFluids();
        int[] only = new int[boxes.length];
        Arrays.fill(only, Box.CLOSED);
        if (r != null) {
            for (int i = 0; i < r.fluidIn().length; i++) only[Arrays.asList(boxes).indexOf(in(r, i))] = r.fluidIn()[i].item();
            for (int i = 0; i < r.fluidOut().length; i++) only[proto.ports().in().size() + i] = r.fluidOut()[i].item();
        }
        for (int i = 0; i < boxes.length; i++) boxes[i].use(only[i]);
        f.watcher.portsChanged(this);
    }

    // ---- Larger machines ----

    @Override
    public Node master() {
        return control == null ? this : control;
    }

    @Override
    public boolean shut() {
        return control != null || proto.isControl();
    }

    public List<Crafter> machines() {
        return machines;
    }

    public int speed() {
        return speed;
    }

    public boolean canJoin(Crafter c) {
        return !proto.isControl() && burner == null && proto.kind() == c.proto.kind() && proto.category().equals(c.proto.category());
    }

    /** Lets these machines work as one: a fifth faster together than alone, for a fifth less power. */
    public void form(List<Crafter> with) {
        machines = with;
        long watts = 0;
        speed = 0;
        for (Crafter m : with) {
            m.control = this;
            m.changed();
            watts += m.proto.watts();
            speed += m.proto.speed();
        }
        speed = speed * 6 / 5;
        watts = watts * 4 / 5;
        setPower(watts, watts / 30);
        changed();
    }

    /** Sets the ports of this machine. Those it had before are shut. */
    public void open(List<Port> now) {
        for (Port p : ports) p.join(null);
        ports = now;
        for (Port p : now) p.join(this);
    }

    private boolean hasPort(boolean gives) {
        for (Port p : ports) if (p.gives() == gives) return true;
        return false;
    }

    /** Lets every machine work alone again and returns them. Those without a recipe go on with the common one. */
    public List<Crafter> dissolve() {
        List<Crafter> were = machines;
        for (Crafter m : were) {
            m.control = null;
            if (m.recipe == null && recipe != null) m.use(recipe);
            m.changed();
        }
        form(List.of());
        return were;
    }

    // ---- Recipe ----

    public boolean isFurnace() {
        return proto.kind() == Proto.Kind.FURNACE;
    }

    public Recipe recipe() {
        return recipe;
    }

    public int inputCount(int i) {
        return in[i];
    }

    public int outputCount(int i) {
        return out[i];
    }

    public boolean running() {
        return running;
    }

    private long needed() {
        return (long) recipe.timeMs() * 1000 * FULL;
    }

    /** 0 to 1000. */
    public int progress() {
        return running && recipe != null ? (int) (progress * 1000 / needed()) : 0;
    }

    /** Changes the recipe. Everything inside, including the ingredients of a running craft, goes to the sink. */
    public void setRecipe(Recipe r, ItemSink sink) {
        if (r == recipe) return;
        contents(sink);
        use(r);
        changed();
    }

    private void use(Recipe r) {
        if (r != null && !handles(r)) r = null;
        recipe = r;
        setUpBoxes(r);
        in = new int[r == null ? 0 : r.in().length];
        out = new int[r == null ? 0 : r.out().length];
        progress = 0;
        running = false;
    }

    private void contents(ItemSink sink) {
        if (recipe == null) return;
        for (int i = 0; i < in.length; i++) {
            int n = in[i] + (running ? recipe.in()[i].count() : 0);
            if (n > 0) sink.accept(recipe.in()[i].item(), n);
        }
        for (int i = 0; i < out.length; i++) if (out[i] > 0) sink.accept(recipe.out()[i].item(), out[i]);
    }

    private boolean isEmpty() {
        return !running && Arrays.stream(in).allMatch(n -> n == 0) && Arrays.stream(out).allMatch(n -> n == 0);
    }

    private Recipe smelting(int item) {
        for (Recipe r : f.catalog.inCategory(proto.category())) if (r.in()[0].item() == item && f.unlocked(r)) return r;
        return null;
    }

    @Override
    public int accepts(int item) {
        int n = acceptsIngredient(f.catalog.main(item));
        return n == 0 && burner != null ? burner.accepts(f, item) : n;
    }

    private int acceptsIngredient(int item) {
        Recipe r = recipe;
        if (isFurnace() && (r == null || r.in()[0].item() != item)) {
            if (r != null && !isEmpty()) return 0;
            r = smelting(item);
            return r == null ? 0 : limit(r, 0);
        }
        if (r == null) return 0;
        for (int i = 0; i < in.length; i++) {
            if (r.in()[i].item() == item) return Math.max(0, limit(r, i) - in[i]);
        }
        return 0;
    }

    /** Enough for the next two crafts, or more when crafts are so quick that inserters could not keep up. */
    private int limit(Recipe r, int i) {
        return r.in()[i].count() * (2 + craftsPerSecond(r));
    }

    private int craftsPerSecond(Recipe r) {
        return Math.min(20, speed / Math.max(1, r.timeMs()));
    }

    @Override
    public void insert(int item, int n) {
        int fuel = item;
        item = f.catalog.main(item);
        if (acceptsIngredient(item) == 0) {
            burner.insert(fuel, n);
        } else {
            if (isFurnace() && (recipe == null || recipe.in()[0].item() != item)) use(smelting(item));
            for (int i = 0; i < in.length; i++) {
                if (recipe.in()[i].item() == item) {
                    in[i] += n;
                    break;
                }
            }
        }
        changed();
    }

    @Override
    public int offers(IntPredicate wanted) {
        for (int i = 0; i < out.length; i++) {
            if (out[i] > 0 && wanted.test(recipe.out()[i].item())) return recipe.out()[i].item();
        }
        return 0;
    }

    @Override
    public int extract(int item, int max) {
        for (int i = 0; i < out.length; i++) {
            if (recipe.out()[i].item() != item || out[i] == 0) continue;
            int n = Math.min(max, out[i]);
            out[i] -= n;
            changed();
            return n;
        }
        return 0;
    }

    /** Direct access for the machine screen. */
    public void setInput(int i, int item, int n) {
        item = f.catalog.main(item);
        if (isFurnace() && n > 0 && (recipe == null || recipe.in()[0].item() != item)) {
            Recipe r = smelting(item);
            if (r == null) return;
            use(r);
        }
        if (i < in.length) in[i] = n;
        changed();
    }

    public void setOutput(int i, int n) {
        if (i < out.length) out[i] = n;
        changed();
    }

    /** Whether a player may put this item in an input slot. */
    public boolean allows(int i, int item) {
        item = f.catalog.main(item);
        if (isFurnace()) return smelting(item) != null && (recipe == null || recipe.in()[0].item() == item || isEmpty());
        return recipe != null && i < in.length && recipe.in()[i].item() == item;
    }

    private boolean outputFull() {
        for (int i = 0; i < out.length; i++) {
            Stack s = recipe.out()[i];
            int max = isFurnace() ? f.catalog.stackSize(s.item()) : s.count() * Math.max(2, craftsPerSecond(recipe));
            if (out[i] + s.count() > Math.max(max, s.count())) return true;
        }
        for (int i = 0; i < recipe.fluidOut().length; i++) {
            Stack s = recipe.fluidOut()[i];
            if (!out(i).segment.takes(s.item(), s.count() * FluidNode.UNIT)) return true;
        }
        return false;
    }

    private boolean start() {
        for (int i = 0; i < in.length; i++) if (in[i] < recipe.in()[i].count()) return false;
        Stack[] fluids = recipe.fluidIn();
        for (int i = 0; i < fluids.length; i++) if (in(recipe, i).segment.amount < fluids[i].count() * FluidNode.UNIT) return false;
        for (int i = 0; i < fluids.length; i++) in(recipe, i).segment.drain(fluids[i].count() * FluidNode.UNIT);
        for (int i = 0; i < in.length; i++) in[i] -= recipe.in()[i].count();
        running = true;
        changed();
        return true;
    }

    @Override
    public void tick(Factory f) {
        if (control != null) {
            rest(control.status);
            return;
        }
        if (proto.isControl() && machines.isEmpty()) {
            rest(Status.INCOMPLETE);
            return;
        }
        if (recipe == null) {
            // Furnaces choose by what they are given.
            rest(isFurnace() ? Status.NO_INPUT : Status.NO_RECIPE);
            return;
        }
        if (!running) {
            if (outputFull()) {
                rest(proto.isControl() && !hasPort(true) ? Status.NO_OUTPUT_BLOCK : Status.OUTPUT_FULL);
                return;
            }
            // A burner without fuel must not swallow its ingredients first.
            if (burner != null && burner.empty()) {
                rest(Status.NO_FUEL);
                return;
            }
            if (!start()) {
                rest(proto.isControl() && !hasPort(false) ? Status.NO_INPUT_BLOCK : Status.NO_INPUT);
                return;
            }
        }
        progress += (long) work(f) * speed * 50;
        long needed = needed();
        while (progress >= needed) {
            progress -= needed;
            running = false;
            for (int i = 0; i < out.length; i++) out[i] += recipe.out()[i].count();
            for (int i = 0; i < recipe.fluidOut().length; i++) {
                out(i).segment.fill(recipe.fluidOut()[i].item(), recipe.fluidOut()[i].count() * FluidNode.UNIT);
            }
            changed();
            if (outputFull() || !start()) {
                progress = 0;
                break;
            }
        }
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        super.drops(f, sink);
        contents(sink);
    }

    @Override
    public void save(Factory f, DataOutput o) throws IOException {
        super.save(f, o);
        o.writeUTF(recipe == null ? "" : recipe.name());
        o.writeBoolean(running);
        o.writeLong(progress);
        o.writeInt(in.length);
        for (int i = 0; i < in.length; i++) {
            saveItem(f, o, recipe.in()[i].item());
            o.writeInt(in[i]);
        }
        o.writeInt(out.length);
        for (int i = 0; i < out.length; i++) {
            saveItem(f, o, recipe.out()[i].item());
            o.writeInt(out[i]);
        }
        Box.save(f, boxes, o);
    }

    @Override
    public void load(Factory f, DataInput d, int version) throws IOException {
        super.load(f, d, version);
        use(f.catalog.recipes.get(d.readUTF()));
        boolean wasRunning = d.readBoolean();
        long p = d.readLong();
        // Match by item, because a datapack may have changed the recipe since.
        for (int n = d.readInt(); n > 0; n--) {
            int item = loadItem(f, d), c = d.readInt();
            for (int i = 0; i < in.length; i++) if (recipe.in()[i].item() == item) in[i] = c;
        }
        for (int n = d.readInt(); n > 0; n--) {
            int item = loadItem(f, d), c = d.readInt();
            for (int i = 0; i < out.length; i++) if (recipe.out()[i].item() == item) out[i] = c;
        }
        Box.load(f, boxes, d);
        running = wasRunning && recipe != null;
        progress = running ? Math.min(p, needed() - 1) : 0;
    }
}
