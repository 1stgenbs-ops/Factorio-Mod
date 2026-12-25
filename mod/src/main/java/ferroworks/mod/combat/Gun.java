package ferroworks.mod.combat;

/** The numbers of the guns. */
public enum Gun {
    PISTOL(Ammo.Type.MAGAZINE, 5, 24, 0.4, 100),
    SUBMACHINE_GUN(Ammo.Type.MAGAZINE, 2, 28, 1.2, 100),
    SHOTGUN(Ammo.Type.SHELLS, 20, 16, 5, 100),
    COMBAT_SHOTGUN(Ammo.Type.SHELLS, 10, 18, 4, 120),
    ROCKET_LAUNCHER(Ammo.Type.ROCKET, 20, 60, 0, 100),
    FLAMETHROWER(Ammo.Type.FUEL, 2, 12, 0, 100);

    public final Ammo.Type ammo;
    /** Ticks between two shots. */
    public final int pause;
    /** In blocks. */
    public final int range;
    /** How far shots stray, in degrees. */
    public final double spread;
    /** Damage in percent of what the ammunition does. */
    public final int power;

    Gun(Ammo.Type ammo, int pause, int range, double spread, int power) {
        this.ammo = ammo;
        this.pause = pause;
        this.range = range;
        this.spread = spread;
        this.power = power;
    }
}
