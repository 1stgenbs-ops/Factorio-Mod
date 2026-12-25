package ferroworks.mod.client;

import ferroworks.core.Dir;
import ferroworks.core.Pos;
import ferroworks.core.Shape;
import ferroworks.core.node.Body;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Draws what moves or glows in big machines: hot coils and metal, liquid on trays, rotors, and the fluid in tanks. */
final class BigRenderer {
    private static final double RANGE = 96;
    private static final int HOT = 0xFF9A3C, COLD = 0x5A2A20, SWEEP = 0xBFE8FF, FAULT = 0xFF4038;
    /** What the liquid looks like from the bottom to the top of a tower. */
    private static final int HEAVY = 0x3A2218, MIDDLE = 0xC0702A, LIGHT = 0xF2D88A;
    /** Fuel that rests and fuel at work, and the light around it. */
    private static final int STILL = 0x12283C, BRIGHT = 0xA4F2FF, HAZE = 0x2E9CFF;
    private static final int WATER = 0x4A86C8;
    /** The bars of a battery that is almost empty, and of a full one. */
    private static final int LOW = 0xFF7A3C, FULL = 0x58F0D0;

    private final FactoryRenderer r;
    private final BigLook look;
    private final Body body;
    private final Shape.Size size;
    /** Directions across the front and into the machine, and the corner of the cell at the bottom left of the front. */
    private final float rx, rz, dx, dz, x0, y0, z0;

    private BigRenderer(FactoryRenderer r, BigLook look) {
        this.r = r;
        this.look = look;
        body = look.body;
        size = body.size();
        // Joined blocks are counted along the axes, just like in a machine that looks north.
        Dir front = body.shape == Shape.JOINED ? Dir.NORTH : body.control.dir;
        rx = front.right().dx;
        rz = front.right().dz;
        dx = -front.dx;
        dz = -front.dz;
        // The corner is half a block to the left and to the front of the middle of the first cell.
        long first = body.at(0, 0, 0);
        x0 = (float) (Pos.x(first) - r.cx) + 0.5F - rx / 2 - dx / 2;
        y0 = (float) (Pos.y(first) - r.cy);
        z0 = (float) (Pos.z(first) - r.cz) + 0.5F - rz / 2 - dz / 2;
    }

