package ferroworks.mod.armor;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** What goes into the grid of an armour. Energy is counted in kilojoules, power in kilowatts. */
public enum Gear implements StringRepresentable {
    PORTABLE_SOLAR_PANEL(1, 1, 30, 0, 0),
    PORTABLE_FISSION_REACTOR(4, 4, 750, 0, 0),
    PERSONAL_BATTERY(1, 2, 0, 0, 20_000),
    PERSONAL_BATTERY_MK2(1, 2, 0, 0, 100_000),
    ENERGY_SHIELD(2, 2, 0, 240, 0),
    ENERGY_SHIELD_MK2(2, 2, 0, 360, 0),
    EXOSKELETON(2, 4, 0, 200, 0),
    NIGHT_VISION(2, 2, 0, 10, 0),
    BELT_IMMUNITY(1, 1, 0, 100, 0),
    PERSONAL_LASER_DEFENSE(2, 2, 0, 75, 220),
    DISCHARGE_DEFENSE(2, 2, 0, 0, 4040),
    PERSONAL_ROBOPORT(2, 2, 0, 0, 35_000),
    PERSONAL_ROBOPORT_MK2(2, 2, 0, 0, 35_000);

    /** An exoskeleton makes this much faster, in percent. */
    public static final int SPEED = 30;
    /** What a shot of a laser takes, and its damage. Five points are one health. */
    public static final int SHOT = 50, SHOT_DAMAGE = 10, LASER_RANGE = 15;
    public static final double SHOTS = 1.5;
    public static final int DISCHARGE = 4040, DISCHARGE_DAMAGE = 100, DISCHARGE_RANGE = 8;

    public static final Codec<Gear> CODEC = StringRepresentable.fromEnum(Gear::values);
    static final StreamCodec<ByteBuf, Gear> STREAM = ByteBufCodecs.VAR_INT.map(i -> values()[Math.floorMod(i, values().length)], Gear::ordinal);

    public final int width, height;
    /** Kilowatts that it makes, and that it needs while it works. */
    public final int makes, uses;
    /** Kilojoules that it adds to the store of the armour. */
    public final int stores;

    Gear(int width, int height, int makes, int uses, int stores) {
        this.width = width;
        this.height = height;
        this.makes = makes;
        this.uses = uses;
        this.stores = stores;
    }

    /** Tenths of a health that a shield holds. */
    public int shield() {
        return this == ENERGY_SHIELD ? 50 : this == ENERGY_SHIELD_MK2 ? 150 : 0;
    }

    /** Robots that a roboport can have in the air. */
    public int robots() {
        return this == PERSONAL_ROBOPORT ? 10 : this == PERSONAL_ROBOPORT_MK2 ? 25 : 0;
    }

    /** The side of the square that a single roboport covers. */
    public int area() {
        return this == PERSONAL_ROBOPORT ? 30 : this == PERSONAL_ROBOPORT_MK2 ? 40 : 0;
    }

    /** False for what has nothing to switch off. */
    public boolean canSwitch() {
        return makes == 0 && (stores == 0 || robots() > 0 || this == PERSONAL_LASER_DEFENSE || this == DISCHARGE_DEFENSE);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Override
    public String getSerializedName() {
        return id();
    }
}
