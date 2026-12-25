package ferroworks.mod.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Draws the giant pumpjack. Its cranks turn, two rods push the back of the beam up and pull it down, and the horsehead at
 * the front lifts the rod in the well. All places are in blocks from the lower left corner of the front.
 */
final class GiantPumpjack {
    /** The bearing on the mast, the axis of the cranks, and the middle of the machine across the front. */
    static final float BEAM_Y = 5, BEAM_Z = 4.5F, CRANK_Y = 2.2F, CRANK_Z = 7.5F, MIDDLE = 1.5F;
    /** From the bearing to the rods, how far these are from the axis of the cranks, and how long they are. */
    static final float BACK = 3, THROW = 0.7F, ROD = 2.8F;
    /** From the bearing to the well. The front of the horsehead is a part of a circle, so its cable always hangs straight. */
    private static final float FRONT = 4, HEAD = 0.13F;
    /** Where the cable ends while the beam is level. */
    private static final float CARRIER = 2.25F;
    private static final int RED = 0xBE4030, CREAM = 0xE8DDC4, DARK = 0x5A6068, WHITE = 0xFFFFFF;

    private final Boxes b;
    private final Matrix4f base;
    private final TextureAtlasSprite paint = FactoryRenderer.atlas("block/giant_paint"), steel = FactoryRenderer.atlas("block/giant_steel"), stripes = FactoryRenderer.atlas("block/giant_stripes");

    private GiantPumpjack(Boxes b) {
        this.b = b;
        base = new Matrix4f(b.at);
    }

    static void draw(BigRenderer machine, float angle) {
        GiantPumpjack p = new GiantPumpjack(machine.boxes());
        float crank = angle * Mth.TWO_PI, tilt = tilt(crank);
        p.frame();
        p.beam(tilt);
        p.cranks(crank, tilt);
        p.well(tilt);
    }

    /** How far the back of the beam is up while the cranks stand like this. The rods do not change their length. */
    static float tilt(float crank) {
        float z = CRANK_Z + THROW * Mth.cos(crank) - BEAM_Z, y = CRANK_Y + THROW * Mth.sin(crank) - BEAM_Y, far = Mth.sqrt(z * z + y * y);
        return (float) (Mth.atan2(y, z) + Math.acos((BACK * BACK + far * far - ROD * ROD) / (2 * BACK * far)));
    }

    /** Moves everything that comes next to this axis and turns it there, so that what was behind goes up. */
    private void turned(float y, float z, float angle) {
        b.at.set(base).translate(MIDDLE, y, z).rotateX(-angle);
    }

    /** What does not move: the mast, the gearbox and the motor. */
    private void frame() {
        b.at.set(base);
        b.with(DARK, steel);
        // Two girders carry everything.
        b.box(0.3F, 0.5F, 1.1F, 0.55F, 0.62F, 8.9F).box(2.45F, 0.5F, 1.1F, 2.7F, 0.62F, 8.9F);
        b.with(CREAM, paint);
        float low = 0.6F, top = BEAM_Y - 0.22F;
        for (int side = -1; side <= 1; side += 2) {
            for (int end = -1; end <= 1; end += 2) {
                b.bar(MIDDLE + side * 0.95F, low, BEAM_Z + end * 1.25F, MIDDLE + side * 0.34F, top, BEAM_Z + end * 0.16F, 0.085F);
            }
        }
        for (int i = 1; i <= 3; i++) {
            float up = i * 0.25F, y = Mth.lerp(up, low, top), x = Mth.lerp(up, 0.95F, 0.34F), z = Mth.lerp(up, 1.25F, 0.16F);
            for (int s = -1; s <= 1; s += 2) {
                b.bar(MIDDLE - x, y, BEAM_Z + s * z, MIDDLE + x, y, BEAM_Z + s * z, 0.045F);
                b.bar(MIDDLE + s * x, y, BEAM_Z - z, MIDDLE + s * x, y, BEAM_Z + z, 0.045F);
            }
        }
        // A ladder on the back of the mast.
        b.with(DARK, steel);
        for (int i = 0; i < 10; i++) {
            float up = (i + 0.5F) / 10, y = Mth.lerp(up, low, top), z = BEAM_Z + Mth.lerp(up, 1.25F, 0.16F) + 0.08F;
            b.box(MIDDLE - 0.16F, y - 0.02F, z - 0.02F, MIDDLE + 0.16F, y + 0.02F, z + 0.02F);
        }
        for (int s = -1; s <= 1; s += 2) b.bar(MIDDLE + s * 0.17F, low, BEAM_Z + 1.33F, MIDDLE + s * 0.17F, top, BEAM_Z + 0.24F, 0.025F);
        b.box(MIDDLE - 0.46F, top - 0.04F, BEAM_Z - 0.28F, MIDDLE + 0.46F, top + 0.06F, BEAM_Z + 0.28F);
        for (int s = -1; s <= 1; s += 2) b.box(MIDDLE + s * 0.38F - 0.08F, top + 0.06F, BEAM_Z - 0.14F, MIDDLE + s * 0.38F + 0.08F, BEAM_Y + 0.14F, BEAM_Z + 0.14F);
        // Gearbox.
        b.box(0.85F, 0.5F, 6.7F, 2.15F, 0.95F, 8.25F);
        b.with(RED, paint).box(1, 0.95F, 6.95F, 2, 2.6F, 8.05F).box(1.12F, 2.6F, 7.1F, 1.88F, 2.75F, 7.9F);
        b.with(DARK, steel).box(0.92F, CRANK_Y - 0.2F, CRANK_Z - 0.2F, 2.08F, CRANK_Y + 0.2F, CRANK_Z + 0.2F);
        // Motor, and the guard over its belt.
        b.box(1.1F, 0.62F, 8.3F, 1.85F, 1.25F, 8.92F);
        b.with(CREAM, paint).box(1.2F, 1.25F, 8.4F, 1.75F, 1.32F, 8.82F);
        b.with(WHITE, stripes).box(2, 0.75F, 7.7F, 2.18F, 1.2F, 8.85F);
    }

