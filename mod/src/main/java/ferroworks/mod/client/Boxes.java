package ferroworks.mod.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws boxes and plates that may be turned any way, for the parts of machines that are not made of blocks. A picture covers one
 * block, so parts of any length look as if they were made of the same material.
 */
final class Boxes {
    private final FactoryRenderer r;
    /** From the coordinates of a part to those around the camera. Whoever draws may change it. */
    final Matrix4f at = new Matrix4f();
    /** Reused, because there are thousands of corners in each frame. */
    private final Vector3f corner = new Vector3f(), down = new Vector3f(), along = new Vector3f(), normal = new Vector3f(), middle = new Vector3f();
    private TextureAtlasSprite sprite;
    /** How bright it is here. Below 0, every box looks for itself. */
    int light = -1;
    private int now;
    /** True when left and right are the other way round, as they are for someone in front of a machine that looks at him. */
    private boolean mirrored;

    Boxes(FactoryRenderer r) {
        this.r = r;
    }

    /** Everything that comes next has this colour and picture. */
    Boxes with(int tint, TextureAtlasSprite s) {
        r.tint = tint;
        sprite = s;
        return this;
    }

    /** A box between two corners, in blocks. The first corner has the smaller numbers. */
    Boxes box(float xa, float ya, float za, float xb, float yb, float zb) {
        look((xa + xb) / 2, (ya + yb) / 2, (za + zb) / 2);
        float w = xb - xa, h = yb - ya, d = zb - za;
        face(xa, yb, za, 0, 0, d, w, 0, 0, 0, 1, 0);
        face(xa, ya, zb, 0, 0, -d, w, 0, 0, 0, -1, 0);
        face(xa, yb, zb, 0, -h, 0, w, 0, 0, 0, 0, 1);
        face(xb, yb, za, 0, -h, 0, -w, 0, 0, 0, 0, -1);
        face(xa, yb, za, 0, -h, 0, 0, 0, d, -1, 0, 0);
        face(xb, yb, zb, 0, -h, 0, 0, 0, -d, 1, 0, 0);
        return this;
    }

    /** Finds out what is the same for all sides of a part, by its middle. */
    private void look(float x, float y, float z) {
        now = light;
        if (light < 0) {
            at.transformPosition(x, y, z, middle);
            now = r.light(BlockPos.containing(middle.x + r.cx, middle.y + r.cy, middle.z + r.cz).asLong());
        }
        mirrored = at.determinant() < 0;
    }

    /** One side: its upper left corner, the way down, the way to the right, and where it looks to. */
    private void face(float x, float y, float z, float dx, float dy, float dz, float ax, float ay, float az, float nx, float ny, float nz) {
        // The camera is in the middle, so another side may look away from it.
        if (!faces(x, y, z, nx, ny, nz)) return;
        at.transformDirection(dx, dy, dz, down);
        at.transformDirection(ax, ay, az, along);
        float height = Math.abs(dx + dy + dz), width = Math.abs(ax + ay + az);
        float shade = shade();
        for (float v = 0; v < height - 1e-4F; v++) {
            float v1 = Math.min(height, v + 1);
            for (float u = 0; u < width - 1e-4F; u++) {
                float u1 = Math.min(width, u + 1);
                vertex(u / width, v / height, 0, 0, shade);
                if (mirrored) vertex(u1 / width, v / height, u1 - u, 0, shade);
                else vertex(u / width, v1 / height, 0, v1 - v, shade);
                vertex(u1 / width, v1 / height, u1 - u, v1 - v, shade);
                if (mirrored) vertex(u / width, v1 / height, 0, v1 - v, shade);
                else vertex(u1 / width, v / height, u1 - u, 0, shade);
            }
        }
    }

