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
     * @param damage   how much harder all turrets hit, in percent
     * @param speed    how much faster robots fly, in percent
     * @param cargo    how many more items each robot carries
     * @param mining   how much more comes out of each piece of ore and each oil seep, in percent
     * @param endless  true when it can be researched again and again, for half as much more each time
     * @param unlocks  names of the items that nobody can make before
     */
    public record Tech(String name, List<String> requires, int[] packs, int units, int seconds, int labSpeed, int damage, int speed, int cargo, int mining, boolean endless, List<String> unlocks) {
        public Tech(String name, List<String> requires, int[] packs, int units, int seconds, int labSpeed, int damage, int speed, int cargo, boolean endless, List<String> unlocks) {
            this(name, requires, packs, units, seconds, labSpeed, damage, speed, cargo, 0, endless, unlocks);
        }

        public Tech(String name, List<String> requires, int[] packs, int units, int seconds, int labSpeed, int damage, boolean endless, List<String> unlocks) {
            this(name, requires, packs, units, seconds, labSpeed, damage, 0, 0, endless, unlocks);
        }

        public Tech(String name, List<String> requires, int[] packs, int units, int seconds, int labSpeed, List<String> unlocks) {
            this(name, requires, packs, units, seconds, labSpeed, 0, false, unlocks);
        }
    }

    /** No level costs more units than this. */
    private static final int MOST_UNITS = 1_000_000;

    /** Told about every technology that was just finished. */
    public Consumer<Tech> finished = t -> {};

    private final Map<String, Tech> techs = new LinkedHashMap<>();
    private final Map<String, List<Tech>> byItem = new HashMap<>();
    private final Set<String> done = new LinkedHashSet<>();
    private final Map<String, Long> progress = new HashMap<>();
    private final List<String> queue = new ArrayList<>();
    /** How many times each endless technology is finished. */
    private final Map<String, Integer> levels = new HashMap<>();
    private int labBonus, damageBonus, robotSpeed, robotCargo, miningBonus;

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
        restore(done, progress, queue, Map.of());
    }

    public void restore(Collection<String> done, Map<String, Long> progress, List<String> queue, Map<String, Integer> levels) {
        this.done.clear();
        this.done.addAll(done);
        this.progress.clear();
        this.progress.putAll(progress);
        this.queue.clear();
        this.queue.addAll(queue);
        this.levels.clear();
        this.levels.putAll(levels);
        refresh();
    }

    private void refresh() {
        labBonus = damageBonus = robotSpeed = robotCargo = miningBonus = 0;
        for (Tech t : techs.values()) {
            int times = t.endless ? level(t.name) : isDone(t.name) ? 1 : 0;
            labBonus += times * t.labSpeed;
            damageBonus += times * t.damage;
            robotSpeed += times * t.speed;
            robotCargo += times * t.cargo;
            miningBonus += times * t.mining;
        }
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

    /** How many times an endless technology is finished. */
    public int level(String name) {
        return levels.getOrDefault(name, 0);
    }

    public Map<String, Integer> levels() {
        return Collections.unmodifiableMap(levels);
    }

    /** True when there is nothing more to research here. */
    public boolean isOver(Tech t) {
        return isDone(t.name) && !t.endless;
    }

    /** Sets of science packs that a technology takes, or the next level of an endless one. */
    public int units(Tech t) {
        long n = t.units;
        for (int i = 0; t.endless && i < level(t.name) && n < MOST_UNITS; i++) n += (n + 1) / 2;
        return (int) Math.min(n, Math.max(t.units, MOST_UNITS));
    }

    /** The same in parts of a unit. */
    public long total(Tech t) {
        return units(t) * UNIT;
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

    /** How much harder turrets hit, in percent. */
    public int damageBonus() {
        return damageBonus;
    }

    /** How much more drills and pumpjacks get out of the ground, in percent. */
    public int miningBonus() {
        return miningBonus;
    }

    /** How much faster robots fly, in percent. */
    public int robotSpeed() {
        return robotSpeed;
    }

    /** How many items more than one each robot carries. */
    public int robotCargo() {
        return robotCargo;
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
        return t != null && !isOver(t) && !queue.contains(name)
                && t.requires.stream().allMatch(r -> isDone(r) || queue.contains(r));
    }

    // ---- Changing ----

    public boolean enqueue(String name) {
        return canQueue(name) && queue.add(name);
    }

    /** What is still missing before this technology can be started, in an order in which it can be researched. */
    public List<Tech> before(String name) {
        Set<Tech> all = new LinkedHashSet<>();
        Tech t = techs.get(name);
        if (t != null) collect(t, all, 0);
        all.remove(t);
        return List.copyOf(all);
    }

    /** The limit ends circles in broken datapacks. */
    private void collect(Tech t, Set<Tech> all, int depth) {
        if (depth > 64 || all.contains(t)) return;
        for (String r : t.requires) {
            Tech before = techs.get(r);
            if (before != null && !isDone(r) && !queue.contains(r)) collect(before, all, depth + 1);
        }
        all.add(t);
    }

    /** Puts a technology into the queue, after everything that has to come before it. */
    public boolean enqueueAll(String name) {
        for (Tech t : before(name)) enqueue(t.name);
        return enqueue(name);
    }

    /** Takes a technology out of the queue, and everything in it that builds on it. Its progress is kept. */
    public void dequeue(String name) {
        if (queue.remove(name)) refresh();
    }

    /** Parts of a unit that the current technology still needs. */
    public long remaining() {
        Tech t = current();
        return t == null ? 0 : total(t) - progress.getOrDefault(t.name, 0L);
    }

    public void advance(long parts) {
        Tech t = current();
        if (t == null) return;
        long now = progress.getOrDefault(t.name, 0L) + parts;
        if (now >= total(t)) finish(t.name);
        else progress.put(t.name, now);
    }

    public void finish(String name) {
        Tech t = techs.get(name);
        if (t == null || isOver(t)) return;
        done.add(name);
        if (t.endless) levels.merge(name, 1, Integer::sum);
        progress.remove(name);
        queue.remove(name);
        refresh();
        finished.accept(t);
    }
}
