package ferroworks.core.node;

import ferroworks.core.Card;
import ferroworks.core.Dir;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.Proto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Lets all machines around it use its cards, on top of their own. One beacon passes on more than the cards are worth.
 * Each further one that reaches the same machine adds less: together they do as much as one, times the square root of
 * their number.
 */
public final class Beacon extends Machine {
    /** Ticks between two looks at the power, so that a weak network does not switch beacons on and off all the time. */
    private static final int LOOK = 20;

    private final Factory f;
    private boolean on;
    /** Everything in reach that has room for cards. */
    private List<Machine> machines = List.of();

    public Beacon(Factory f, long id, Proto proto, long pos, Dir dir) {
        super(id, proto, pos, dir);
        this.f = f;
    }

    /** True while the machines around it feel its cards. */
    public boolean on() {
        return on;
    }

    public List<Machine> machines() {
        return machines;
    }

    /** What a machine gets from it as long as it is the only one, in thousandths. */
    public int gives(ToIntFunction<Card> of) {
        return (int) ((long) proto.speed() * cards.effect(of, 1, cardSlots()) / 1000);
    }

    /** Its cards do nothing to the beacon itself. */
    @Override
    protected void tune() {
        f.shareCards();
    }

    @Override
    public void tick(Factory f) {
        boolean useful = cards.total() > 0 && !machines.isEmpty();
        if (useful) work(f);
        else rest(cards.total() == 0 ? Status.NO_CARDS : Status.IDLE);
        if (f.time() % LOOK != 0) return;
        boolean now = useful && net != null && net.satisfaction * 2L >= FULL;
        if (now == on) return;
        on = now;
        f.shareCards();
    }

    /** True when a block is no further away than its cards reach, on any axis. */
    public static boolean reaches(Proto beacon, long from, long to) {
        return Math.abs(Pos.x(from) - Pos.x(to)) <= beacon.reach() && Math.abs(Pos.y(from) - Pos.y(to)) <= beacon.reach()
                && Math.abs(Pos.z(from) - Pos.z(to)) <= beacon.reach();
    }

    /** Looks for the machines around it. Of a big one, any block will do. */
    private void look() {
        Set<Machine> found = new LinkedHashSet<>();
        int r = proto.reach();
        for (int y = -r; y <= r; y++) {
            for (int z = -r; z <= r; z++) {
                for (int x = -r; x <= r; x++) {
                    Node n = f.masterAt(Pos.add(pos, x, y, z));
                    if (n instanceof Machine m && !(m instanceof Beacon) && m.cardSlots() > 0) found.add(m);
                }
            }
        }
        machines = List.copyOf(found);
    }

    private static final class Sum {
        int beacons;
        long speed, power, pollution;
    }

    /**
     * Works out what every machine gets from the beacons.
     *
     * @param before the machines that got something until now
     * @return those that do now
     */
    public static Collection<Machine> share(List<Beacon> beacons, Collection<Machine> before) {
        Map<Machine, Sum> sums = new LinkedHashMap<>();
        for (Beacon b : beacons) {
            b.look();
            if (!b.on) continue;
            int slots = b.cardSlots(), strength = b.proto.speed();
            for (Machine m : b.machines) {
                Sum s = sums.computeIfAbsent(m, k -> new Sum());
                s.beacons++;
                s.speed += (long) strength * b.cards.effect(Card::speed, 1, slots);
                s.power += (long) strength * b.cards.effect(Card::power, 1, slots);
                s.pollution += (long) strength * b.cards.effect(Card::pollution, 1, slots);
            }
        }
        for (Machine m : before) if (!sums.containsKey(m)) m.share(0, 0, 0, 0);
        sums.forEach((m, s) -> {
            double less = 1000 * Math.sqrt(s.beacons);
            m.share(s.beacons, (int) Math.round(s.speed / less), (int) Math.round(s.power / less), (int) Math.round(s.pollution / less));
        });
        return new ArrayList<>(sums.keySet());
    }

    @Override
    public void save(Factory f, DataOutput out) throws IOException {
        super.save(f, out);
        out.writeBoolean(on);
    }

    @Override
    public void load(Factory f, DataInput in, int version) throws IOException {
        super.load(f, in, version);
        on = in.readBoolean();
    }
}
