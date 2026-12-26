package ferroworks.mod.armor;

import java.util.Locale;

/** The kinds of armour. One item covers the whole body and is worn like a chestplate. */
public enum Suit {
    LIGHT_ARMOR(10, 0, 0, 10, 5, 10, 0, 0),
    HEAVY_ARMOR(15, 0, 0, 30, 10, 20, 0, 0),
    MODULAR_ARMOR(17, 2, 0, 40, 15, 25, 5, 5),
    POWER_ARMOR(20, 8, 0.1F, 60, 20, 30, 6, 8),
    POWER_ARMOR_MK2(20, 12, 0.25F, 70, 25, 35, 10, 10);

    /** Points of armour, in the way of the game. */
    public final int armor;
    public final float toughness, knockback;
    /** Percent of damage that is kept off before the points of armour count. */
    public final int fire, blast, acid;
    /** Cells for equipment. */
    public final int width, height;

    Suit(int armor, float toughness, float knockback, int fire, int blast, int acid, int width, int height) {
        this.armor = armor;
        this.toughness = toughness;
        this.knockback = knockback;
        this.fire = fire;
        this.blast = blast;
        this.acid = acid;
        this.width = width;
        this.height = height;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean hasGrid() {
        return width > 0;
    }
}
