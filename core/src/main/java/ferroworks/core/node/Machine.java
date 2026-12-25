package ferroworks.core.node;

import ferroworks.core.Card;
import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.power.PowerNet;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** Something that uses electricity or fuel to work. */
public abstract class Machine extends Node {
    /** Full power, as a fixed-point fraction. */
    public static final int FULL = 1 << 16;

    /** Null for electric machines. */
    public final Burner burner;
    /** Electric network, or null. */
    public PowerNet net;
    /** Joules wanted from the network in the next tick. */
    public long demand;
    private long perTick, drainPerTick;
    /** Ticks of full work that a cable of another mod can bring in advance. */
    private static final int INTAKE = 10;
    /** Joules from such a cable that are not used yet. */
    private long intake;
    /** Upgrades. */
    public final Cards cards = new Cards();
    /** What the cards make of the speed and of the power, in thousandths, and how much more comes out. */
    private int cardSpeed = 1000, cardPower = 1000, cardPollution = 1000, cardExtra;
    /** What the beacons around it add to that, in thousandths, and how many there are. */
    private int beaconSpeed, beaconPower, beaconPollution, beacons;
    /** Thousandths of an extra item or cycle that are saved up. */
    private int saved;

    protected Machine(long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        burner = proto.burner() ? new Burner() : null;
        setPower(proto.watts(), proto.drain());
        demand = drainPerTick;
    }

    protected final void setPower(long watts, long drain) {
        perTick = watts / 20;
        drainPerTick = drain / 20;
    }

    // ---- Upgrades ----

    /** The least that cards leave of the speed or the power, in thousandths. */
    private static final int LEAST = 200;

    /** How many small machines share the cards. */
    protected int cardMachines() {
        return 1;
    }

    /** How many cards fit in. */
    public final int cardSlots() {
        return proto.slots() * cardMachines();
    }

    /** Puts up to this many cards in and returns how many fitted. */
    public final int addCards(Factory f, int item, int n) {
        Card card = f.catalog.cards.get(item);
        n = card == null || !proto.takes(card) ? 0 : Math.min(n, cardSlots() - cards.total());
        if (n <= 0) return 0;
        cards.add(item, card, n);
        tune();
        return n;
    }

    /** Takes up to this many cards out and returns how many there were. */
    public final int takeCards(int item, int n) {
        n = cards.take(item, n);
        if (n > 0) tune();
        return n;
    }

    /** Works out speed and power again, after the cards or the machine have changed. */
    protected void tune() {
        cardSpeed = Math.max(LEAST, 1000 + beaconSpeed + cards.effect(Card::speed, cardMachines(), cardSlots()));
        cardPower = Math.max(LEAST, 1000 + beaconPower + cards.effect(Card::power, cardMachines(), cardSlots()));
        cardPollution = Math.max(0, 1000 + beaconPollution + cards.effect(Card::pollution, cardMachines(), cardSlots()));
        cardExtra = cards.effect(Card::extra, cardMachines(), cardSlots());
        if (proto.slots() > 0 || proto.shape() != null) setPower((long) proto.watts() * cardMachines() * cardPower / 1000, (long) proto.drain() * cardMachines());
    }

    /** Sets what the beacons around it add, in thousandths. */
    final void share(int beacons, int speed, int power, int pollution) {
        if (beacons == this.beacons && speed == beaconSpeed && power == beaconPower && pollution == beaconPollution) return;
        this.beacons = beacons;
        beaconSpeed = speed;
        beaconPower = power;
        beaconPollution = pollution;
        tune();
    }

    /** How many working beacons reach it. */
    public final int beacons() {
        return beacons;
    }

    /** What they add to the speed, in thousandths. */
    public final int beaconSpeed() {
        return beaconSpeed;
    }

    public final int beaconPower() {
        return beaconPower;
    }

    /** In thousandths of what it is without cards. */
    public final int cardSpeed() {
        return cardSpeed;
    }

    public final int cardPower() {
        return cardPower;
    }

    /** What the cards do to pollution, which also follows the power. */
    public final int cardPollution() {
        return (int) ((long) cardPower * cardPollution / 1000);
    }

    /** Extra items, in thousandths. */
    public final int cardExtra() {
        return cardExtra;
    }

    /** Saves up what the cards add for each piece of work and returns how many more are due now. */
    protected final int extra() {
        return extra(cardExtra);
    }

    /** The same for an amount that does not only come from cards, in thousandths. */
    protected final int extra(int each) {
        saved += each;
        int n = saved / 1000;
        saved %= 1000;
        return n;
    }

    @Override
    public int pollution() {
        return (int) ((long) proto.pollution() * cardMachines() * cardPollution() / 1000);
    }

    // ---- Power ----

    public final boolean needsElectricity() {
        // Heat exchangers get the heat that they pass on from pipes.
        return burner == null && perTick > 0 && proto.kind() != Proto.Kind.EXCHANGER;
    }

    public final long intake() {
        return intake;
    }

    /** Most joules that can wait. */
    public final long intakeLimit() {
        return needsElectricity() ? INTAKE * (perTick + drainPerTick) : 0;
    }

    /** Only for {@link Factory#feed}. */
    public final void addIntake(long joules) {
        intake += joules;
    }

    /** What it uses while it works, with its cards. */
    public final long watts() {
        return perTick * 20;
    }

    /** Thousandths of an item, or of a unit of fluid, that it makes or moves per minute at full power. 0 if it makes nothing. */
    public long rate(Factory f) {
        return 0;
    }

    /** Uses up to this much of what the cable has brought and returns how much there was. */
    public final long useIntake(long joules) {
        long n = Math.min(intake, joules);
        intake -= n;
        return n;
    }

    /** Uses one tick of energy and returns how much of full speed it buys, from 0 to {@link #FULL}. */
    protected final int work(Factory f) {
        if (burner != null) {
            long got = burner.use(f, this, perTick);
            status = got == 0 ? Status.NO_FUEL : Status.WORKING;
            return (int) (got * FULL / perTick);
        }
        // The network was solved with last tick's demand; the first tick of work therefore starts one tick late.
        boolean asked = demand > drainPerTick;
        demand = drainPerTick + perTick;
        int s = net == null ? 0 : net.satisfaction;
        status = s == 0 ? Status.NO_POWER : s < FULL ? Status.LOW_POWER : Status.WORKING;
        return asked ? s : 0;
    }

    /** Does nothing for one tick. */
    protected final void rest(Status why) {
        demand = drainPerTick;
        status = why;
    }

    @Override
    public void drops(Factory f, ItemSink sink) {
        if (burner != null && burner.count > 0) sink.accept(burner.item, burner.count);
        for (int i = 0; i < cards.kinds(); i++) sink.accept(cards.item(i), cards.count(i));
    }

    @Override
    protected int put(Factory f, int item, int n) {
        int cards = addCards(f, item, n);
        if (cards > 0 || burner == null || f.catalog.fuel(item) == 0 || burner.count > 0 && burner.item != item) return cards;
        burner.insert(item, n);
        return n;
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        out.writeLong(demand);
        if (burner != null) burner.save(f, out);
        cards.save(f, out);
        if (cards.kinds() > 0) out.writeInt(saved);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        demand = in.readLong();
        if (burner != null) burner.load(f, in);
        if (version < 5) return;
        int kinds = cards.load(f, in);
        if (kinds == 0) return;
        saved = in.readInt();
        tune();
    }
}
