package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.core.belt.Lane;
import ferroworks.core.belt.Line;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Pole;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.Turret;
import ferroworks.core.power.PowerNet;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Draws what moves: items on belts, inserter arms and wires. Everything goes into one buffer with the texture
 * of the block atlas, so the number of draw calls does not grow with the factory.
 */
final class FactoryRenderer {
    static final FactoryRenderer INSTANCE = new FactoryRenderer();

    private static final double ITEM_RANGE = 64, ARM_RANGE = 48, WIRE_RANGE = 96;
    private static final float BELT_TOP = 3 / 16F + 0.01F, LANE = 0.22F, ITEM = 0.14F, SHOULDER = 0.45F;
    /** Blocks on belts are drawn this large, and only flat when they are further away than SOLID_RANGE. */
    private static final float BLOCK = 0.3F;
    private static final double SOLID_RANGE = 24;
    /** Just above the hood of a splitter, and how far the arrows are from its middle. */
    private static final float HOOD = 0.5F + 0.01F, MARK = 0.32F;
    /** The middle of the head of a turret. */
    private static final float HEAD = 0.82F;

    private final Int2ObjectMap<TextureAtlasSprite> sprites = new Int2ObjectOpenHashMap<>();
    private final Int2ObjectMap<Solid> solids = new Int2ObjectOpenHashMap<>();
    private BakedModel lastMissing;
    private record Wire(Pole a, Pole b) {}
    /** The wires to draw. They only change together with the electric networks. */
    private final List<Wire> wires = new ArrayList<>();
    private Collection<PowerNet> lastNets;
    private VertexConsumer out;
    Level level;
    double cx, cy, cz;
    /** How much of the current tick is still to come. */
    float rest;
    /** The colour of everything that is drawn next. */
    int tint = 0xFFFFFF, alpha = 255;
    /** Items drawn in the last frame and the time it took, for measuring. */
    int items;
    long nanos;

    // Where the last call of along() ended up.
    private float ax, ay, az;

    void render(RenderLevelStageEvent e) {
        long t0 = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        level = mc.level;
        if (level == null) return;
        BakedModel missing = mc.getModelManager().getMissingModel();
        if (missing != lastMissing) {
            // Resources were reloaded.
            sprites.clear();
            solids.clear();
            lastMissing = missing;
        }
        Vec3 cam = e.getCamera().getPosition();
        cx = cam.x;
        cy = cam.y;
        cz = cam.z;
        rest = 1 - e.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.cutout();
        out = buffers.getBuffer(type);
        Factory f = ClientFactory.INSTANCE.factory();
        Frustum view = e.getFrustum();
        items = 0;
        for (Line line : f.belts.lines()) belt(line, view);
        TextureAtlasSprite metal = atlas("block/arm"), armour = atlas("block/gun_turret"), wire = atlas("block/wire");
        for (Inserter i : ClientFactory.INSTANCE.inserters) if (visible(i.pos, 2, ARM_RANGE, view)) arm(i, metal);
        TextureAtlasSprite in = atlas("block/splitter_in"), away = atlas("block/splitter_out");
        for (BeltNode b : ClientFactory.INSTANCE.splitters) if (visible(b.pos, 1.5, ARM_RANGE, view)) splitter(b, in, away);
        for (Turret t : ClientFactory.INSTANCE.turrets) if (visible(t.pos, 2, WIRE_RANGE, view)) turret(t, metal, armour);
        TextureAtlasSprite rotor = atlas("block/centrifuge_rotor");
        for (Crafter c : ClientFactory.INSTANCE.centrifuges) if (visible(c.pos, 2, ARM_RANGE, view)) centrifuge(c, rotor);
        for (Pumpjack p : ClientFactory.INSTANCE.pumpjacks) if (visible(p.pos, 3, WIRE_RANGE, view)) pumpjack(p, metal);
        BigRenderer.render(this, view);
        RobotRenderer.render(this, view);
        TrainRenderer.render(this, view);
        SiloRocketRenderer.render(this, view);
        Collection<PowerNet> nets = f.nets();
        if (nets != lastNets) {
            lastNets = nets;
            string(f);
        }
        for (Wire w : wires) if (visible(w.a.pos, w.a.proto.reach() / 2.0, WIRE_RANGE, view)) wire(w, wire);
        circuitWires(wire, view);
        buffers.endBatch(type);
        // What one can see through comes last.
        type = RenderType.translucentMovingBlock();
        out = buffers.getBuffer(type);
        BigRenderer.renderClear(this, view);
        buffers.endBatch(type);
        out = null;
        nanos = System.nanoTime() - t0;
    }

