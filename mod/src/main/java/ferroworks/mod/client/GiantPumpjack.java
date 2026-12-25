package ferroworks.mod.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Draws the giant pumpjack. Its cranks turn, two rods push the back of the beam up and pull it down, and the horsehead at
 * the front lifts the rod in the well. All places are in blocks from the lower left corner of the front.
 */
final class GiantPumpjack {
    /** The bearing on the post, the axis of the cranks, and the middle of the machine across the front. */
    static final float BEAM_Y = 2.75F, BEAM_Z = 2.5F, CRANK_Y = 1.25F, CRANK_Z = 3.9F, MIDDLE = 1.5F;
    /** From the bearing to the rods, how far these are from the axis of the cranks, and how long they are. */
    static final float BACK = 1.4F, THROW = 0.32F, ROD = 1.5F;
    /** From the bearing to the well. The front of the horsehead is a part of a circle, so its cable always hangs straight. */
    private static final float FRONT = 2, HEAD_LOW = -0.36F, HEAD_HIGH = 0.4F;
    /** Where the cable ends while the beam is level, and how thick the slab is on which everything stands. */
    private static final float CARRIER = 1.62F, PAD = 0.25F;
    private static final int GREEN = 0x4A7F70, DEEP = 0x35594F, AMBER = 0xDDA436, DARK = 0x4B525B, LIGHT = 0xB9C0C6, WHITE = 0xFFFFFF;

    private final Boxes b;
    private final Matrix4f base;
    private final TextureAtlasSprite paint = FactoryRenderer.atlas("block/giant_paint"), pad = FactoryRenderer.atlas("block/giant_pad");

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

    /** What does not move: the post, the gearbox and the motor. */
    private void frame() {
        // The slab under the parts through which nobody can walk. The rest of it is made of blocks.
        b.at.set(base);
        b.with(WHITE, pad).box(1, 0, 2, 2, PAD, 4);
        b.at.set(base).translate(MIDDLE, 0, 0);
        b.with(DARK, paint).box(-0.56F, PAD, 1.5F, 0.56F, PAD + 0.1F, 4.85F);
        float low = PAD + 0.1F, top = BEAM_Y + 0.05F;
        for (int s = -1; s <= 1; s += 2) {
            float in = s < 0 ? -0.46F : 0.28F, out = in + 0.18F;
            b.with(GREEN, paint);
            for (int end = -1; end <= 1; end += 2) {
                // A leg: wide at the foot, and narrow at the bearing.
                b.prism(in, out, BEAM_Z + end * 0.9F, low, BEAM_Z + end * 0.62F, low, BEAM_Z, top - 0.25F, BEAM_Z, top, BEAM_Z + end * 0.17F, top);
            }
            b.with(DEEP, paint).box(in + 0.03F, 1.12F, BEAM_Z - 0.52F, out - 0.03F, 1.32F, BEAM_Z + 0.52F);
            b.with(DARK, paint).disc(s < 0 ? -0.53F : 0.26F, s < 0 ? -0.26F : 0.53F, BEAM_Z, BEAM_Y, 0.2F);
        }
        b.with(DEEP, paint).box(-0.28F, 1.14F, BEAM_Z - 0.09F, 0.28F, 1.3F, BEAM_Z + 0.09F);
        // Gearbox.
        b.with(GREEN, paint).prism(-0.42F, 0.42F, 3.42F, low, 4.38F, low, 4.38F, 1.4F, 4.16F, 1.66F, 3.64F, 1.66F, 3.42F, 1.4F);
        b.with(DEEP, paint).box(-0.46F, low, 3.36F, 0.46F, low + 0.14F, 4.44F).box(-0.46F, CRANK_Y - 0.05F, 3.38F, 0.46F, CRANK_Y + 0.05F, 4.42F);
        // Motor.
        b.with(DARK, paint).disc(-0.34F, 0.34F, 4.64F, 0.62F, 0.21F).box(-0.26F, low, 4.5F, 0.26F, 0.5F, 4.78F);
        b.with(AMBER, paint).disc(-0.38F, -0.34F, 4.64F, 0.62F, 0.15F).disc(0.34F, 0.38F, 4.64F, 0.62F, 0.15F);
    }

