package ferroworks.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Which technologies exist, which are finished and what the labs work on. One for all dimensions of a world. */
public final class Research {
    /** Progress is counted in this many parts of one unit, which is one set of science packs. */
    public static final long UNIT = 1_000_000_000L;

    /**
     * @param packs    science packs of each kind per unit, in the order of {@link Catalog#packs}
     * @param seconds  time per unit in one lab at speed 1
     * @param labSpeed how much faster all labs get, in percent
     * @param unlocks  names of the items that nobody can make before
     */
    public record Tech(String name, List<String> requires, int[] packs, int units, int seconds, int labSpeed, List<String> unlocks) {
        public long total() {
            return units * UNIT;
        }
    }

    /** Told about every technology that was just finished. */
    public Consumer<Tech> finished = t -> {};

    private final Map<String, Tech> techs = new LinkedHashMap<>();
    private final Map<String, List<Tech>> byItem = new HashMap<>();
    private final Set<String> done = new LinkedHashSet<>();
    private final Map<String, Long> progress = new HashMap<>();
    private final List<String> queue = new ArrayList<>();
    private int labBonus;

    // ---- Data ----

    public void setTechs(Collection<Tech> all) {
        techs.clear();
        byItem.clear();
        for (Tech t : all) {
            techs.put(t.name, t);
            for (String item : t.unlocks) byItem.computeIfAbsent(item, k -> new ArrayList<>()).add(t);
        }
        refresh();
    }

    /** Takes over a saved state. Names that no longer exist are kept, in case their datapack comes back. */
    public void restore(Collection<String> done, Map<String, Long> progress, List<String> queue) {
        this.done.clear();
        this.done.addAll(done);
        this.progress.clear();
        this.progress.putAll(progress);
        this.queue.clear();
        this.queue.addAll(queue);
        refresh();
    }

    private void refresh() {
        labBonus = 0;
        for (Tech t : techs.values()) if (isDone(t.name)) labBonus += t.labSpeed;
        List<String> old = List.copyOf(queue);
        queue.clear();
        for (String name : old) if (canQueue(name)) queue.add(name);
    }

    // ---- Looking things up ----

    public Collection<Tech> techs() {
        return Collections.unmodifiableCollection(techs.values());
    }

    public Tech tech(String name) {
        return techs.get(name);
    }

    public Set<String> done() {
        return Collections.unmodifiableSet(done);
    }

    public boolean isDone(String name) {
        return done.contains(name);
    }

    public Map<String, Long> progress() {
        return Collections.unmodifiableMap(progress);
    }

    public List<String> queue() {
        return Collections.unmodifiableList(queue);
    }

    /** What the labs work on, or null. */
    public Tech current() {
        return queue.isEmpty() ? null : techs.get(queue.get(0));
    }

    /** In percent. */
    public int labBonus() {
        return labBonus;
    }

    /** False while an item still has to be researched. */
    public boolean unlocked(String item) {
        List<Tech> by = byItem.get(item);
        return by == null || by.stream().anyMatch(t -> isDone(t.name));
    }

    /** A technology that would allow this, or null when nothing has to be researched for it any more. */
    public Tech needed(String item) {
        return unlocked(item) ? null : byItem.get(item).get(0);
    }

    /** True when everything before it is finished or already in the queue. */
    public boolean canQueue(String name) {
        Tech t = techs.get(name);
        return t != null && !isDone(name) && !queue.contains(name)
                && t.requires.stream().allMatch(r -> isDone(r) || queue.contains(r));
    }

    // ---- Changing ----

    public boolean enqueue(String name) {
        return canQueue(name) && queue.add(name);
    }

    /** Takes a technology out of the queue, and everything in it that builds on it. Its progress is kept. */
    public void dequeue(String name) {
        if (queue.remove(name)) refresh();
    }

    /** Parts of a unit that the current technology still needs. */
    public long remaining() {
        Tech t = current();
        return t == null ? 0 : t.total() - progress.getOrDefault(t.name, 0L);
    }

    public void advance(long parts) {
        Tech t = current();
        if (t == null) return;
        long now = progress.getOrDefault(t.name, 0L) + parts;
        if (now >= t.total()) finish(t.name);
        else progress.put(t.name, now);
    }

    public void finish(String name) {
        Tech t = techs.get(name);
        if (t == null || !done.add(name)) return;
        progress.remove(name);
        refresh();
        finished.accept(t);
    }
}
