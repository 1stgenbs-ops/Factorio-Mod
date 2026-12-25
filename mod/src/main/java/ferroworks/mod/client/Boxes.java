package ferroworks.mod.client;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws boxes that may be turned any way, for the parts of machines that are not made of blocks. A picture covers one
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
        now = light;
        if (light < 0) {
            at.transformPosition((xa + xb) / 2, (ya + yb) / 2, (za + zb) / 2, middle);
            now = r.light(BlockPos.containing(middle.x + r.cx, middle.y + r.cy, middle.z + r.cz).asLong());
        }
        mirrored = at.determinant() < 0;
        float w = xb - xa, h = yb - ya, d = zb - za;
        face(xa, yb, za, 0, 0, d, w, 0, 0, 0, 1, 0);
        face(xa, ya, zb, 0, 0, -d, w, 0, 0, 0, -1, 0);
        face(xa, yb, zb, 0, -h, 0, w, 0, 0, 0, 0, 1);
        face(xb, yb, za, 0, -h, 0, -w, 0, 0, 0, 0, -1);
        face(xa, yb, za, 0, -h, 0, 0, 0, d, -1, 0, 0);
        face(xb, yb, zb, 0, -h, 0, 0, 0, -d, 1, 0, 0);
        return this;
    }

    /** One side: its upper left corner, the way down, the way to the right, and where it looks to. */
    private void face(float x, float y, float z, float dx, float dy, float dz, float ax, float ay, float az, float nx, float ny, float nz) {
        at.transformPosition(x, y, z, corner);
        at.transformDirection(nx, ny, nz, normal);
        // The camera is in the middle, so this side looks away from it.
        if (corner.dot(normal) >= 0) return;
        at.transformDirection(dx, dy, dz, down);
        at.transformDirection(ax, ay, az, along);
        float height = Math.abs(dx + dy + dz), width = Math.abs(ax + ay + az);
        // As bright as the sides of blocks, and in between for those that are turned.
        float shade = normal.x * normal.x * 0.6F + normal.z * normal.z * 0.8F + normal.y * normal.y * (normal.y > 0 ? 1 : 0.5F);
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