    private void beam(float tilt) {
        turned(BEAM_Y, BEAM_Z, tilt);
        b.with(DARK, steel).box(-0.5F, -0.09F, -0.09F, 0.5F, 0.09F, 0.09F);
        // A girder: one plate that stands, and two that lie.
        b.with(RED, paint).box(-0.09F, -0.2F, -3.4F, 0.09F, 0.2F, BACK + 0.15F);
        b.box(-0.26F, 0.2F, -3.3F, 0.26F, 0.28F, BACK + 0.15F).box(-0.26F, -0.28F, -3.3F, 0.26F, -0.2F, BACK + 0.15F);
        for (int i = -2; i <= 2; i++) {
            if (i != 0) b.box(-0.22F, -0.2F, i * 1.1F - 0.04F, 0.22F, 0.2F, i * 1.1F + 0.04F);
        }
        // The bar at which the rods pull.
        b.with(DARK, steel).box(-1.33F, -0.1F, BACK - 0.1F, 1.33F, 0.1F, BACK + 0.1F);
        for (int i = -2; i <= 2; i++) {
            turned(BEAM_Y, BEAM_Z, tilt + i * HEAD);
            float half = FRONT * HEAD / 2 + 0.03F, deep = 0.95F - 0.14F * Math.abs(i);
            b.with(CREAM, paint).box(-0.3F, -half, -FRONT + 0.03F, 0.3F, half, -FRONT + deep);
            for (int s = -1; s <= 1; s += 2) b.with(DARK, steel).box(s * 0.18F - 0.025F, -half, -FRONT - 0.02F, s * 0.18F + 0.025F, half, -FRONT + 0.03F);
        }
    }

    private void cranks(float crank, float tilt) {
        turned(CRANK_Y, CRANK_Z, crank);
        b.with(DARK, steel).box(-1.16F, -0.1F, -0.1F, 1.16F, 0.1F, 0.1F);
        for (int s = -1; s <= 1; s += 2) {
            float x = s * 1.02F;
            b.with(CREAM, paint).box(x - 0.09F, -0.15F, -0.5F, x + 0.09F, 0.15F, THROW + 0.14F);
            // The weights balance the rods in the well.
            b.with(RED, paint).box(x - 0.13F, -0.55F, -1.12F, x + 0.13F, 0.55F, -0.4F);
            b.with(WHITE, stripes).box(x - 0.12F, -0.36F, -1.3F, x + 0.12F, 0.36F, -1.12F);
            b.with(DARK, steel).box(Math.min(x, s * 1.33F), -0.07F, THROW - 0.07F, Math.max(x, s * 1.33F), 0.07F, THROW + 0.07F);
        }
        float z = CRANK_Z + THROW * Mth.cos(crank), y = CRANK_Y + THROW * Mth.sin(crank);
        float backZ = BEAM_Z + BACK * Mth.cos(tilt), backY = BEAM_Y + BACK * Mth.sin(tilt);
        b.at.set(base);
        b.with(CREAM, paint);
        for (int s = -1; s <= 1; s += 2) b.bar(MIDDLE + s * 1.25F, y, z, MIDDLE + s * 1.25F, backY, backZ, 0.07F);
    }

    /** The cable, and the rod that goes up and down in the well. */
    private void well(float tilt) {
        b.at.set(base);
        // The cable is wound up as far as the head turns.
        float z = BEAM_Z - FRONT, y = CARRIER - FRONT * tilt;
        b.with(DARK, steel);
        for (int s = -1; s <= 1; s += 2) b.box(MIDDLE + s * 0.18F - 0.025F, y, z - 0.025F, MIDDLE + s * 0.18F + 0.025F, BEAM_Y, z + 0.025F);
        b.with(RED, paint).box(MIDDLE - 0.28F, y - 0.12F, z - 0.1F, MIDDLE + 0.28F, y, z + 0.1F);
        b.with(WHITE, steel).box(MIDDLE - 0.04F, 0.9F, z - 0.04F, MIDDLE + 0.04F, y + 0.14F, z + 0.04F);
    }
}
