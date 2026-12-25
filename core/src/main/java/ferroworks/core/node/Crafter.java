package ferroworks.core.node;

import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Recipe;
import ferroworks.core.Shape;
import ferroworks.core.Stack;
import ferroworks.core.fluid.Box;
import ferroworks.core.fluid.FluidNode;
import ferroworks.core.fluid.Ways;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Assemblers, which need a chosen recipe, and furnaces, which pick one from what they are given. Also the control
 * block of a larger machine, which works with the strength of all machines in it, see {@link ferroworks.core.Halls} and
 * {@link Shape#JOINED}, or with that of the coils or trays inside, see {@link Shape}.
 */
public final class Crafter extends Machine implements Big {
    /** Room for each fluid, in thousandths of a unit. */
    private static final long BOX = 300 * FluidNode.UNIT;

    private final Factory f;
    private Recipe recipe;
    private int[] in = {}, out = {};
    /** Out of {@link #needed}; the ingredients of the running craft are already used up. */
    private long progress;
    private boolean running;
    /** Dice that were thrown in this tick. */
    private int rolls;
    /** Thousandths. */
    private int speed;
    /** The control block this machine works for, or null. Meanwhile its own recipe and items wait inside it. */
    private Crafter control;
    /** Control blocks: the machines that work for it. Empty while something is missing. */
    private List<Crafter> machines = List.of();
    private List<Port> ports = List.of();
    /** First the ways in, then the ways out, see {@link Proto.Ports}. */
    private final Box[] boxes;
    /** Where the fluids of the recipe come in and go out. */
    private Box[][] waysIn = {}, waysOut = {};
    /** Only for big machines. */
    private final Body body;
    /** Only for the control block of a hall: whether a player has joined the blocks. */
    private boolean joined;

    public Crafter(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
        body = proto.shape() == null ? null : new Body(this);
        speed = body == null ? proto.speed() : 0;
        Proto.Ports p = proto.ports();
        boxes = p.size() == 0 ? Box.NONE : new Box[p.size()];
        for (int i = 0; i < boxes.length; i++) {
            boolean in = i < p.in().size();
            boxes[i] = Box.of(this, in ? Box.Flow.IN : Box.Flow.OUT, BOX, Box.CLOSED, in ? p.in().get(i) : p.out().get(i - p.in().size()));
        }
        tune();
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
        return body != null || r.fluidIn().length <= proto.ports().in().size() && r.fluidOut().length <= proto.ports().out().size();
    }

    private void setUpBoxes(Recipe r) {
        if (body != null) {
            openPorts(r);
            return;
        }
        waysIn = new Box[r == null ? 0 : r.fluidIn().length][];
        waysOut = new Box[r == null ? 0 : r.fluidOut().length][];
        for (int i = 0; i < waysIn.length; i++) waysIn[i] = new Box[]{in(r, i)};
        for (int i = 0; i < waysOut.length; i++) waysOut[i] = new Box[]{out(i)};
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

    /** Which fluid each block in the walls of a big machine lets through. */
    private void openPorts(Recipe r) {
        f.loosenFluids();
        Stack[] in = r == null ? new Stack[0] : r.fluidIn(), out = r == null ? new Stack[0] : r.fluidOut();
        List<Port> free = new ArrayList<>();
        int[] openings = new int[in.length];
        for (Port p : ports) {
            if (p.gives()) {
                // Recipes name the lightest fluid first. It leaves at the top.
                p.open(out.length == 0 ? Box.CLOSED : out[out.length - 1 - body.step(p.pos, out.length)].item());
                continue;
            }
            int chosen = indexOf(in, p.fluid());
            if (chosen < 0) chosen = indexOf(in, p.fluidOutside(f));
            if (chosen < 0) chosen = indexOf(in, p.box().lastFluid());
            if (chosen < 0) {
                // What it takes already, unless another block does so too.
                chosen = indexOf(in, p.box().only());
                if (chosen >= 0 && openings[chosen] > 0) chosen = -1;
            }
            if (chosen < 0) {
                free.add(p);
                continue;
            }
            p.open(in[chosen].item());
            openings[chosen]++;
        }
        for (Port p : free) {
            // Whatever has the fewest openings so far.
            int next = 0;
            for (int i = 1; i < in.length; i++) if (openings[i] < openings[next]) next = i;
            p.open(in.length == 0 ? Box.CLOSED : in[next].item());
            if (in.length > 0) openings[next]++;
        }
        waysIn = new Box[in.length][];
        waysOut = new Box[out.length][];
        for (int i = 0; i < in.length; i++) waysIn[i] = Ways.of(ports, false, in[i].item());
        for (int i = 0; i < out.length; i++) waysOut[i] = Ways.of(ports, true, out[i].item());
        f.watcher.portsChanged(this);
    }

    private static int indexOf(Stack[] fluids, int fluid) {
        for (int i = 0; i < fluids.length; i++) if (fluids[i].item() == fluid) return i;
        return -1;
    }

    /** Looks again which port takes which fluid. */
    void reopen() {
        openPorts(recipe);
        changed();
    }

    /** A fluid of the recipe that no block of the walls lets through in this direction, or 0. */
    public int fluidWithoutPort(boolean gives) {
        Box[][] ways = gives ? waysOut : waysIn;
        for (int i = 0; i < ways.length; i++) if (ways[i].length == 0) return (gives ? recipe.fluidOut() : recipe.fluidIn())[i].item();
        return 0;
    }

    // ---- Larger machines ----

    @Override
    public Body body() {
        return body;
    }

    @Override
    public void reshaped() {
        ports = body.ports();
        machines = body.members();
        openPorts(recipe);
        tune();
        changed();
    }

    /** True for the control block of a larger machine that is not finished. */
    private boolean incomplete() {
        return body != null && !body.complete();
    }

    @Override
    protected int cardMachines() {
        return body != null ? body.units() : 1;
    }

    /** How many small machines it is worth. */
    public int worth() {
        return cardMachines();
    }

    /** Works out speed and power from the machines, coils or trays and the cards. */
    @Override
    protected void tune() {
        super.tune();
        long watts = proto.watts(), sum = proto.speed(), drain = proto.drain();
        if (body != null && body.shape == Shape.JOINED) {
            int eachSpeed = proto.speed(), eachWatts = proto.watts();
            if (body.steel() && proto.kind() == Proto.Kind.FURNACE) {
                eachSpeed = 2000;
                eachWatts = 90_000;
            }
            sum = (long) eachSpeed * body.units();
            watts = (long) eachWatts * body.units() * 4 / 5;
            drain = burner == null ? watts / 30 : 0;
        } else if (body != null && body.shape == Shape.HALL) {
            watts = proto.watts() * body.units() * 4 / 5;
            sum = (long) proto.speed() * body.units() * 6 / 5;
            drain = proto.drain() * body.units();
        } else if (body != null) {
            watts *= body.units();
            sum *= body.units();
            drain *= body.units();
        }
        speed = (int) (sum * cardSpeed() / 1000);
        setPower(watts * cardPower() / 1000, drain);
    }

    /** Machines that work for a control block count for themselves, but its cards count for all of them. */
    @Override
    public int pollution() {
        return control == null ? super.pollution() : (int) ((long) proto.pollution() * control.cardPollution() / 1000);
    }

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

    /** Whether this machine can work for that control block. */
    public boolean canJoin(Crafter c) {
        return !proto.isControl() && proto.burner() == c.proto.burner() && proto.kind() == c.proto.kind() && proto.category().equals(c.proto.category());
    }

    /** Says that the blocks of a hall belong together, or not any more. */
    public void join(boolean now) {
        joined = now;
    }

    /** Whether a player has joined the blocks of a larger machine. */
    public boolean joined() {
        return body == null ? joined : body.joined();
    }

    /** Makes it work for this control block, or alone again. */
    void serve(Crafter now) {
        if (control == now) return;
        control = now;
        changed();
        f.relink(this);
    }

    /** Lets these machines work as one: a fifth faster together than alone, for a fifth less power. */
    public void form(List<Crafter> with) {
        machines = with;
        for (Crafter m : with) {
            m.control = this;
            m.changed();
        }
        tune();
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

    /** True for a larger machine whose recipe needs an input or output block that is not there. */
    private boolean needsPort(boolean gives) {
        if (!proto.isControl()) return false;
        return (gives ? out : in).length > 0 && !hasPort(gives) || gives && fluidWithoutPort(true) != 0;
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

    /** True when there is no item inside, finished or not, and nothing is being made. */
    public boolean isEmpty() {
        return !running && Arrays.stream(in).allMatch(n -> n == 0) && Arrays.stream(out).allMatch(n -> n == 0);
    }

    private Recipe smelting(int item) {
        for (Recipe r : f.catalog.startingWith(proto.category(), item)) if (f.unlocked(r)) return r;
        return null;
    }

    @Override
    public int accepts(int item) {
        if (burnsFirst(item)) return burner.accepts(f, item);
        int n = acceptsIngredient(f.catalog.main(item));
        return n == 0 && burner != null ? burner.accepts(f, item) : n;
    }

    /** Logs can be fuel or become charcoal. A cold furnace burns them, because it could do neither otherwise. */
    private boolean burnsFirst(int item) {
        return burner != null && burner.count == 0 && burner.accepts(f, item) > 0;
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
        return Math.min(body == null ? 20 : 60, speed / Math.max(1, r.timeMs()));
    }

    @Override
    public void insert(int item, int n) {
        int fuel = item;
        item = f.catalog.main(item);
        if (burnsFirst(fuel) || acceptsIngredient(item) == 0) {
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

    // ---- Orders of storage systems ----

    /**
     * Takes all that this many crafts need at once, the way storage systems of other mods send it, or nothing at all.
     * An empty machine changes its recipe for that and takes an order of any size. A busy one only takes more of the
     * same, as much as inserters would give it.
     *
     * @param fluids whether the fluids come with the order too, and not through pipes
     */
    public boolean order(Recipe r, int times, boolean fluids) {
        if (control != null || incomplete() || times < 1 || !r.category().equals(proto.category()) || !handles(r) || !f.unlocked(r)) return false;
        Recipe before = recipe;
        if (r != before && !isEmpty()) return false;
        for (int i = 0; r == before && i < in.length; i++) {
            if (in[i] > 0 && in[i] + (long) times * r.in()[i].count() > limit(r, i)) return false;
        }
        // An edit may have taken the pipes apart.
        f.segments();
        if (r != before) {
            use(r);
            f.segments();
        }
        for (int i = 0; fluids && i < waysIn.length; i++) {
            Stack s = r.fluidIn()[i];
            if (Ways.take(waysIn[i], s.item(), (long) times * s.count() * FluidNode.UNIT)) continue;
            if (r != before) use(before);
            return false;
        }
        for (int i = 0; fluids && i < waysIn.length; i++) {
            Ways.fill(waysIn[i], r.fluidIn()[i].item(), (long) times * r.fluidIn()[i].count() * FluidNode.UNIT);
        }
        for (int i = 0; i < in.length; i++) in[i] += times * r.in()[i].count();
        changed();
        return true;
    }

    /** Takes out some of a fluid that it has made, in whole units. */
    public int extractFluid(int i, int max) {
        f.segments();
        int n = (int) Math.min(max, Ways.amount(waysOut[i]) / FluidNode.UNIT);
        Ways.drain(waysOut[i], n * FluidNode.UNIT);
        return n;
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

    /** Counts what the recipe makes first, or all of it together when chance decides what comes out. */
    @Override
    public long rate(Factory f) {
        if (recipe == null) return 0;
        boolean fluid = recipe.out().length == 0;
        long crafts = 60_000L * speed / recipe.timeMs(), made = crafts * (fluid ? recipe.fluidOut() : recipe.out())[0].count();
        if (!fluid && recipe.chance().length > 0) {
            made = 0;
            for (int i = 0; i < recipe.out().length; i++) made += crafts * recipe.out()[i].count() * recipe.chance()[i] / 1000;
        }
        return recipe.part() ? made * (1000 + cardExtra()) / 1000 : made;
    }

    private boolean outputFull() {
        return stuck() != 0 || stuckFluid() != 0;
    }

    /** What the recipe makes and has no room for any more, or 0. */
    public int stuck() {
        for (int i = 0; i < out.length; i++) {
            Stack s = recipe.out()[i];
            int max = isFurnace() ? f.catalog.stackSize(s.item()) : s.count() * Math.max(2, craftsPerSecond(recipe));
            if (out[i] + s.count() > Math.max(max, s.count())) return s.item();
        }
        return 0;
    }

    /** The same for fluids. */
    public int stuckFluid() {
        for (int i = 0; recipe != null && i < recipe.fluidOut().length; i++) {
            Stack s = recipe.fluidOut()[i];
            if (!Ways.take(waysOut[i], s.item(), s.count() * FluidNode.UNIT)) return s.item();
        }
        return 0;
    }

    /** The first ingredient that the next craft still waits for, or 0. */
    public int missing() {
        for (int i = 0; i < in.length; i++) if (in[i] < recipe.in()[i].count()) return recipe.in()[i].item();
        return 0;
    }

    /** The same for fluids. */
    public int missingFluid() {
        for (int i = 0; recipe != null && i < recipe.fluidIn().length; i++) {
            Stack s = recipe.fluidIn()[i];
            if (!Ways.hold(waysIn[i], s.count() * FluidNode.UNIT)) return s.item();
        }
        return 0;
    }

    private boolean start() {
        if (missing() != 0 || missingFluid() != 0) return false;
        Stack[] fluids = recipe.fluidIn();
        for (int i = 0; i < fluids.length; i++) Ways.drain(waysIn[i], fluids[i].count() * FluidNode.UNIT);
        for (int i = 0; i < in.length; i++) in[i] -= recipe.in()[i].count();
        running = true;
        changed();
        return true;
    }

    /** Whether the chances of the recipe add up to 100%, so that each craft makes exactly one of its items. */
    private boolean oneOf() {
        if (recipe.chance().length == 0 || recipe.chance().length != recipe.out().length) return false;
        int sum = 0;
        for (int c : recipe.chance()) sum += c;
        return sum == 1000;
    }

    /** The one item that a craft of such a recipe makes, by the same dice as {@link #comes}. */
    private int chosen() {
        int roll = (int) dice(), sum = 0;
        for (int i = 0; i < recipe.chance().length; i++) {
            sum += recipe.chance()[i];
            if (roll < sum) return i;
        }
        return recipe.chance().length - 1;
    }

    private long dice() {
        // The dice follow the clock and the machine, so that a loaded factory goes on like the one that was saved.
        long h = (f.time() * 0x9E3779B97F4A7C15L ^ id) * 0xBF58476D1CE4E5B9L + ++rolls * 0x94D049BB133111EBL;
        h = (h ^ h >>> 31) * 0xBF58476D1CE4E5B9L;
        return Long.remainderUnsigned(h ^ h >>> 29, 1000);
    }

    /** Whether a craft that has just ended makes this item, which not all recipes do every time. */
    private boolean comes(int i) {
        if (recipe.chance().length == 0) return true;
        return dice() < recipe.chance()[i];
    }

    @Override
    public void tick(Factory f) {
        rolls = 0;
        if (!f.circuits.enabled(this)) {
            rest(Status.DISABLED);
            return;
        }
        if (control != null) {
            rest(control.status);
            return;
        }
        if (incomplete()) {
            rest(Status.INCOMPLETE);
            return;
        }
        if (recipe == null) {
            // Furnaces choose by what they are given.
            rest(isFurnace() ? Status.NO_INPUT : Status.NO_RECIPE);
            return;
        }
        if (!running) {
            if (fluidWithoutPort(false) != 0) {
                rest(Status.NO_INPUT_BLOCK);
                return;
            }
            if (outputFull()) {
                rest(needsPort(true) ? Status.NO_OUTPUT_BLOCK : Status.OUTPUT_FULL);
                return;
            }
            // A burner without fuel must not swallow its ingredients first.
            if (burner != null && burner.empty()) {
                rest(Status.NO_FUEL);
                return;
            }
            if (!start()) {
                rest(needsPort(false) ? Status.NO_INPUT_BLOCK : Status.NO_INPUT);
                return;
            }
        }
        progress += (long) work(f) * speed * 50;
        long needed = needed();
        while (progress >= needed) {
            progress -= needed;
            running = false;
            int times = recipe.part() ? 1 + extra() : 1;
            for (int k = 0; k < times; k++) {
                // Chances that add up to 100% are one choice: exactly one of the items comes out, as in uranium processing.
                if (oneOf()) {
                    int i = chosen();
                    out[i] += recipe.out()[i].count();
                    continue;
                }
                for (int i = 0; i < out.length; i++) if (comes(i)) out[i] += recipe.out()[i].count();
            }
            for (int i = 0; i < recipe.fluidOut().length; i++) {
                Ways.fill(waysOut[i], recipe.fluidOut()[i].item(), recipe.fluidOut()[i].count() * FluidNode.UNIT * times);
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
    protected void follow(Node old) {
        if (old instanceof Crafter c) use(c.recipe);
    }

    @Override
    protected int put(Factory f, int item, int n) {
        for (int i = 0; i < in.length; i++) {
            if (recipe.in()[i].item() != item) continue;
            in[i] += n;
            return n;
        }
        for (int i = 0; i < out.length; i++) {
            if (recipe.out()[i].item() != item) continue;
            out[i] += n;
            return n;
        }
        return super.put(f, item, n);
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
        if (body != null) body.save(o);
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
        // Before that, only machines that also give fluids took any.
        if (version >= 7 || !proto.ports().out().isEmpty()) Box.load(f, boxes, d);
        if (body != null) {
            // Before format 10 an assembly hall was a cube of assemblers and saved only whether it was joined.
            if (proto.isHall() && version < 10) joined = version < 9 || d.readBoolean();
            else body.load(d, version);
        }
        running = wasRunning && recipe != null;
        progress = running ? Math.min(p, needed() - 1) : 0;
    }
}