    private void beam(float tilt) {
        turned(BEAM_Y, BEAM_Z, tilt);
        b.with(LIGHT, paint).disc(-0.57F, 0.57F, 0, 0, 0.08F);
        // A girder that is highest at the bearing.
        float front = -1.4F, back = BACK + 0.16F, end = 0.15F, high = 0.24F;
        b.with(GREEN, paint).prism(-0.13F, 0.13F, front, -end, 0, -high, back, -end, back, end, 0, high, front, end);
        b.with(DEEP, paint);
        for (int s = -1; s <= 1; s += 2) {
            float in = s * 0.01F, out = s * 0.07F;
            b.prism(-0.2F, 0.2F, front, s * end + in, 0, s * high + in, 0, s * high + out, front, s * end + out);
            b.prism(-0.2F, 0.2F, 0, s * high + in, back, s * end + in, back, s * end + out, 0, s * high + out);
        }
        // The bar at which the rods pull.
        b.with(DARK, paint).disc(-1.02F, 1.02F, BACK, 0, 0.1F);
        // The horsehead.
        int parts = 8;
        float[] shape = new float[2 * (parts + 3)];
        for (int i = 0; i <= parts; i++) {
            float a = Mth.lerp((float) i / parts, HEAD_HIGH, HEAD_LOW);
            shape[2 * i] = -(FRONT - 0.03F) * Mth.cos(a);
            shape[2 * i + 1] = (FRONT - 0.03F) * Mth.sin(a);
        }
        shape[2 * parts + 2] = shape[2 * parts + 4] = -1.28F;
        shape[2 * parts + 3] = -0.26F;
        shape[2 * parts + 5] = 0.26F;
        b.with(AMBER, paint).prism(-0.23F, 0.23F, shape);
        b.with(DARK, paint);
        for (int i = 0; i < parts; i++) {
            float x = shape[2 * i], y = shape[2 * i + 1], x1 = shape[2 * i + 2], y1 = shape[2 * i + 3], out = FRONT / (FRONT - 0.03F);
            for (int s = -1; s <= 1; s += 2) b.prism(s * 0.12F - 0.03F, s * 0.12F + 0.03F, x, y, x1, y1, x1 * out, y1 * out, x * out, y * out);
        }
    }

    private void cranks(float crank, float tilt) {
        turned(CRANK_Y, CRANK_Z, crank);
        b.with(LIGHT, paint).disc(-0.86F, 0.86F, 0, 0, 0.1F);
        // Arm and weight are one piece: narrow at the rod, and round and heavy on the other side.
        int parts = 8;
        float[] shape = new float[2 * (parts + 3)];
        for (int i = 0; i <= parts; i++) {
            float a = Mth.lerp((float) i / parts, -0.95F, 0.95F);
            shape[2 * i] = -0.74F * Mth.cos(a);
            shape[2 * i + 1] = 0.74F * Mth.sin(a);
        }
        shape[2 * parts + 2] = shape[2 * parts + 4] = THROW + 0.12F;
        shape[2 * parts + 3] = 0.13F;
        shape[2 * parts + 5] = -0.13F;
        for (int s = -1; s <= 1; s += 2) {
            float in = Math.min(s * 0.58F, s * 0.8F);
            b.with(AMBER, paint).prism(in, in + 0.22F, shape);
            b.with(DARK, paint).disc(Math.min(s * 0.8F, s * 1.02F), Math.max(s * 0.8F, s * 1.02F), THROW, 0, 0.08F);
        }
        float z = CRANK_Z + THROW * Mth.cos(crank), y = CRANK_Y + THROW * Mth.sin(crank);
        float backZ = BEAM_Z + BACK * Mth.cos(tilt), backY = BEAM_Y + BACK * Mth.sin(tilt);
        b.at.set(base);
        b.with(GREEN, paint);
        for (int s = -1; s <= 1; s += 2) b.bar(MIDDLE + s * 0.93F, y, z, MIDDLE + s * 0.93F, backY, backZ, 0.075F);
    }

    /** The cable, and the rod that goes up and down in the well. */
    private void well(float tilt) {
        b.at.set(base);
        // The cable is wound up as far as the head turns.
        float z = BEAM_Z - FRONT, y = CARRIER - FRONT * tilt;
        b.with(DARK, paint);
        for (int s = -1; s <= 1; s += 2) b.box(MIDDLE + s * 0.12F - 0.03F, y, z - 0.03F, MIDDLE + s * 0.12F + 0.03F, BEAM_Y, z + 0.03F);
        b.box(MIDDLE - 0.21F, y - 0.1F, z - 0.09F, MIDDLE + 0.21F, y, z + 0.09F);
        b.with(LIGHT, paint).box(MIDDLE - 0.045F, 0.8F, z - 0.045F, MIDDLE + 0.045F, y + 0.1F, z + 0.045F);
    }
}