    private static boolean seen(BigLook l, Frustum view) {
        AABB box = Bodies.box(l.body);
        // Some have parts on the roof.
        if (BigLook.PAINT.containsKey(l.body.shape)) box = box.inflate(0.5, 0, 0.5).expandTowards(0, 2, 0);
        return box.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) <= RANGE * RANGE && view.isVisible(box);
    }

    /** The parts that one can see through. */
    static void renderClear(FactoryRenderer r, Frustum view) {
        for (BigLook l : ClientFactory.INSTANCE.big.values()) {
            if (l.body.shape != Shape.REACTOR && l.body.shape != Shape.VESSEL && l.body.shape != Shape.MIXER || !l.info.complete() || !seen(l, view)) continue;
            BigRenderer b = new BigRenderer(r, l);
            if (l.body.shape == Shape.REACTOR) b.haze(l.power(r.rest));
            else b.brew(l.power(r.rest));
        }
        r.tint = 0xFFFFFF;
        r.alpha = 255;
    }

    static void render(FactoryRenderer r, Frustum view) {
        for (BigLook l : ClientFactory.INSTANCE.big.values()) {
            if (!seen(l, view)) continue;
            BigRenderer b = new BigRenderer(r, l);
            if (l.info.complete()) b.inside();
            else b.fault();
            r.tint = 0xFFFFFF;
        }
    }

    /** For parts that are turned, in blocks from the lower left corner of the front like everything else here. */
    Boxes boxes() {
        Boxes b = new Boxes(r);
        b.at.set(rx, 0, rz, 0, 0, 1, 0, 0, dx, 0, dz, 0, x0, y0, z0, 1);
        return b;
    }

    // ---- Points of the machine ----

    /** A corner of a face, by its distance from the left, the bottom and the front. */
    private void vertex(float x, float y, float z, float u, float v, int light, float shade) {
        r.vertex(x0 + rx * x + dx * z, y0 + y, z0 + rz * x + dz * z, u, v, light, shade);
    }

    private void beam(float xa, float ya, float za, float xb, float yb, float zb, float half, TextureAtlasSprite s, int light) {
        r.beam(x0 + rx * xa + dx * za, y0 + ya, z0 + rz * xa + dz * za, x0 + rx * xb + dx * zb, y0 + yb, z0 + rz * xb + dz * zb, half, s, light);
    }

    /** A flat surface that is seen from above, in pieces of one block. */
    private void surface(float xa, float za, float xb, float zb, float y, TextureAtlasSprite s, int light) {
        for (float x = xa; x < xb; x++) {
            for (float z = za; z < zb; z++) {
                float w = Math.min(1, xb - x), d = Math.min(1, zb - z);
                vertex(x, y, z, s.getU0(), s.getV0(), light, 1);
                vertex(x, y, z + d, s.getU0(), s.getV(d), light, 1);
                vertex(x + w, y, z + d, s.getU(w), s.getV(d), light, 1);
                vertex(x + w, y, z, s.getU(w), s.getV0(), light, 1);
            }
        }
    }

    /** An upright surface between two points of the floor plan. It is seen from the side that is on the right on the way. */
    private void side(float xa, float za, float xb, float zb, float ya, float yb, TextureAtlasSprite s, int light) {
        float length = Math.abs(xb - xa) + Math.abs(zb - za);
        for (float t = 0; t < length; t++) {
            float w = Math.min(1, length - t), p = t / length, q = (t + w) / length;
            float xp = Mth.lerp(p, xa, xb), zp = Mth.lerp(p, za, zb), xq = Mth.lerp(q, xa, xb), zq = Mth.lerp(q, za, zb);
            for (float y = ya; y < yb; y++) {
                float h = Math.min(1, yb - y);
                vertex(xp, y, zp, s.getU0(), s.getV1(), light, 0.8F);
                vertex(xq, y, zq, s.getU(w), s.getV1(), light, 0.8F);
                vertex(xq, y + h, zq, s.getU(w), s.getV(1 - h), light, 0.8F);
                vertex(xp, y + h, zp, s.getU0(), s.getV(1 - h), light, 0.8F);
            }
        }
    }

    /** Light inside, at least as bright as this. */
    private int light(float glow) {
        int there = r.light(body.at(size.width() / 2, size.height() / 2, size.depth() / 2));
        return LightTexture.pack(Math.max(LightTexture.block(there), (int) (glow * 15)), LightTexture.sky(there));
    }

    private static int mix(float t, int a, int b) {
        int red = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), green = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255), blue = (int) Mth.lerp(t, a & 255, b & 255);
        return red << 16 | green << 8 | blue;
    }

    // ---- Machines ----

    private void inside() {
        switch (body.shape) {
            case FURNACE -> furnace(look.power(r.rest));
            case TOWER -> tower(look.power(r.rest));
            case TURBINE -> turbine(look.angle(r.rest));
            case TANK -> tank(look.level(r.rest));
            case REACTOR -> reactor(look.power(r.rest), look.level(r.rest));
            case COOLER -> basin(look.power(r.rest));
            case VESSEL, MIXER -> stirrers(look.angle(r.rest));
            case LINE -> line(look.power(r.rest), look.angle(r.rest));
            case BANK -> bank(look.level(r.rest));
            case CENTRIFUGE -> centrifuge(look.power(r.rest), look.angle(r.rest));
            case OVEN -> oven(look.power(r.rest));
            case STUDY -> lens(look.power(r.rest), look.angle(r.rest));
            case MINE -> drill(look.angle(r.rest));
            case WELL -> pump(look.angle(r.rest));
            case BOILER -> fire(look.power(r.rest));
            case EXCHANGER -> tubes(look.power(r.rest));
            case ENGINE -> crankshaft(look.angle(r.rest));
            case GIANT -> GiantPumpjack.draw(this, look.angle(r.rest));
            case JOINED -> {}
        }
        if (BigLook.PAINT.containsKey(body.shape)) outside(look.power(r.rest), look.angle(r.rest));
        r.tint = 0xFFFFFF;
        float t = (ClientFactory.INSTANCE.ticks - look.since - r.rest) / BigLook.SWEEP;
        if (t > 1 || t < 0) return;
        r.tint = SWEEP;
        ring(-0.02F, size.height() * t, 0.06F, FactoryRenderer.atlas("block/glow"));
    }

    /** A band around the machine at this height. */
    private void ring(float out, float y, float half, TextureAtlasSprite s) {
        float w = size.width() - out, d = size.depth() - out;
        beam(out, y, out, w, y, out, half, s, LightTexture.FULL_BRIGHT);
        beam(w, y, out, w, y, d, half, s, LightTexture.FULL_BRIGHT);
        beam(w, y, d, out, y, d, half, s, LightTexture.FULL_BRIGHT);
        beam(out, y, d, out, y, out, half, s, LightTexture.FULL_BRIGHT);
    }

    /** The coils glow, and molten metal fills the hearth. */
    private void furnace(float heat) {
        if (heat < 0.02F) return;
        float beat = 0.93F + 0.07F * Mth.sin((ClientFactory.INSTANCE.ticks + 1 - r.rest) * 0.15F);
        int light = light(0.4F + 0.6F * heat);
        TextureAtlasSprite glow = FactoryRenderer.atlas("block/heating_coil_glow");
        r.tint = mix(heat * beat, COLD, HOT);
        float e = 0.005F;
        for (int y = 2; y < size.height() - 1; y++) {
            for (int x = 1; x < 4; x++) {
                for (int z = 1; z < 4; z++) {
                    if (body.shape.cell(size, x, y, z) != Shape.Cell.COIL) continue;
                    // Only the sides that look into the open middle and to the walls can be seen.
                    float a = x + 1 / 16F - e, b = x + 15 / 16F + e, c = z + 1 / 16F - e, d = z + 15 / 16F + e;
                    around(a, c, b, d, y, y + 1, glow, light);
                }
            }
        }
        r.tint = mix(heat, 0x702010, 0xFFFFFF);
        pool(1, 1.2F + 0.4F * heat, FactoryRenderer.atlas("block/molten_metal"), light);
    }

    /** The four upright sides of a box, seen from outside. */
    private void around(float xa, float za, float xb, float zb, float ya, float yb, TextureAtlasSprite s, int light) {
        side(xb, za, xa, za, ya, yb, s, light);
        side(xa, za, xa, zb, ya, yb, s, light);
        side(xa, zb, xb, zb, ya, yb, s, light);
        side(xb, zb, xb, za, ya, yb, s, light);
    }

    /** Liquid that fills the inside of a tower or furnace between two heights. */
    private void pool(float ya, float yb, TextureAtlasSprite s, int light) {
        surface(1.01F, 1.01F, 3.99F, 3.99F, yb, s, light);
        around(1.01F, 1.01F, 3.99F, 3.99F, ya, yb, s, light);
    }

    /** Liquid on every tray, thinner and brighter towards the top. */
    private void tower(float power) {
        if (power < 0.02F) return;
        TextureAtlasSprite s = FactoryRenderer.atlas("block/pipe_fluid");
        int light = light(0.5F), layers = size.height() - 4;
        for (int i = 0; i < layers; i++) {
            float t = layers == 1 ? 0.5F : (float) i / (layers - 1);
            r.tint = t < 0.5F ? mix(t * 2, HEAVY, MIDDLE) : mix(t * 2 - 1, MIDDLE, LIGHT);
            float wave = 0.02F * Mth.sin((ClientFactory.INSTANCE.ticks + 1 - r.rest) * 0.12F + i * 1.7F), y = i + 2 + 6 / 16F, top = y + 0.28F * power + wave * power;
            pool(y, top, s, light);
        }
        r.tint = HEAVY;
        pool(1, 1 + 0.6F * power, s, light);
    }

    /** A shaft with rings of blades on it. */
    private void turbine(float angle) {
        float middle = size.width() / 2F, reach = size.width() / 2F - 1.12F;
        int light = light(0.45F), blades = size.width() == 9 ? 18 : 14;
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/turbine_shaft"), blade = FactoryRenderer.atlas("block/turbine_blade");
        r.tint = 0xFFFFFF;
        rod(middle, 1, size.depth() - 1, 0.28F, angle, metal, light);
        for (int z = 2; z < size.depth() - 2; z++) {
            boolean there = Content.MACHINES.get("turbine_blade").get() == r.level.getBlockState(BlockPos.of(body.at(size.width() / 2 + 1, size.height() / 2, z))).getBlock();
            if (!there) continue;
            rod(middle, z + 0.2F, z + 0.8F, 0.5F, angle, metal, light);
            // Every other ring is turned a little, and all of them stand at a slant.
            float turn = angle * Mth.TWO_PI + (z % 2 == 0 ? 0 : Mth.PI / blades);
            for (int i = 0; i < blades; i++) blade(middle, z + 0.5F, turn + Mth.TWO_PI * i / blades, reach, blade, light);
        }
    }

    /** An eight-sided bar along the axis. */
    private void rod(float middle, float za, float zb, float radius, float angle, TextureAtlasSprite s, int light) {
        int sides = 8;
        for (int i = 0; i < sides; i++) {
            float a = (angle + (float) i / sides) * Mth.TWO_PI, b = (angle + (float) (i + 1) / sides) * Mth.TWO_PI;
            float ca = middle + Mth.cos(a) * radius, sa = middle + Mth.sin(a) * radius, cb = middle + Mth.cos(b) * radius, sb = middle + Mth.sin(b) * radius;
            float shade = 0.7F + 0.3F * Mth.sin((a + b) / 2);
            for (float z = za; z < zb; z++) {
                float d = Math.min(1, zb - z);
                vertex(cb, sb, z, s.getU1(), s.getV0(), light, shade);
                vertex(cb, sb, z + d, s.getU1(), s.getV(d), light, shade);
                vertex(ca, sa, z + d, s.getU0(), s.getV(d), light, shade);
                vertex(ca, sa, z, s.getU0(), s.getV0(), light, shade);
            }
            // Both ends.
            for (int end = 0; end < 2; end++) {
                float z = end == 0 ? za : zb;
                vertex(middle, middle, z, s.getU(0.5F), s.getV(0.5F), light, 0.6F);
                vertex(end == 0 ? cb : ca, end == 0 ? sb : sa, z, s.getU0(), s.getV0(), light, 0.6F);
                vertex(end == 0 ? ca : cb, end == 0 ? sa : sb, z, s.getU1(), s.getV0(), light, 0.6F);
                vertex(middle, middle, z, s.getU(0.5F), s.getV(0.5F), light, 0.6F);
            }
        }
    }

    private void blade(float middle, float z, float a, float reach, TextureAtlasSprite s, int light) {
        float c = Mth.cos(a), n = Mth.sin(a), in = 0.45F, slant = 0.3F;
        // Narrow at the shaft and wide at the tip.
        float narrow = 0.16F, wide = 0.34F, shade = 0.72F + 0.28F * n;
        float[][] p = {
                {middle + c * in + n * narrow * slant, middle + n * in - c * narrow * slant, z - narrow},
                {middle + c * reach + n * wide * slant * 2, middle + n * reach - c * wide * slant * 2, z - wide},
                {middle + c * reach - n * wide * slant * 2, middle + n * reach + c * wide * slant * 2, z + wide},
                {middle + c * in - n * narrow * slant, middle + n * in + c * narrow * slant, z + narrow}};
        float[] u = {s.getU0(), s.getU0(), s.getU1(), s.getU1()}, v = {s.getV1(), s.getV0(), s.getV0(), s.getV1()};
        for (int i = 0; i < 4; i++) vertex(p[i][0], p[i][1], p[i][2], u[i], v[i], light, shade);
        for (int i = 3; i >= 0; i--) vertex(p[i][0], p[i][1], p[i][2], u[i], v[i], light, shade * 0.8F);
    }

    /** The fluid in a tank, as high as the tank is full. */
    private void tank(float level) {
        int fluid = look.info.fluid();
        if (fluid == 0 || level <= 0) return;
        String name = Content.FLUIDS.get(fluid - 1);
        r.tint = Content.FLUID_COLORS.getOrDefault(name, 0xFF3460BE) & 0xFFFFFF;
        TextureAtlasSprite s = FactoryRenderer.atlas("block/pipe_fluid");
        float e = 0.01F, top = 1 + Math.max(0.03F, (size.height() - 2) * level) - e, w = size.width() - 1 - e, d = size.depth() - 1 - e;
        int light = light(0.4F);
        surface(1 + e, 1 + e, w, d, top, s, light);
        around(1 + e, 1 + e, w, d, 1 + e, top, s, light);
    }

    private boolean is(String machine, int x, int y, int z) {
        return r.level.getBlockState(BlockPos.of(body.at(x, y, z))).getBlock() == Content.MACHINES.get(machine).get();
    }

    /** Fuel glows as much as it burns, and a rod hangs in the middle of each column. */
    private void reactor(float power, float up) {
        int fuel = Shape.fuel(size), light = light(0.45F + 0.55F * power);
        TextureAtlasSprite glow = FactoryRenderer.atlas("block/fuel_channel_glow"), rod = FactoryRenderer.atlas("block/control_rod_bar");
        float e = 0.004F, beat = 1 - 0.05F * Mth.sin((ClientFactory.INSTANCE.ticks + 1 - r.rest) * 0.2F);
        int lit = mix(shine(power) * beat, STILL, BRIGHT);
        for (int x = 2; x < size.width() - 1; x += 2) {
            for (int z = 2; z < size.depth() - 1; z += 2) {
                boolean full = is("control_rod", x, size.height() - 2, z);
                for (int y = 1; y <= fuel; y++) full &= is("fuel_channel", x, y, z);
                if (!full) continue;
                r.tint = lit;
                for (int i = 0; i < 4; i++) {
                    float a = x + (i % 2 == 0 ? 2 : 10) / 16F - e, c = z + (i / 2 == 0 ? 2 : 10) / 16F - e, w = 4 / 16F + 2 * e;
                    around(a, c, a + w, c + w, 1, 1 + fuel, glow, light);
                }
                r.tint = 0xFFFFFF;
                float low = 1 + up * fuel, top = low + fuel, half = 1.6F / 16;
                around(x + 0.5F - half, z + 0.5F - half, x + 0.5F + half, z + 0.5F + half, low, top, rod, light);
                if (top < size.height() - 2) beam(x + 0.5F, top, z + 0.5F, x + 0.5F, size.height() - 2, z + 0.5F, 0.03F, rod, light);
            }
        }
    }

    /** Fuel shines brightly even when it burns slowly. */
    private static float shine(float power) {
        return Math.min(1, power * 12) * (0.45F + 0.55F * Mth.sqrt(power));
    }

    /** Blue light fills the room behind the glass. */
    private void haze(float power) {
        if (power < 0.01F) return;
        TextureAtlasSprite s = FactoryRenderer.atlas("block/glow");
        float a = 1.02F, w = size.width() - 1.02F, d = size.depth() - 1.02F, top = size.height() - 1.02F;
        r.tint = HAZE;
        // The far walls first. They are seen from the inside.
        r.alpha = (int) (120 * shine(power));
        around(w, a, a, d, 1, top, s, LightTexture.FULL_BRIGHT);
        r.alpha = (int) (64 * shine(power));
        around(a, a, w, d, 1, top, s, LightTexture.FULL_BRIGHT);
    }

    /** Water collects at the foot of a cooling tower. */
    private void basin(float power) {
        if (power < 0.02F) return;
        TextureAtlasSprite s = FactoryRenderer.atlas("block/pipe_fluid");
        int light = light(0);
        r.tint = WATER;
        for (int x = 1; x < size.width() - 1; x++) {
            for (int z = 1; z < size.depth() - 1; z++) {
                if (body.shape.cell(size, x, 1, z) == Shape.Cell.OPEN) surface(x, z, x + 1, z + 1, 1.2F + 0.5F * power, s, light);
            }
        }
    }

    // ---- Chemical reactors ----

    /** A shaft from the roof to the floor with paddles on it. */
    private void stirrers(float angle) {
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/stirrer");
        int light = light(0.4F), at = size.width() / 2;
        // A cube has room for one short set of paddles only.
        boolean cube = body.shape == Shape.MIXER;
        float m = at + 0.5F, wide = cube ? 0.33F : 1, thick = cube ? 0.5F : 1;
        beam(m, 1, m, m, size.height() - 1, m, 0.09F * thick, metal, light);
        for (int y = cube ? 1 : 2; y < size.height() - (cube ? 1 : 2); y++) {
            if (!is("stirrer", at, y, at)) continue;
            // Each pair of paddles stands across the one below.
            float turn = angle * Mth.TWO_PI + y * Mth.HALF_PI;
            for (int i = 0; i < 3; i++) {
                float a = turn + i * Mth.TWO_PI / 3, c = Mth.cos(a), s = Mth.sin(a);
                float in = 0.7F * wide, out = 1.32F * wide;
                beam(m, y + 0.5F, m, m + c * out, y + 0.5F, m + s * out, 0.05F * thick, metal, light);
                beam(m + c * in, y + 0.32F, m + s * in, m + c * out, y + 0.32F, m + s * out, 0.1F * thick, metal, light);
                beam(m + c * in, y + 0.68F, m + s * in, m + c * out, y + 0.68F, m + s * out, 0.1F * thick, metal, light);
            }
        }
    }

    /** What the stirrers turn in. One can see through it. */
    private void brew(float power) {
        int fluid = look.info.fluid();
        if (fluid == 0) return;
        r.tint = Content.FLUID_COLORS.getOrDefault(Content.FLUIDS.get(fluid - 1), 0xFF3460BE) & 0xFFFFFF;
        r.alpha = 165;
        float wave = 0.05F * power * Mth.sin((ClientFactory.INSTANCE.ticks + 1 - r.rest) * 0.25F);
        TextureAtlasSprite s = FactoryRenderer.atlas("block/pipe_fluid");
        float top = 1 + (size.height() - 2) * 0.82F + wave;
        int light = light(0.5F + 0.3F * power);
        float end = size.width() - 1.01F;
        surface(1.01F, 1.01F, end, end, top, s, light);
        around(1.01F, 1.01F, end, end, 1, top, s, light);
    }

    // ---- Cubes with one core ----

    /** A round piece with an upright axis in the middle of the cube. It may be narrower at one end, and it is closed at both. */
    private void turned(float ya, float ra, float yb, float rb, float angle, TextureAtlasSprite s, int light) {
        turned(1.5F, 1.5F, ya, ra, yb, rb, angle, s, light);
    }

    private void turned(float mx, float mz, float ya, float ra, float yb, float rb, float angle, TextureAtlasSprite s, int light) {
        int sides = 8, floor = Mth.floor(ya);
        for (int i = 0; i < sides; i++) {
            float a = (angle + (float) i / sides) * Mth.TWO_PI, b = (angle + (float) (i + 1) / sides) * Mth.TWO_PI;
            float ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b), shade = 0.74F + 0.2F * Mth.sin((a + b) / 2);
            // Each side shows a part of the picture, so that one can see it turn.
            float ua = s.getU((float) (i % 4) / 4), ub = s.getU((float) (i % 4 + 1) / 4), va = s.getV(1 - ya + floor), vb = s.getV(Math.max(0, 1 - yb + floor));
            vertex(mx + cb * ra, ya, mz + sb * ra, ub, va, light, shade);
            vertex(mx + ca * ra, ya, mz + sa * ra, ua, va, light, shade);
            vertex(mx + ca * rb, yb, mz + sa * rb, ua, vb, light, shade);
            vertex(mx + cb * rb, yb, mz + sb * rb, ub, vb, light, shade);
            for (int end = 0; end < 2; end++) {
                float y = end == 0 ? ya : yb, radius = end == 0 ? ra : rb;
                if (radius < 0.05F) continue;
                float cp = end == 0 ? ca : cb, sp = end == 0 ? sa : sb, cq = end == 0 ? cb : ca, sq = end == 0 ? sb : sa;
                float up = end == 0 ? 0.55F : 1;
                vertex(mx, y, mz, s.getU(0.5F), s.getV(0.5F), light, up);
                vertex(mx + cp * radius, y, mz + sp * radius, s.getU0(), s.getV0(), light, up);
                vertex(mx + cq * radius, y, mz + sq * radius, s.getU1(), s.getV0(), light, up);
                vertex(mx, y, mz, s.getU(0.5F), s.getV(0.5F), light, up);
            }
        }
    }

    /** Eight tubes that lean outwards run around an axis. What is in them shines. */
    private void centrifuge(float power, float angle) {
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/centrifuge_rotor"), glow = FactoryRenderer.atlas("block/glow");
        int light = light(0.4F), lit = light(0.5F + 0.5F * power);
        r.tint = 0xFFFFFF;
        turned(1, 0.3F, 1.14F, 0.26F, angle, metal, light);
        turned(1.14F, 0.1F, 1.9F, 0.1F, angle, metal, light);
        turned(1.5F, 0.3F, 1.58F, 0.3F, angle, metal, light);
        for (int i = 0; i < 8; i++) {
            float a = (angle + i / 8F) * Mth.TWO_PI, c = Mth.cos(a), s = Mth.sin(a);
            r.tint = 0xFFFFFF;
            beam(1.5F + c * 0.2F, 1.74F, 1.5F + s * 0.2F, 1.5F + c * 0.37F, 1.24F, 1.5F + s * 0.37F, 0.055F, metal, light);
            r.tint = mix(power, 0x3C6E34, 0x9CFF6A);
            beam(1.5F + c * 0.18F, 1.79F, 1.5F + s * 0.18F, 1.5F + c * 0.2F, 1.74F, 1.5F + s * 0.2F, 0.045F, glow, lit);
        }
    }

    /** The bars around the core glow. */
    private void oven(float heat) {
        if (heat < 0.02F) return;
        float beat = 0.94F + 0.06F * Mth.sin((ClientFactory.INSTANCE.ticks + 1 - r.rest) * 0.15F), e = 0.004F;
        TextureAtlasSprite glow = FactoryRenderer.atlas("block/heating_coil_glow");
        int light = light(0.4F + 0.6F * heat);
        r.tint = mix(heat * beat, COLD, HOT);
        for (int i = 0; i < 4; i++) bar(i % 2 == 0 ? 1 : 11, i / 2 == 0 ? 1 : 11, 4, e, glow, light);
        r.tint = mix(heat * beat, 0x702010, 0xFFFFFF);
        around(1 + 5 / 16F - e, 1 + 5 / 16F - e, 1 + 11 / 16F + e, 1 + 11 / 16F + e, 1 + 3 / 16F, 1 + 13 / 16F, FactoryRenderer.atlas("block/molten_metal"), light);
    }

    /** Light on an upright bar of the core, by its place in the model of the block. */
    private void bar(float x, float z, float wide, float e, TextureAtlasSprite s, int light) {
        float a = 1 + x / 16 - e, c = 1 + z / 16 - e, w = wide / 16 + 2 * e;
        around(a, c, a + w, c + w, 1 + 2 / 16F, 1 + 14 / 16F, s, light);
    }

    /** Two rings turn around a light, each in its own way. */
    private void lens(float power, float angle) {
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/research_lens"), glow = FactoryRenderer.atlas("block/glow");
        int light = light(0.5F), sides = 12;
        float a = angle * Mth.TWO_PI, b = a * 2 + 0.6F;
        r.tint = 0xFFFFFF;
        for (int i = 0; i < sides; i++) {
            float p = Mth.TWO_PI * i / sides, q = Mth.TWO_PI * (i + 1) / sides;
            // The outer one is upright and turns on the spot. The inner one tumbles.
            ringPart(0.42F, p, q, a, 0, 0.035F, metal, light);
            ringPart(0.31F, p, q, a, b, 0.03F, metal, light);
        }
        beam(1.5F, 1, 1.5F, 1.5F, 1.08F, 1.5F, 0.12F, metal, light);
        float beat = 0.11F + 0.025F * power * Mth.sin((ClientFactory.INSTANCE.ticks + 1 - r.rest) * 0.2F);
        r.tint = mix(power, 0x30506A, 0xA8F0FF);
        beam(1.5F, 1.5F - beat, 1.5F, 1.5F, 1.5F + beat, 1.5F, beat * 0.75F, glow, light(0.4F + 0.6F * power));
    }

    /** A piece of a ring around the middle of the cube, turned around the upright axis and before that around a level one. */
    private void ringPart(float radius, float p, float q, float turn, float tumble, float half, TextureAtlasSprite s, int light) {
        float[] a = onRing(radius, p, turn, tumble), b = onRing(radius, q, turn, tumble);
        beam(a[0], a[1], a[2], b[0], b[1], b[2], half, s, light);
    }

    private static float[] onRing(float radius, float p, float turn, float tumble) {
        float x = Mth.cos(p) * radius, y = Mth.sin(p) * radius, z = y * Mth.sin(tumble);
        y *= Mth.cos(tumble);
        return new float[] {1.5F + x * Mth.cos(turn) - z * Mth.sin(turn), 1.5F + y, 1.5F + x * Mth.sin(turn) + z * Mth.cos(turn)};
    }

    /** A bit that turns and stamps a little. */
    private void drill(float angle) {
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/drill_head"), rod = FactoryRenderer.atlas("block/turbine_shaft");
        int light = light(0.4F);
        float down = 0.05F * Mth.sin(angle * 3 * Mth.TWO_PI);
        r.tint = 0xFFFFFF;
        turned(1.72F, 0.13F, 2, 0.13F, angle, rod, light);
        turned(1.58F - down, 0.42F, 1.74F - down, 0.36F, angle, rod, light);
        turned(1.28F - down, 0.3F, 1.58F - down, 0.38F, angle, metal, light);
        turned(1.05F - down, 0.08F, 1.28F - down, 0.3F, angle, metal, light);
    }

    /** The piston goes up and down in its cylinder, and a beam on the roof nods with it. */
    private void pump(float angle) {
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/pump_plunger"), arm = FactoryRenderer.atlas("block/arm");
        int light = light(0.4F);
        float nod = Mth.sin(angle * Mth.TWO_PI), up = 0.14F * nod;
        r.tint = 0xFFFFFF;
        turned(1, 0.36F, 1.42F, 0.36F, 0, metal, light);
        turned(1.52F + up, 0.24F, 1.62F + up, 0.24F, 0, metal, light);
        beam(1.5F, 1.3F, 1.5F, 1.5F, 2, 1.5F, 0.06F, arm, light);
        if (!look.free(1, 3, 1) || !look.free(1, 3, 2)) return;
        light = r.light(body.at(1, 3, 1));
        float y = 3.85F, lift = 0.24F * nod;
        for (int side = -1; side <= 1; side += 2) {
            beam(1.5F + side * 0.4F, 3, 2, 1.5F + side * 0.1F, y, 2.2F, 0.05F, arm, light);
            beam(1.5F + side * 0.4F, 3, 2.7F, 1.5F + side * 0.1F, y, 2.2F, 0.05F, arm, light);
        }
        beam(1.5F, y + lift, 1.55F, 1.5F, y - lift, 2.9F, 0.09F, metal, light);
        beam(1.5F, y + lift + 0.16F, 1.5F, 1.5F, y + lift - 0.22F, 1.5F, 0.12F, metal, light);
        beam(1.5F, y - lift - 0.14F, 2.8F, 1.5F, y - lift + 0.14F, 2.8F, 0.15F, arm, light);
        beam(1.5F, y + lift - 0.2F, 1.5F, 1.5F, 3, 1.5F, 0.03F, arm, light);
    }

    /** What stands on the roof of a cube, as long as nothing is in the way. Pipes may still come out of the middle of the roof. */
    private void outside(float power, float angle) {
        int paint = BigLook.PAINT.get(body.shape);
        TextureAtlasSprite arm = FactoryRenderer.atlas("block/arm"), dark = FactoryRenderer.atlas("block/turbine_shaft"), glow = FactoryRenderer.atlas("block/glow");
        int light = r.light(body.at(1, 3, 2));
        boolean left = look.free(0, 3, 2), right = look.free(2, 3, 2), back = left && right && look.free(1, 3, 2);
        switch (body.shape) {
            case BOILER -> {
                if (!left || !look.free(0, 4, 2)) return;
                r.tint = 0xFFFFFF;
                turned(0.5F, 2.5F, 3, 0.36F, 3.16F, 0.3F, 0, arm, light);
                turned(0.5F, 2.5F, 3.16F, 0.23F, 4, 0.23F, 0, dark, light);
                turned(0.5F, 2.5F, 4, 0.23F, 3 + BigLook.CHIMNEY - 0.14F, 0.23F, 0, dark, light);
                r.tint = paint;
                turned(0.5F, 2.5F, 3.62F, 0.27F, 3.74F, 0.27F, 0, arm, light);
                turned(0.5F, 2.5F, 3 + BigLook.CHIMNEY - 0.14F, 0.29F, 3 + BigLook.CHIMNEY, 0.29F, 0, arm, light);
            }
            case OVEN -> {
                // Where the current comes in.
                if (!back) return;
                TextureAtlasSprite plate = FactoryRenderer.atlas("block/insulator");
                for (int i = 0; i < 3; i++) {
                    float x = 0.6F + 0.9F * i;
                    r.tint = 0xFFFFFF;
                    beam(x, 3, 2.55F, x, 3.72F, 2.55F, 0.06F, arm, light);
                    for (int k = 0; k < 3; k++) turned(x, 2.55F, 3.1F + 0.17F * k, 0.2F, 3.2F + 0.17F * k, 0.14F, 0, plate, light);
                    r.tint = mix(power, 0x6A4A34, HOT);
                    beam(x, 3.72F, 2.55F, x, 3.84F, 2.55F, 0.075F, glow, Math.max(light, light(power)));
                }
                r.tint = 0x3A3E46;
                beam(0.6F, 3.78F, 2.55F, 2.4F, 3.78F, 2.55F, 0.029F, arm, light);
            }
            case MIXER -> {
                if (!back) return;
                for (int i = 0; i < 2; i++) {
                    float x = i == 0 ? 0.55F : 2.45F, top = i == 0 ? 3.95F : 3.7F;
                    r.tint = paint;
                    turned(x, 2.45F, 3, 0.36F, top - 0.12F, 0.36F, 0, arm, light);
                    turned(x, 2.45F, top - 0.12F, 0.36F, top, 0.2F, 0, arm, light);
                    r.tint = 0xFFFFFF;
                    turned(x, 2.45F, 3.3F, 0.385F, 3.37F, 0.385F, 0, arm, light);
                }
                beam(0.9F, 3.3F, 2.55F, 2.1F, 3.3F, 2.55F, 0.07F, arm, light);
                beam(1.5F, 3, 2.55F, 1.5F, 3.36F, 2.55F, 0.09F, arm, light);
            }
            case STUDY -> {
                // A dish that looks around.
                if (!right || !look.free(2, 4, 2)) return;
                float a = angle * Mth.TWO_PI, c = Mth.cos(a), s = Mth.sin(a), x = 2.45F, z = 2.45F, y = 3.95F;
                r.tint = 0xFFFFFF;
                turned(x, z, 3, 0.2F, 3.1F, 0.16F, 0, arm, light);
                beam(x, 3.1F, z, x, y, z, 0.05F, arm, light);
                for (int i = -2; i < 2; i++) {
                    // Four plates, bent towards what the dish looks at.
                    float p = i * 0.21F, q = (i + 1) * 0.21F, bp = p * p * 1.1F, bq = q * q * 1.1F;
                    for (int k = 0; k < 3; k++) beam(x + c * p - s * bp, y + 0.02F + 0.13F * k, z + s * p + c * bp, x + c * q - s * bq, y + 0.02F + 0.13F * k, z + s * q + c * bq, 0.045F, arm, light);
                }
                r.tint = paint;
                beam(x, y + 0.15F, z, x - s * 0.34F, y + 0.15F, z + c * 0.34F, 0.035F, arm, light);
                r.tint = mix(power, 0x30506A, 0xA8F0FF);
                beam(x - s * 0.34F, y + 0.15F, z + c * 0.34F, x - s * 0.42F, y + 0.15F, z + c * 0.42F, 0.05F, glow, Math.max(light, light(power)));
            }
            case CENTRIFUGE -> {
                // Lamps that warn of the radiation.
                float beat = power * (0.55F + 0.45F * Mth.sin((ClientFactory.INSTANCE.ticks + 1 - r.rest) * 0.18F));
                for (int i = 0; i < 2; i++) {
                    if (!(i == 0 ? left : right)) continue;
                    float x = i == 0 ? 0.45F : 2.55F;
                    r.tint = 0xFFFFFF;
                    turned(x, 2.55F, 3, 0.24F, 3.14F, 0.2F, 0, dark, light);
                    r.tint = mix(beat, 0x35521E, 0xC6FF6A);
                    turned(x, 2.55F, 3.14F, 0.15F, 3.42F, 0.13F, 0, glow, Math.max(light, light(beat)));
                    r.tint = 0xFFFFFF;
                    turned(x, 2.55F, 3.42F, 0.18F, 3.5F, 0.1F, 0, dark, light);
                }
            }
            case EXCHANGER -> {
                if (!back) return;
                int lit = Math.max(light, light(power * 0.7F));
                for (int i = 0; i < 2; i++) {
                    float z = 2.3F + 0.4F * i, y = 3.62F - 0.24F * i, a = 0.45F + 0.3F * i;
                    r.tint = mix(power, paint, 0xFFAE66);
                    beam(a, 3, z, a, y + 0.1F, z, 0.1F, arm, lit);
                    beam(3 - a, 3, z, 3 - a, y + 0.1F, z, 0.1F, arm, lit);
                    beam(a, y, z, 3 - a, y, z, 0.1F, arm, lit);
                    r.tint = 0xFFFFFF;
                    for (float x : new float[] {a, 3 - a}) turned(x, z, 3, 0.17F, 3.08F, 0.17F, 0, dark, light);
                }
            }
            case MINE -> {
                // A derrick over the shaft.
                for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) if (!look.free(x, 3, z)) return;
                if (!look.free(1, 4, 1)) return;
                float y = 4.7F, half = 0.055F;
                r.tint = paint;
                for (int i = 0; i < 4; i++) {
                    // One leg, and the crossbars to the next one.
                    float x = i == 0 || i == 3 ? -1 : 1, z = i < 2 ? -1 : 1, nx = i < 2 ? 1 : -1, nz = i == 1 || i == 2 ? 1 : -1;
                    beam(1.5F + x * 1.1F, 3, 1.5F + z * 1.1F, 1.5F + x * 0.2F, y, 1.5F + z * 0.2F, half, arm, light);
                    for (float up : new float[] {3.6F, 4.2F}) {
                        float w = Mth.lerp((up - 3) / (y - 3), 1.1F, 0.2F);
                        beam(1.5F + x * w, up, 1.5F + z * w, 1.5F + nx * w, up, 1.5F + nz * w, 0.04F, arm, light);
                    }
                }
                r.tint = 0xFFFFFF;
                turned(y - 0.1F, 0.3F, y + 0.02F, 0.3F, 0, dark, light);
                turned(3.55F, 0.17F, 3.85F, 0.17F, angle, dark, light);
                turned(3, 0.08F, 3.55F, 0.08F, angle, dark, light);
                beam(1.5F, 3.85F, 1.5F, 1.5F, y - 0.1F, 1.5F, 0.029F, arm, light);
            }
            case ENGINE -> flywheel(angle, paint);
            default -> {}
        }
    }

    /** A wheel in front of a large steam engine, above its control block. */
    private void flywheel(float angle, int paint) {
        if (!look.free(1, 1, -1) || !look.free(1, 2, -1)) return;
        TextureAtlasSprite arm = FactoryRenderer.atlas("block/arm"), dark = FactoryRenderer.atlas("block/turbine_shaft");
        int light = r.light(body.at(1, 1, -1)), sides = 16;
        float m = 1.5F, y = 1.98F, out = 0.78F, z = -0.2F, a = angle * Mth.TWO_PI;
        r.tint = 0xFFFFFF;
        beam(m, y, -0.36F, m, y, 0.02F, 0.11F, dark, light);
        for (int i = 0; i < 6; i++) {
            float p = a + i * Mth.TWO_PI / 6;
            beam(m, y, z, m + Mth.cos(p) * out, y + Mth.sin(p) * out, z, 0.045F, arm, light);
        }
        r.tint = paint;
        for (int i = 0; i < sides; i++) {
            float p = a + i * Mth.TWO_PI / sides, q = p + Mth.TWO_PI / sides;
            beam(m + Mth.cos(p) * out, y + Mth.sin(p) * out, z, m + Mth.cos(q) * out, y + Mth.sin(q) * out, z, 0.085F, arm, light);
        }
    }

    /** Flames behind the bars of the firebox. */
    private void fire(float heat) {
        if (heat < 0.02F) return;
        r.tint = 0xFFFFFF;
        around(1.16F, 1.16F, 1.84F, 1.84F, 1.125F, 1.125F + 0.4F + 0.35F * heat, FactoryRenderer.atlas("block/stone_furnace_fire_on"), LightTexture.FULL_BRIGHT);
    }

    /** The tubes glow while hot steam is made in them. */
    private void tubes(float heat) {
        if (heat < 0.02F) return;
        TextureAtlasSprite glow = FactoryRenderer.atlas("block/heating_coil_glow");
        int light = light(0.4F + 0.6F * heat);
        r.tint = mix(heat, 0x4A2A20, 0xFFB45C);
        for (int x = 1; x < 16; x += 5) for (int z = 1; z < 16; z += 5) bar(x, z, 4, 0.004F, glow, light);
    }

    /** A crank in each cell with a piston on it. The next one is a third of a turn behind. */
    private void crankshaft(float angle) {
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/crankshaft"), arm = FactoryRenderer.atlas("block/arm");
        int light = light(0.45F);
        float m = 1.5F, y = 1.34F, reach = 0.19F;
        r.tint = 0xFFFFFF;
        for (int z = 1; z < size.depth() - 1; z++) {
            float a = (angle + (z - 1) / 3F) * Mth.TWO_PI, px = m + Mth.cos(a) * reach, py = y + Mth.sin(a) * reach, piston = py + 0.36F;
            beam(m, y, z, m, y, z + 0.28F, 0.08F, arm, light);
            beam(m, y, z + 0.72F, m, y, z + 1, 0.08F, arm, light);
            for (int side = 0; side < 2; side++) {
                float at = z + (side == 0 ? 0.28F : 0.72F);
                // The heavy end of each web is opposite to the pin.
                beam(2 * m - px, 2 * y - py, at, px, py, at, 0.1F, metal, light);
            }
            beam(px, py, z + 0.28F, px, py, z + 0.72F, 0.06F, arm, light);
            beam(px, py, z + 0.5F, m, piston, z + 0.5F, 0.05F, arm, light);
            beam(m, piston - 0.05F, z + 0.5F, m, piston + 0.1F, z + 0.5F, 0.17F, metal, light);
        }
    }

    // ---- Assembly lines ----

    /** Products grow on their way along the belt, while arms on both sides reach for them. */
    private void line(float power, float angle) {
        TextureAtlasSprite metal = FactoryRenderer.atlas("block/arm");
        int light = light(0.35F + 0.3F * power), item = look.info.fluid();
        float length = size.depth() - 2;
        if (item != 0) {
            for (float z = 1 + angle * 2; z < length + 1; z += 2) {
                float done = (z - 1) / length, x = 2.5F, y = 1.46F;
                // More and more layers on a plate.
                float half = 0.2F + 0.16F * done;
                beam(x, y, z - 0.38F, x, y, z + 0.38F, 0.045F, metal, light);
                for (int i = 0; i <= (int) (done * 6); i++) {
                    r.flat(item, x0 + rx * x + dx * z, y0 + y + 0.06F + i * 0.025F, z0 + rz * x + dz * z, half, light);
                }
            }
        }
        for (int z = 2; z < size.depth() - 2; z += 2) {
            for (int side = -1; side <= 1; side += 2) {
                int x = 2 + side;
                if (!is("robot_arm", x, 1, z)) continue;
                // Both arms of a station take turns. At rest they stand upright.
                float turn = (angle + (side > 0 ? 0.5F : 0) + z * 0.125F) * Mth.TWO_PI, down = Math.min(1, power * 3) * (0.5F + 0.5F * Mth.sin(turn));
                float swing = Math.min(1, power * 3) * 0.35F * Mth.cos(turn);
                float bx = x + 0.5F, bz = z + 0.5F, ex = bx - side * (0.1F + 0.2F * down), ey = 2.35F - 0.15F * down, ez = bz + swing * 0.4F;
                float hx = bx - side * (0.45F + 0.4F * down), hy = 2.3F - 0.55F * down, hz = bz + swing;
                beam(bx, 1.7F, bz, ex, ey, ez, 0.09F, metal, light);
                beam(ex, ey, ez, hx, hy, hz, 0.065F, metal, light);
                beam(hx, hy, hz, hx, hy - 0.14F, hz, 0.04F, metal, light);
            }
        }
    }

    // ---- Battery banks ----

    /** One bar of light over the whole height of each cell that one can see. */
    private void bank(float level) {
        if (level <= 0) return;
        TextureAtlasSprite s = FactoryRenderer.atlas("block/glow");
        float top = 1 + (size.height() - 2) * level, half = 1.5F / 16, e = 0.52F;
        r.tint = mix(Math.min(1, level * 1.6F), LOW, FULL);
        for (int x = 1; x < size.width() - 1; x++) {
            for (int z = 1; z < size.depth() - 1; z++) {
                if (x > 1 && z > 1 && x < size.width() - 2 && z < size.depth() - 2) continue;
                float a = x + 0.5F, c = z + 0.5F;
                for (int y = 1; y < Math.min(top, size.height() - 1); y++) {
                    if (!is("battery_cell", x, y, z)) continue;
                    float to = Math.min(top, y + 1);
                    around(a - half, z + 0.5F - e, a + half, z + 0.5F + e, y, to, s, LightTexture.FULL_BRIGHT);
                    around(x + 0.5F - e, c - half, x + 0.5F + e, c + half, y, to, s, LightTexture.FULL_BRIGHT);
                }
            }
        }
    }

    /** Shows the player who looks at the control block where the first fault is. */
    private void fault() {
        if (!(Minecraft.getInstance().hitResult instanceof BlockHitResult hit) || hit.getBlockPos().asLong() != body.control.pos) return;
        long at = look.info.fault();
        if (at == body.control.pos) return;
        r.tint = FAULT;
        TextureAtlasSprite s = FactoryRenderer.atlas("block/glow");
        float x = (float) (Pos.x(at) - r.cx), y = (float) (Pos.y(at) - r.cy), z = (float) (Pos.z(at) - r.cz), half = 0.03F;
        for (int i = 0; i < 4; i++) {
            float a = i % 2, b = i / 2;
            r.beam(x, y + a, z + b, x + 1, y + a, z + b, half, s, LightTexture.FULL_BRIGHT);
            r.beam(x + a, y, z + b, x + a, y + 1, z + b, half, s, LightTexture.FULL_BRIGHT);
            r.beam(x + a, y + b, z, x + a, y + b, z + 1, half, s, LightTexture.FULL_BRIGHT);
        }
    }
}
