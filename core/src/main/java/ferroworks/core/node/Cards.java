package ferroworks.core.node;

import ferroworks.core.Card;
import ferroworks.core.Factory;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** The upgrade cards in one machine, in the order in which their kinds were put in. */
public final class Cards {
    private static final class Pile {
        final int item;
        final Card card;
        int count;

        Pile(int item, Card card) {
            this.item = item;
            this.card = card;
        }
    }

    private final List<Pile> piles = new ArrayList<>();

    public int kinds() {
        return piles.size();
    }

    public int item(int kind) {
        return piles.get(kind).item;
    }

    public int count(int kind) {
        return piles.get(kind).count;
    }

    public int total() {
        int n = 0;
        for (Pile p : piles) n += p.count;
        return n;
    }

    void add(int item, Card card, int n) {
        for (Pile p : piles) {
            if (p.item != item) continue;
            p.count += n;
            return;
        }
        Pile p = new Pile(item, card);
        p.count = n;
        piles.add(p);
    }

    /** Takes up to this many out and returns how many there were. */
    int take(int item, int n) {
        for (Pile p : piles) {
            if (p.item != item) continue;
            n = Math.min(n, p.count);
            p.count -= n;
            if (p.count == 0) piles.remove(p);
            return n;
        }
        return 0;
    }

    /**
     * What the cards add to each of the small machines that share them, in thousandths. Cards beyond the number of slots
     * do not help.
     */
    int effect(ToIntFunction<Card> of, int machines, int slots) {
        long sum = 0, total = 0;
        for (Pile p : piles) {
            sum += 10L * of.applyAsInt(p.card) * p.count;
            total += p.count;
        }
        if (total == 0 || machines == 0) return 0;
        return (int) (total > slots ? sum * slots / total / machines : sum / machines);
    }

    void save(Factory f, DataOutput out) throws IOException {
        out.writeByte(piles.size());
        for (Pile p : piles) {
            Node.saveItem(f, out, p.item);
            out.writeInt(p.count);
        }
    }

    /** Returns how many kinds there were. */
    int load(Factory f, DataInput in) throws IOException {
        int kinds = in.readByte();
        for (int n = kinds; n > 0; n--) {
            int item = Node.loadItem(f, in), count = in.readInt();
            Card card = f.catalog.cards.get(item);
            if (card != null) add(item, card, count);
        }
        return kinds;
    }
}
