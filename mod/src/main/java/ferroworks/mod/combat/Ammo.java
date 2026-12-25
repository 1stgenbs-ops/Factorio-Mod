package ferroworks.mod.combat;

/**
 * What a gun shoots.
 *
 * @param rounds  shots in one item
 * @param damage  of each hit, in points
 * @param pellets that leave the gun with every shot
 * @param radius  of the explosion in blocks, or 0
 * @param blast   damage of the explosion, in points
 * @param crater  how hard the explosion hits blocks, or 0. TNT has 4
 */
public record Ammo(Type type, int rounds, int damage, int pellets, double radius, int blast, double crater) {
    public enum Type {MAGAZINE, SHELLS, ROCKET, FUEL}
}
