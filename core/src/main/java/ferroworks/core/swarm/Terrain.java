package ferroworks.core.swarm;

/** What the ground looks like to enemies. */
public interface Terrain {
    int NO_GROUND = Integer.MIN_VALUE;

    /** Height of the walkable surface, or {@link #NO_GROUND} for water and cliffs. */
    int floor(int x, int z);

    /** Hits needed to break what stands here, or 0 when the way is free. */
    int obstacle(int x, int z);
}
