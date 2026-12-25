package ferroworks.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Names of directions on the ground. */
public final class Compass {
    private Compass() {}

    private static final String[] NAMES = {"north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"};

    /** The direction of something that is this far to the east and to the south. */
    static String name(double east, double south) {
        return NAMES[Math.floorMod(Math.round(Math.toDegrees(Math.atan2(east, -south)) / 45), 8)];
    }

    public static Component towards(double east, double south) {
        return Component.translatable("message.ferroworks.direction." + name(east, south));
    }

    public static Component towards(BlockPos from, BlockPos to) {
        return towards(to.getX() - from.getX(), to.getZ() - from.getZ());
    }
}