    static TextureAtlasSprite atlas(String path) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(Ferroworks.id(path));
    }

    private TextureAtlasSprite sprite(int item) {
        TextureAtlasSprite s = sprites.get(item);
        if (s == null) {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.byId(item));
            s = Minecraft.getInstance().getItemRenderer().getModel(stack, level, null, 0).getParticleIcon();
            sprites.put(item, s);
        }
        return s;
    }

    /** The faces of a block as an item: five numbers for each corner, and for each face where it looks to and its colour. */
    private record Solid(float[] corners, float[] normals, int[] colors) {
        static final Solid NONE = new Solid(new float[0], new float[0], new int[0]);
    }

    /** NONE for items that are only a flat picture. */
    private Solid solid(int item) {
        Solid s = solids.get(item);
        if (s != null) return s;
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.byId(item));
        BakedModel m = Minecraft.getInstance().getItemRenderer().getModel(stack, level, null, 0);
        List<BakedQuad> quads = new ArrayList<>();
        if (m.isGui3d() && !m.isCustomRenderer()) {
            RandomSource random = RandomSource.create(42);
            // Nobody sees them from below.
            for (Direction d : Direction.values()) if (d != Direction.DOWN) quads.addAll(m.getQuads(null, d, random));
            for (BakedQuad q : m.getQuads(null, null, random)) if (q.getDirection() != Direction.DOWN) quads.add(q);
        }
        s = quads.isEmpty() ? Solid.NONE : new Solid(new float[quads.size() * 20], new float[quads.size() * 3], new int[quads.size()]);
        for (int q = 0; q < quads.size(); q++) {
            BakedQuad quad = quads.get(q);
            int[] v = quad.getVertices();
            int size = v.length / 4;
            for (int i = 0; i < 4; i++) {
                int to = q * 20 + i * 5;
                for (int k = 0; k < 3; k++) s.corners[to + k] = (Float.intBitsToFloat(v[i * size + k]) - (k == 1 ? 0 : 0.5F)) * BLOCK;
                for (int k = 0; k < 2; k++) s.corners[to + 3 + k] = Float.intBitsToFloat(v[i * size + 4 + k]);
            }
            float[] c = s.corners;
            int a = q * 20;
            // From two of its edges, because parts of a model may be turned.
            float x1 = c[a + 5] - c[a], y1 = c[a + 6] - c[a + 1], z1 = c[a + 7] - c[a + 2], x2 = c[a + 10] - c[a], y2 = c[a + 11] - c[a + 1], z2 = c[a + 12] - c[a + 2];
            s.normals[q * 3] = y1 * z2 - z1 * y2;
            s.normals[q * 3 + 1] = z1 * x2 - x1 * z2;
            s.normals[q * 3 + 2] = x1 * y2 - y1 * x2;
            int shade = switch (quad.getDirection()) {
                case UP, DOWN -> 0xFFFFFFFF;
                case NORTH, SOUTH -> 0xFFCCCCCC;
                default -> 0xFF999999;
            };
            s.colors[q] = quad.isTinted() ? FastColor.ARGB32.multiply(shade, Minecraft.getInstance().getItemColors().getColor(stack, quad.getTintIndex())) : shade;
        }
        solids.put(item, s);
        return s;
    }

    private boolean visible(long pos, double size, double range, Frustum view) {
        double x = Pos.x(pos) + 0.5, y = Pos.y(pos) + 0.5, z = Pos.z(pos) + 0.5;
        if (Mth.square(x - cx) + Mth.square(y - cy) + Mth.square(z - cz) > range * range) return false;
        return view.isVisible(AABB.ofSize(new Vec3(x, y, z), size, size, size));
    }

    int light(long pos) {
        return LevelRenderer.getLightColor(level, BlockPos.of(pos));
    }

    // ---- Belts ----

    private void belt(Line line, Frustum view) {
        for (int l = 0; l < 2; l++) {
            Lane lane = line.lanes[l];
            int n = lane.size();
            if (n == 0) continue;
            float side = l == 0 ? -LANE : LANE;
            float behind = line.speed * rest;
            int dist = 0, t = -1, light = 0;
            Belt tile = null;
            boolean seen = false;
            for (int i = 0; i < n; i++) {
                dist += i == 0 ? lane.gap(0) : lane.gap(i) + Belts.SPACING;
                while (t < 0 || dist >= tile.start() + tile.length() && t + 1 < line.tileCount()) {
                    tile = line.tile(++t);
                    seen = visible(tile.pos, 1.5, ITEM_RANGE, view);
                    if (seen) light = light(tile.pos);
                }
                if (!seen) continue;
                // 0 at the exit of the block, 1 at its entrance.
                float at = (dist - tile.visibleStart() + (i >= lane.movingFrom() ? behind : 0)) / Belts.TILE;
                if (tile.kind == Belt.Kind.ENTRY && at < 0.5F || tile.kind == Belt.Kind.EXIT && at > 0.5F) continue;
                along(tile, side, at);
                thing(lane.item(i), light);
            }
        }
    }

    /** Finds the place of an item on a belt block and leaves it in ax, ay and az. */
    private void along(Belt b, float side, float at) {
        float dx = b.dir.dx, dz = b.dir.dz;
        float forward = 0.5F - at, right = side, up = 0;
        if (b.kind == Belt.Kind.PLAIN && b.ins().size() == 1 && b.ins().get(0).dir != b.dir && at <= 1) {
            // A quarter circle around the inner corner. The belt behind comes from the side.
            float turn = b.ins().get(0).dir == b.dir.left() ? 1 : -1;
            float radius = 0.5F - turn * side, angle = at * Mth.HALF_PI;
            forward = 0.5F - radius * Mth.sin(angle);
            right = turn * (0.5F - radius * Mth.cos(angle));
        } else if (b.kind == Belt.Kind.PLAIN) {
            if (b.out() != null && Pos.y(b.out().pos) > Pos.y(b.pos)) up = 1 - at;
            else for (Belt in : b.ins()) if (Pos.y(in.pos) > Pos.y(b.pos)) up = at;
        }
        // Right of a direction (dx, dz) is (-dz, dx).
        ax = (float) (Pos.x(b.pos) - cx) + 0.5F + dx * forward - dz * right;
        ay = (float) (Pos.y(b.pos) - cy) + BELT_TOP + up;
        az = (float) (Pos.z(b.pos) - cz) + 0.5F + dz * forward + dx * right;
    }

    /** Blocks stand on the belt as small blocks. Everything else lies flat. */
    private void thing(int item, int light) {
        Solid s = ax * ax + ay * ay + az * az < SOLID_RANGE * SOLID_RANGE ? solid(item) : Solid.NONE;
        if (s == Solid.NONE) {
            item(sprite(item), light);
            return;
        }
        items++;
        int before = tint;
        float[] c = s.corners, to = s.normals;
        for (int q = 0; q < s.colors.length; q++) {
            // Faces that look away from the camera are not worth the time.
            if ((ax + c[q * 20]) * to[q * 3] + (ay + c[q * 20 + 1]) * to[q * 3 + 1] + (az + c[q * 20 + 2]) * to[q * 3 + 2] >= 0) continue;
            tint = s.colors[q];
            for (int i = q * 20, end = i + 20; i < end; i += 5) vertex(ax + c[i], ay + c[i + 1], az + c[i + 2], c[i + 3], c[i + 4], light, 1);
        }
        tint = before;
    }

    /** An item in the air, whose bottom is at this place. */
    void carried(int item, float x, float y, float z, int light) {
        ax = x;
        ay = y;
        az = z;
        thing(item, light);
    }

    /** An item lying flat, always the same way up. */
    private void item(TextureAtlasSprite s, int light) {
        items++;
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        vertex(ax - ITEM, ay, az - ITEM, u0, v0, light, 1);
        vertex(ax - ITEM, ay, az + ITEM, u0, v1, light, 1);
        vertex(ax + ITEM, ay, az + ITEM, u1, v1, light, 1);
        vertex(ax + ITEM, ay, az - ITEM, u1, v0, light, 1);
    }

    void vertex(float x, float y, float z, float u, float v, int light, float shade) {
        int r = (int) ((tint >> 16 & 255) * shade), g = (int) ((tint >> 8 & 255) * shade), b = (int) ((tint & 255) * shade);
        out.addVertex(x, y, z, alpha << 24 | r << 16 | g << 8 | b, u, v, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
    }

    /** On the hood of half a splitter: its filter in the middle, and arrows for the output and the input that go first. */
    private void splitter(BeltNode b, TextureAtlasSprite in, TextureAtlasSprite away) {
        int first = b.belt.first();
        if (b.filter() == 0 && first == 0) return;
        int light = light(Pos.add(b.pos, 0, 1, 0));
        float x = (float) (Pos.x(b.pos) - cx) + 0.5F, z = (float) (Pos.z(b.pos) - cz) + 0.5F, dx = b.dir.dx, dz = b.dir.dz;
        ay = (float) (Pos.y(b.pos) - cy) + HOOD;
        ax = x;
        az = z;
        if (b.filter() != 0) item(sprite(b.filter()), light);
        if ((first & Belt.FIRST_OUT) != 0) arrow(x + dz * MARK, z - dx * MARK, dx, dz, away, light);
        if ((first & Belt.FIRST_IN) != 0) arrow(x - dz * MARK, z + dx * MARK, dx, dz, in, light);
    }

    /** An item lying flat in the middle of this place, half as wide as this. */
    void flat(int item, float x, float y, float z, float half, int light) {
        TextureAtlasSprite s = sprite(item);
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        vertex(x - half, y, z - half, u0, v0, light, 1);
        vertex(x - half, y, z + half, u0, v1, light, 1);
        vertex(x + half, y, z + half, u1, v1, light, 1);
        vertex(x + half, y, z - half, u1, v0, light, 1);
    }

    /** A picture lying flat whose top points in the direction (dx, dz). */
    private void arrow(float x, float z, float dx, float dz, TextureAtlasSprite s, int light) {
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1(), fx = dx * ITEM, fz = dz * ITEM;
        vertex(x + fx + fz, ay, z + fz - fx, u0, v0, light, 1);
        vertex(x - fx + fz, ay, z - fz - fx, u0, v1, light, 1);
        vertex(x - fx - fz, ay, z - fz + fx, u1, v1, light, 1);
        vertex(x + fx - fz, ay, z + fz + fx, u1, v0, light, 1);
    }

    // ---- Inserters ----

    private void arm(Inserter i, TextureAtlasSprite metal) {
        int light = light(i.pos);
        float phase = i.phase();
        boolean moves = i.held() != 0 && phase < Inserter.HALF || i.held() == 0 && phase != 0;
        if (moves) phase += i.proto.speed() * (1 - rest);
        // From behind over the right side to the front, and back the same way.
        float angle = phase / Inserter.HALF * Mth.PI;
        if (phase > Inserter.HALF) angle = Mth.TWO_PI - angle;
        float back = Mth.cos(angle), right = Mth.sin(angle), dx = i.dir.dx, dz = i.dir.dz;
        float ux = -dx * back - dz * right, uz = -dz * back + dx * right;
        float x = (float) (Pos.x(i.pos) - cx) + 0.5F, y = (float) (Pos.y(i.pos) - cy), z = (float) (Pos.z(i.pos) - cz) + 0.5F;
        float reach = i.proto.reach();
        beam(x, y + SHOULDER, z, x + ux * reach * 0.55F, y + 0.75F, z + uz * reach * 0.55F, 0.05F, metal, light);
        beam(x + ux * reach * 0.55F, y + 0.75F, z + uz * reach * 0.55F, x + ux * reach, y + 0.36F, z + uz * reach, 0.04F, metal, light);
        if (i.held() != 0) {
            ax = x + ux * reach;
            ay = y + 0.3F;
            az = z + uz * reach;
            thing(i.held(), light);
        }
    }

    /** A square bar between two points. */
    void beam(float x0, float y0, float z0, float x1, float y1, float z1, float half, TextureAtlasSprite s, int light) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, flat = Mth.sqrt(dx * dx + dz * dz), len = Mth.sqrt(flat * flat + dy * dy);
        if (len < 1E-4F) return;
        // Sideways and upwards as seen along the bar.
        float sx = flat < 1E-4F ? half : -dz / flat * half, sz = flat < 1E-4F ? 0 : dx / flat * half;
        float ux = flat < 1E-4F ? 0 : -dx * dy / (flat * len) * half, uy = flat / len * half,
                uz = flat < 1E-4F ? half : -dz * dy / (flat * len) * half;
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        for (int k = 0; k < 4; k++) {
            float a = k == 0 || k == 3 ? 1 : -1, b = k < 2 ? 1 : -1;
            // Corner k and corner k + 1, going around the bar.
            float ox = sx * a + ux * b, oy = uy * b, oz = sz * a + uz * b;
            float a2 = k == 3 || k == 2 ? 1 : -1, b2 = k == 0 || k == 3 ? 1 : -1;
            float px = sx * a2 + ux * b2, py = uy * b2, pz = sz * a2 + uz * b2;
            float shade = k == 0 ? 1 : k == 2 ? 0.55F : 0.75F;
            vertex(x1 + ox, y1 + oy, z1 + oz, u0, v1, light, shade);
            vertex(x1 + px, y1 + py, z1 + pz, u1, v1, light, shade);
            vertex(x0 + px, y0 + py, z0 + pz, u1, v0, light, shade);
            vertex(x0 + ox, y0 + oy, z0 + oz, u0, v0, light, shade);
        }
        // Thin wires and rods need no ends.
        if (half < 0.03F) return;
        for (int end = 0; end < 2; end++) {
            float x = end == 0 ? x0 : x1, y = end == 0 ? y0 : y1, z = end == 0 ? z0 : z1;
            for (int k = 0; k < 4; k++) {
                int j = end == 0 ? k : 3 - k;
                float a = j == 0 || j == 3 ? 1 : -1, b = j < 2 ? 1 : -1;
                vertex(x + sx * a + ux * b, y + uy * b, z + sz * a + uz * b, a > 0 ? u0 : u1, b > 0 ? v0 : v1, light, 0.65F);
            }
        }
    }

    // ---- Turrets ----

    /** Two barrels that point at the enemy, and a short flash of light while it fires. */
    private void turret(Turret t, TextureAtlasSprite metal, TextureAtlasSprite armour) {
        if (t instanceof LaserTurret || t instanceof FlameTurret) {
            special(t, metal, armour);
            return;
        }
        ClientFactory.Aim a = ClientFactory.INSTANCE.aims.get(t);
        float dx = t.dir.dx, dy = 0, dz = t.dir.dz, far = 0;
        double x0 = Pos.x(t.pos) + 0.5, y0 = Pos.y(t.pos) + HEAD, z0 = Pos.z(t.pos) + 0.5;
        if (a != null) {
            Entity e = a.entity == 0 ? null : level.getEntity(a.entity);
            Vec3 at = e == null ? a.at : e.getPosition(1 - rest).add(0, e.getBbHeight() / 2, 0);
            Vec3 way = at.subtract(x0, y0, z0);
            far = (float) way.length();
            way = way.normalize();
            dx = (float) way.x;
            dy = (float) way.y;
            dz = (float) way.z;
        }
        int light = light(t.pos);
        float x = (float) (x0 - cx), y = (float) (y0 - cy), z = (float) (z0 - cz), flat = Math.max(1E-3F, Mth.sqrt(dx * dx + dz * dz));
        // The neck stays upright, so that the head never cuts into the base.
        beam(x, y - HEAD + 0.55F, z, x, y - 0.1F, z, 0.12F, metal, light);
        beam(x - dx * 0.3F, y - dy * 0.3F, z - dz * 0.3F, x + dx * 0.26F, y + dy * 0.26F, z + dz * 0.26F, 0.19F, armour, light);
        beam(x + dx * 0.24F, y + dy * 0.24F, z + dz * 0.24F, x + dx * 0.34F, y + dy * 0.34F, z + dz * 0.34F, 0.15F, metal, light);
        for (int side = -1; side <= 1; side += 2) {
            float sx = x - dz / flat * 0.1F * side, sz = z + dx / flat * 0.1F * side;
            beam(sx + dx * 0.3F, y + dy * 0.3F, sz + dz * 0.3F, sx + dx * 0.85F, y + dy * 0.85F, sz + dz * 0.85F, 0.045F, metal, light);
            beam(sx + dx * 0.78F, y + dy * 0.78F, sz + dz * 0.78F, sx + dx * 0.9F, y + dy * 0.9F, sz + dz * 0.9F, 0.06F, metal, light);
            long age = a == null ? 99 : ClientFactory.INSTANCE.ticks - a.shot;
            if (age > 4 || (ClientFactory.INSTANCE.ticks + (side > 0 ? 1 : 0)) % 2 == 0) continue;
            float from = 1 + (ClientFactory.INSTANCE.ticks * 3 + 1 - rest) % 4 / 4 * Math.max(0, far - 3), to = Math.min(far, from + 2);
            beam(sx + dx * from, y + dy * from, sz + dz * from, sx + dx * to, y + dy * to, sz + dz * to, 0.02F, atlas("block/tracer"), LightTexture.FULL_BRIGHT);
        }
    }

    // ---- Pumpjacks ----

    /** The beam nods while the machine works, once in each cycle, and pulls the rod up and down. */
    private void pumpjack(Pumpjack p, TextureAtlasSprite metal) {
        BlockState s = level.getBlockState(BlockPos.of(p.pos));
        boolean on = s.hasProperty(MachineBlock.ACTIVE) && s.getValue(MachineBlock.ACTIVE);
        float nod = on ? Mth.sin((ClientFactory.INSTANCE.ticks % 20 + 1 - rest) / 20 * Mth.TWO_PI) * 0.2F : -0.15F;
        float x = (float) (Pos.x(p.pos) - cx) + 0.5F, y = (float) (Pos.y(p.pos) - cy) + 1.25F, z = (float) (Pos.z(p.pos) - cz) + 0.5F;
        float dx = p.dir.dx, dz = p.dir.dz;
        int light = light(Pos.add(p.pos, 0, 1, 0));
        beam(x - dx * 0.5F, y - nod, z - dz * 0.5F, x + dx * 0.55F, y + nod, z + dz * 0.55F, 0.07F, metal, light);
        beam(x + dx * 0.55F, y + nod + 0.12F, z + dz * 0.55F, x + dx * 0.45F, y + nod - 0.2F, z + dz * 0.45F, 0.1F, metal, light);
        beam(x + dx * 0.46F, y + nod - 0.15F, z + dz * 0.46F, x + dx * 0.46F, y - 1, z + dz * 0.46F, 0.025F, metal, light);
        beam(x - dx * 0.5F, y - nod, z - dz * 0.5F, x - dx * 0.35F, y - 0.75F, z - dz * 0.35F, 0.04F, metal, light);
    }


    /** Where a turret aims, as a unit vector, and how far the enemy is. */
    private float[] aim(Turret t) {
        ClientFactory.Aim a = ClientFactory.INSTANCE.aims.get(t);
        float dx = t.dir.dx, dy = 0, dz = t.dir.dz, far = 0;
        if (a != null) {
            Entity e = a.entity == 0 ? null : level.getEntity(a.entity);
            Vec3 at = e == null ? a.at : e.getPosition(1 - rest).add(0, e.getBbHeight() / 2, 0);
            Vec3 way = at.subtract(Pos.x(t.pos) + 0.5, Pos.y(t.pos) + HEAD, Pos.z(t.pos) + 0.5);
            far = (float) way.length();
            way = way.normalize();
            dx = (float) way.x;
            dy = (float) way.y;
            dz = (float) way.z;
        }
        return new float[]{dx, dy, dz, far, a == null ? 99 : ClientFactory.INSTANCE.ticks - a.shot};
    }

    /** Segments of the arc of a flame stream. */
    private static final int FLAME_SEGMENTS = 12;
    /** Client ticks that a laser beam or a flame stream stays on after the last aim came: aims come every 3 ticks. */
    static final int BEAM_HOLD = 7;

    /** True while the last aim of this turret is fresh enough that it is still beaming or spraying. */
    static boolean streaming(ClientFactory.Aim a) {
        return a != null && ClientFactory.INSTANCE.ticks - a.shot <= BEAM_HOLD;
    }

    /** A laser turret has one emitter with a lens, a flamethrower turret a nozzle, and both turn towards the enemy. */
    private void special(Turret t, TextureAtlasSprite metal, TextureAtlasSprite armour) {
        boolean laser = t instanceof LaserTurret;
        ClientFactory.Aim aim = ClientFactory.INSTANCE.aims.get(t);
        float[] a = aim(t);
        float dx = a[0], dy = a[1], dz = a[2], far = a[3];
        double x0 = Pos.x(t.pos) + 0.5, y0 = Pos.y(t.pos) + HEAD, z0 = Pos.z(t.pos) + 0.5;
        int light = light(t.pos);
        float x = (float) (x0 - cx), y = (float) (y0 - cy), z = (float) (z0 - cz);
        BlockState state = level.getBlockState(BlockPos.of(t.pos));
        boolean on = state.hasProperty(MachineBlock.ACTIVE) && state.getValue(MachineBlock.ACTIVE);
        float time = ClientFactory.INSTANCE.ticks + 1 - rest;
        boolean firing = streaming(aim) && far > 0;
        // A dead enemy is not burned any more.
        if (firing && aim.entity != 0 && level.getEntity(aim.entity) instanceof LivingEntity e && !e.isAlive()) firing = false;
        beam(x, y - HEAD + 0.5F, z, x, y - 0.05F, z, 0.13F, metal, light);
        if (laser) {
            beam(x - dx * 0.3F, y - dy * 0.3F, z - dz * 0.3F, x + dx * 0.45F, y + dy * 0.45F, z + dz * 0.45F, 0.17F, armour, light);
            // The lens glows while the capacitor can start the beam, and brighter while it beams.
            beam(x + dx * 0.45F, y + dy * 0.45F, z + dz * 0.45F, x + dx * 0.52F, y + dy * 0.52F, z + dz * 0.52F, 0.11F,
                    atlas(on ? "block/laser_lens" : "block/laser_lens_off"), on ? LightTexture.FULL_BRIGHT : light);
            if (firing) laserBeam(x, y, z, dx, dy, dz, far, time);
        } else {
            beam(x - dx * 0.25F, y - dy * 0.25F, z - dz * 0.25F, x + dx * 0.4F, y + dy * 0.4F, z + dz * 0.4F, 0.14F, armour, light);
            beam(x + dx * 0.4F, y + dy * 0.4F, z + dz * 0.4F, x + dx * 0.62F, y + dy * 0.62F, z + dz * 0.62F, 0.09F, metal, light);
            // The pilot flame burns while there is oil.
            if (on) beam(x + dx * 0.62F, y + dy * 0.62F - 0.06F, z + dz * 0.62F, x + dx * 0.7F, y + dy * 0.7F + 0.08F, z + dz * 0.7F, 0.04F,
                    atlas("block/pilot_flame"), LightTexture.FULL_BRIGHT);
            if (firing) flameStream(x, y, z, dx, dy, dz, far, time, (int) t.id);
        }
        tint = 0xFFFFFF;
        alpha = 255;
    }

    /**
     * A continuous laser beam: a wide red glow that pulses, a tighter red beam and a thin white-hot core, with a glow
     * around the lens and a flickering glow where it hits.
     */
    private void laserBeam(float x, float y, float z, float dx, float dy, float dz, float far, float time) {
        TextureAtlasSprite glow = atlas("block/glow");
        float ax = x + dx * 0.52F, ay = y + dy * 0.52F, az = z + dz * 0.52F;
        float bx = x + dx * far, by = y + dy * far, bz = z + dz * far;
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.9F);
        int bright = LightTexture.FULL_BRIGHT;
        // The glow around the lens.
        tint = 0xFF5040;
        beam(ax - dx * 0.06F, ay - dy * 0.06F, az - dz * 0.06F, ax + dx * 0.08F, ay + dy * 0.08F, az + dz * 0.08F, 0.13F + 0.02F * pulse, glow, bright);
        tint = 0xFFFFFF;
        beam(ax - dx * 0.04F, ay - dy * 0.04F, az - dz * 0.04F, ax + dx * 0.05F, ay + dy * 0.05F, az + dz * 0.05F, 0.07F, glow, bright);
        // The beam itself.
        tint = 0xFF2A1A;
        beam(ax, ay, az, bx, by, bz, 0.075F + 0.02F * pulse, glow, bright);
        tint = 0xFF6A50;
        beam(ax, ay, az, bx, by, bz, 0.04F, glow, bright);
        tint = 0xFFF4F0;
        beam(ax, ay, az, bx, by, bz, 0.016F, glow, bright);
        // Where it hits.
        float hit = 0.09F + 0.04F * (0.5F + 0.5F * Mth.sin(time * 1.7F));
        tint = 0xFF4030;
        beam(bx - 0.02F, by - hit, bz, bx + 0.02F, by + hit, bz, hit, glow, bright);
        tint = 0xFFFFFF;
        beam(bx - 0.03F, by - hit * 0.5F, bz, bx + 0.03F, by + hit * 0.5F, bz, hit * 0.5F, glow, bright);
        tint = 0xFFFFFF;
    }

    /** The points of the arc of a flame stream, from the nozzle to the target, in camera space, as x, y, z triples. */
    static float[] flameArc(float x, float y, float z, float dx, float dy, float dz, float far, float time, int seed) {
        float[] p = new float[(FLAME_SEGMENTS + 1) * 3];
        float flat = Math.max(1E-3F, Mth.sqrt(dx * dx + dz * dz));
        // Sideways, across the stream.
        float sx = -dz / flat, sz = dx / flat;
        float lob = Math.min(1.6F, 0.05F * far * far / 4 + 0.12F * far);
        for (int i = 0; i <= FLAME_SEGMENTS; i++) {
            float t = (float) i / FLAME_SEGMENTS, d = 0.7F + (far - 0.7F) * t;
            float arc = 4 * t * (1 - t);
            // Turbulence grows along the stream and travels towards the target.
            float wave = 0.05F * t * Mth.sin(time * 0.8F - i * 0.9F + seed * 1.3F);
            float lift = 0.03F * t * Mth.sin(time * 1.1F - i * 0.7F + seed * 0.7F);
            p[i * 3] = x + dx * d + sx * wave;
            p[i * 3 + 1] = y + dy * d + lob * arc + lift;
            p[i * 3 + 2] = z + dz * d + sz * wave;
        }
        return p;
    }

    /**
     * A Factorio-style stream of flames along an arc: a thin white-yellow core of burning fuel, an orange flame around
     * it and flickering red wisps on the outside that widen and wave towards the target.
     */
    private void flameStream(float x, float y, float z, float dx, float dy, float dz, float far, float time, int seed) {
        TextureAtlasSprite glow = atlas("block/glow");
        float[] p = flameArc(x, y, z, dx, dy, dz, far, time, seed);
        int bright = LightTexture.FULL_BRIGHT;
        for (int i = 0; i < FLAME_SEGMENTS; i++) {
            float t = (i + 0.5F) / FLAME_SEGMENTS;
            float flicker = 0.5F + 0.5F * Mth.sin(time * 1.6F - i * 1.3F + seed);
            float flicker2 = 0.5F + 0.5F * Mth.sin(time * 2.3F - i * 0.8F + seed * 2.1F + 1.7F);
            int j = i * 3, k = j + 3;
            // Outer wisps: red, wide and broken up by the flicker.
            tint = 0xE03A10;
            float outer = (0.035F + 0.11F * t) * (0.7F + 0.5F * flicker);
            float side = 0.03F * t * (flicker2 - 0.5F) * 2;
            beam(p[j] + side, p[j + 1], p[j + 2], p[k] + side, p[k + 1], p[k + 2], outer, glow, bright);
            if (flicker2 > 0.35F) {
                tint = 0xFF5A18;
                beam(p[j], p[j + 1] + 0.02F + 0.05F * t * flicker, p[j + 2], p[k], p[k + 1] + 0.02F + 0.05F * t * flicker2, p[k + 2],
                        outer * 0.6F, glow, bright);
            }
            // The orange flame.
            tint = 0xFF9A28;
            beam(p[j], p[j + 1], p[j + 2], p[k], p[k + 1], p[k + 2], (0.025F + 0.05F * t) * (0.85F + 0.25F * flicker2), glow, bright);
            // The hot core of the fuel, bright near the nozzle.
            tint = t < 0.5F ? 0xFFF6C8 : 0xFFD060;
            beam(p[j], p[j + 1], p[j + 2], p[k], p[k + 1], p[k + 2], 0.018F + 0.012F * (1 - t), glow, bright);
        }
        tint = 0xFFFFFF;
    }

    /** The hub on the lid of a centrifuge turns while it works, and slows to a stop when it rests. */
    private void centrifuge(Crafter c, TextureAtlasSprite rotor) {
        BlockState s = level.getBlockState(BlockPos.of(c.pos));
        boolean on = s.hasProperty(MachineBlock.ACTIVE) && s.getValue(MachineBlock.ACTIVE);
        float time = ClientFactory.INSTANCE.ticks + 1 - rest;
        float angle = on ? time * 0.45F : 0;
        float x = (float) (Pos.x(c.pos) - cx) + 0.5F, y = (float) (Pos.y(c.pos) - cy) + 1.0F, z = (float) (Pos.z(c.pos) - cz) + 0.5F;
        int light = light(Pos.add(c.pos, 0, 1, 0));
        float cs = Mth.cos(angle), sn = Mth.sin(angle);
        beam(x - cs * 0.3F, y, z - sn * 0.3F, x + cs * 0.3F, y, z + sn * 0.3F, 0.05F, rotor, light);
        beam(x + sn * 0.2F, y, z - cs * 0.2F, x - sn * 0.2F, y, z + cs * 0.2F, 0.05F, rotor, light);
        beam(x, y - 0.06F, z, x, y + 0.08F, z, 0.08F, rotor, light);
    }

    // ---- Wires ----

    /** Red and green circuit wires, hanging between the blocks that they join. */
    private void circuitWires(TextureAtlasSprite s, Frustum view) {
        long[] list = ClientFactory.INSTANCE.circuitWires;
        Factory f = ClientFactory.INSTANCE.factory();
        for (int i = 0; i + 2 < list.length; i += 3) {
            long a = list[i], b = list[i + 1];
            int flags = (int) list[i + 2];
            if (!visible(a, 8, WIRE_RANGE, view) && !visible(b, 8, WIRE_RANGE, view)) continue;
            float y0 = (float) (Pos.y(a) - cy) + attach(f, a, flags & 1), y1 = (float) (Pos.y(b) - cy) + attach(f, b, flags >> 1 & 1);
            float x0 = (float) (Pos.x(a) - cx) + 0.5F, z0 = (float) (Pos.z(a) - cz) + 0.5F;
            float dx = Pos.x(b) - Pos.x(a), dy = y1 - y0, dz = Pos.z(b) - Pos.z(a);
            // Red and green wires hang side by side when both join the same blocks.
            float side = (flags >> 2 & 1) == 0 ? -0.06F : 0.06F;
            float flat = Mth.sqrt(dx * dx + dz * dz);
            float ox = flat < 1E-4F ? side : -dz / flat * side, oz = flat < 1E-4F ? 0 : dx / flat * side;
            float sag = 0.04F * flat;
            tint = (flags >> 2 & 1) == 0 ? 0xD93B3B : 0x35B84B;
            int light = light(Pos.add(a, 0, 1, 0)), parts = 8;
            float lx = x0 + ox, ly = y0, lz = z0 + oz;
            for (int k = 1; k <= parts; k++) {
                float t = (float) k / parts, px = x0 + ox + dx * t, py = y0 + dy * t - sag * 4 * t * (1 - t), pz = z0 + oz + dz * t;
                beam(lx, ly, lz, px, py, pz, 0.018F, s, light);
                lx = px;
                ly = py;
                lz = pz;
            }
            tint = 0xFFFFFF;
        }
    }

    /** How high a circuit wire is fixed: at the top of a pole, on the output side of a combinator, or on top of a machine. */
    private float attach(Factory f, long pos, int side) {
        Node n = f.at(pos);
        if (n instanceof Pole p) return top(p) - 0.15F;
        if (n instanceof ferroworks.core.node.Combinator c && c.directional()) {
            // The output is at the front, the input at the back.
            return 0.75F;
        }
        return 0.9F;
    }

    /** Where wires are fixed to a pole. Under a ceiling the top of the pole is hidden, so they start below it. */
    private float top(Pole p) {
        if (p.proto.supply() > 9) return 0.98F;
        BlockPos above = BlockPos.of(p.pos).above();
        if (level.getBlockState(above).isSolidRender(level, above)) return 0.9F;
        return p.proto.reach() > 72 ? 1.93F : 1.78F;
    }

    private static long distance(Pole p, Pole q) {
        long x = Pos.x(p.pos) - Pos.x(q.pos), y = Pos.y(p.pos) - Pos.y(q.pos), z = Pos.z(p.pos) - Pos.z(q.pos);
        return x * x + y * y + z * z;
    }

    /** True when two shorter wires join these poles anyway. The wire is there, but drawing it would only make a tangle. */
    private static boolean detour(Pole p, Pole q) {
        long d = distance(p, q);
        for (Pole r : p.wires) {
            if (r == q || !q.wires.contains(r)) continue;
            long a = distance(p, r), b = distance(r, q), most = Math.max(a, b);
            if (most < d || most == d && Math.min(a, b) < d && r.id < Math.max(p.id, q.id)) return true;
        }
        return false;
    }

    private void string(Factory f) {
        wires.clear();
        for (Node n : f.nodes()) {
            if (!(n instanceof Pole p)) continue;
            // Each wire is in the lists of both ends.
            for (Pole q : p.wires) if (p.id < q.id && !detour(p, q)) wires.add(new Wire(p, q));
        }
    }

    private void wire(Wire w, TextureAtlasSprite s) {
        Pole p = w.a, q = w.b;
        float from = top(p);
        float x0 = (float) (Pos.x(p.pos) - cx) + 0.5F, y0 = (float) (Pos.y(p.pos) - cy) + from, z0 = (float) (Pos.z(p.pos) - cz) + 0.5F;
        float dx = Pos.x(q.pos) - Pos.x(p.pos), dy = Pos.y(q.pos) - Pos.y(p.pos) + top(q) - from, dz = Pos.z(q.pos) - Pos.z(p.pos);
        float sag = 0.03F * Mth.sqrt(dx * dx + dz * dz);
        int light = light(Pos.add(p.pos, 0, 1, 0)), parts = 6;
        float lx = x0, ly = y0, lz = z0;
        for (int i = 1; i <= parts; i++) {
            float t = (float) i / parts, x = x0 + dx * t, y = y0 + dy * t - sag * 4 * t * (1 - t), z = z0 + dz * t;
            beam(lx, ly, lz, x, y, z, 0.015F, s, light);
            lx = x;
            ly = y;
            lz = z;
        }
    }
}