    /**
     * A plate with any convex outline that is as thick as from xa to xb. The outline goes from the back over the top to the
     * front or the other way round, as pairs of z and y. The picture is stretched if the plate is larger than one block.
     */
    Boxes prism(float xa, float xb, float... outline) {
        int n = outline.length / 2;
        float area = 0, z = 0, y = 0, left = Float.MAX_VALUE, right = -left, low = left, high = -left;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += outline[2 * i] * outline[2 * j + 1] - outline[2 * j] * outline[2 * i + 1];
            z += outline[2 * i] / n;
            y += outline[2 * i + 1] / n;
            left = Math.min(left, outline[2 * i]);
            right = Math.max(right, outline[2 * i]);
            low = Math.min(low, outline[2 * i + 1]);
            high = Math.max(high, outline[2 * i + 1]);
        }
        look((xa + xb) / 2, y, z);
        float size = Math.max(1, Math.max(right - left, high - low));
        boolean back = area < 0;
        for (int side = 0; side < 2; side++) {
            float x = side == 0 ? xa : xb;
            if (!faces(x, outline[1], outline[0], side == 0 ? -1 : 1, 0, 0)) continue;
            boolean turn = back != (side == 1) != mirrored;
            for (int i = 1; i + 1 < n; i += 2) {
                int[] quad = {0, i, i + 1, Math.min(i + 2, n - 1)};
                for (int k = 0; k < 4; k++) {
                    int p = quad[turn ? 3 - k : k];
                    point(x, outline[2 * p + 1], outline[2 * p], (outline[2 * p] - left) / size, (high - outline[2 * p + 1]) / size);
                }
            }
        }
        for (int i = 0; i < n; i++) {
            int p = back ? (i + 1) % n : i, q = back ? i : (i + 1) % n;
            float za = outline[2 * p], ya = outline[2 * p + 1], zb = outline[2 * q], yb = outline[2 * q + 1], length = Mth.sqrt((zb - za) * (zb - za) + (yb - ya) * (yb - ya));
            if (length < 1e-4F || !faces(xa, ya, za, 0, (za - zb) / length, (yb - ya) / length)) continue;
            float u = Math.min(1, xb - xa), v = Math.min(1, length);
            point(xa, ya, za, 0, 0);
            if (mirrored) point(xa, yb, zb, 0, v);
            else point(xb, ya, za, u, 0);
            point(xb, yb, zb, u, v);
            if (mirrored) point(xb, ya, za, u, 0);
            else point(xa, yb, zb, 0, v);
        }
        return this;
    }

    /** A round piece around an axis from the left to the right. */
    Boxes disc(float xa, float xb, float z, float y, float radius) {
        float[] outline = new float[16];
        for (int i = 0; i < 8; i++) {
            float a = (i + 0.5F) * Mth.PI / 4;
            outline[2 * i] = z + radius * Mth.cos(a);
            outline[2 * i + 1] = y + radius * Mth.sin(a);
        }
        return prism(xa, xb, outline);
    }

    /** Whether the camera sees a surface with this point that looks to there. What comes next is as bright as that surface. */
    private boolean faces(float x, float y, float z, float nx, float ny, float nz) {
        at.transformPosition(x, y, z, corner);
        at.transformDirection(nx, ny, nz, normal);
        return corner.dot(normal) < 0;
    }

    /** As bright as the sides of blocks, and in between for those that are turned. */
    private float shade() {
        return normal.x * normal.x * 0.6F + normal.z * normal.z * 0.8F + normal.y * normal.y * (normal.y > 0 ? 1 : 0.5F);
    }

    private void point(float x, float y, float z, float u, float v) {
        at.transformPosition(x, y, z, corner);
        r.vertex(corner.x, corner.y, corner.z, sprite.getU(u), sprite.getV(v), now, shade());
    }

    private void vertex(float a, float d, float u, float v, float shade) {
        r.vertex(corner.x + along.x * a + down.x * d, corner.y + along.y * a + down.y * d, corner.z + along.z * a + down.z * d, sprite.getU(u), sprite.getV(v), now, shade);
    }

    /** A bar with a square cross-section between two points. */
    Boxes bar(float xa, float ya, float za, float xb, float yb, float zb, float half) {
        Matrix4f before = new Matrix4f(at);
        float x = xb - xa, y = yb - ya, z = zb - za, flat = Mth.sqrt(x * x + z * z);
        at.translate(xa, ya, za).rotateY((float) Mth.atan2(x, z)).rotateX((float) -Mth.atan2(y, flat));
        box(-half, -half, 0, half, half, Mth.sqrt(x * x + y * y + z * z));
        at.set(before);
        return this;
    }
}
